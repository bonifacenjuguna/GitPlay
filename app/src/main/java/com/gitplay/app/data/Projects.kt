package com.gitplay.app.data

import com.gitplay.app.data.model.GhLabel
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

// =====================================================================
// GitHub Projects (the current, "v2" kind). GitHub only offers these through GraphQL.
//
// Access rules, so the screens can explain themselves:
//  - Your own (personal) projects need an OAuth sign-in that includes the `project` scope.
//    A GitHub App can never reach them.
//  - Organization projects also work with a GitHub App that has Organization permission "Projects".
// =====================================================================

data class ProjectSummary(
    val id: String,
    val number: Int,
    val title: String,
    val description: String?,
    val closed: Boolean,
    val isPublic: Boolean,
    val url: String,
    val updatedAt: String?,
    val itemCount: Int,
    val ownerLogin: String,
)

data class ProjectOwnerGroup(
    val login: String,
    val avatarUrl: String,
    val isOrg: Boolean,
    val projects: List<ProjectSummary>,
)

data class ProjectsOverview(
    val groups: List<ProjectOwnerGroup>,
    /** True when GitHub said some projects need a permission this sign-in doesn't have. */
    val needsAccess: Boolean,
    val login: String,
) {
    val total: Int get() = groups.sumOf { it.projects.size }
}

data class ProjectOption(val id: String, val name: String, val color: String)

/** A single-select column of the project (Status, Priority, …). Cards can be grouped by one and moved between its options. */
data class ProjectField(val id: String, val name: String, val options: List<ProjectOption>)

enum class ItemKind { ISSUE, PULL, DRAFT, OTHER }

data class ProjectItem(
    val id: String,
    val kind: ItemKind,
    val title: String,
    val number: Int?,
    val repo: String?,
    val url: String?,
    /** OPEN, CLOSED or MERGED; null for drafts. */
    val state: String?,
    val isDraftPull: Boolean,
    val body: String?,
    val assignees: List<Pair<String, String>>,
    val labels: List<GhLabel>,
    /** fieldId → chosen option id, for the single-select fields. */
    val values: Map<String, String>,
)

data class ProjectDetail(
    val id: String,
    val number: Int,
    val title: String,
    val description: String?,
    val url: String,
    val closed: Boolean,
    val ownerLogin: String,
    val total: Int,
    val fields: List<ProjectField>,
    val items: List<ProjectItem>,
) {
    val truncated: Boolean get() = items.size < total
}

/**
 * Which kind of sign-in the token came from. It decides what Projects can honestly tell you:
 * a GitHub App token ("ghu_") can never read personal projects whatever you grant; an OAuth token ("gho_") can, if it has "project".
 */
/** An issue or pull request that can be put on a board. [contentId] is its GraphQL id, which GitHub needs to add it. */
data class ProjectCandidate(
    val contentId: String,
    val kind: ItemKind,
    val number: Int,
    val title: String,
    val repo: String,
    val url: String,
    val state: String,
    val isDraftPull: Boolean,
    val assignees: List<Pair<String, String>>,
    val labels: List<GhLabel>,
) {
    /** The card this becomes once it is on the board. */
    fun asItem(itemId: String = contentId, values: Map<String, String> = emptyMap()) = ProjectItem(
        id = itemId, kind = kind, title = title, number = number, repo = repo, url = url, state = state,
        isDraftPull = isDraftPull, body = null, assignees = assignees, labels = labels, values = values,
    )
}

enum class CandidateFilter(val label: String, val qualifier: String?) {
    ALL("All", null),
    ISSUES("Issues", "is:issue"),
    PULLS("Pull requests", "is:pr"),
}

private val STATE_QUALIFIER = Regex("""\b(is:(open|closed|merged)|state:)""", RegexOption.IGNORE_CASE)

/**
 * The GitHub search text for the "add a card" picker. With nothing typed it lists what you have been involved in;
 * otherwise your words are passed straight through, so qualifiers such as repo:owner/name or label:bug just work.
 * Open items only, unless you ask for another state yourself. Newest activity first.
 */
fun candidateQuery(text: String, login: String?, filter: CandidateFilter): String {
    val typed = text.trim()
    val terms = ArrayList<String>()
    if (typed.isNotEmpty()) terms += typed else if (!login.isNullOrBlank()) terms += "involves:$login"
    if (!STATE_QUALIFIER.containsMatchIn(typed)) terms += "is:open"
    filter.qualifier?.let { terms += it }
    terms += "sort:updated-desc"
    return terms.joinToString(" ")
}

/** Who can own a new project: you, or one of your organizations. */
data class ProjectOwner(val id: String, val login: String, val isOrg: Boolean)

enum class SignInKind { GITHUB_APP, OAUTH, UNKNOWN }

fun signInKind(token: String?): SignInKind = when {
    token == null -> SignInKind.UNKNOWN
    token.startsWith("ghu_") -> SignInKind.GITHUB_APP
    token.startsWith("gho_") -> SignInKind.OAUTH
    else -> SignInKind.UNKNOWN
}

/**
 * Asks GitHub which permissions the current token really has (the X-OAuth-Scopes header of any call).
 * Returns null when GitHub sends none, which is what a GitHub App token looks like; "" means an OAuth token with no scopes.
 */
suspend fun probeScopes(client: okhttp3.OkHttpClient): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val request = okhttp3.Request.Builder().url("https://api.github.com/user").cacheControl(okhttp3.CacheControl.FORCE_NETWORK).build()
        client.newCall(request).execute().use { it.header("X-OAuth-Scopes") }
    }.getOrNull()
}

/** GitHub refused because the token lacks the permission, not because something broke. */
class ProjectsAccessException(message: String) : Exception(message)

private class GqlError(val type: String?, val message: String)

private class GqlResult(val data: JsonObject?, val errors: List<GqlError>) {
    val denied: Boolean get() = errors.any { it.type == "INSUFFICIENT_SCOPES" || it.type == "FORBIDDEN" }
}

class ProjectsClient(private val api: GitHubApi) {

    private suspend fun run(query: String, vars: JsonObject = JsonObject(emptyMap())): GqlResult {
        val res = api.graphql(buildJsonObject {
            put("query", query.gql())
            put("variables", vars)
        })
        val errors = (res["errors"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            GqlError(o.str("type"), o.str("message").orEmpty())
        }
        return GqlResult(res.obj("data"), errors)
    }

    private fun GqlResult.failure(): Exception =
        if (denied) ProjectsAccessException(errors.firstOrNull { it.type == "INSUFFICIENT_SCOPES" || it.type == "FORBIDDEN" }?.message.orEmpty())
        else AuthException(errors.firstOrNull()?.message ?: "GitHub didn’t return any data.")

    // ----- List -----

    suspend fun overview(): ProjectsOverview {
        // Two small requests: if GitHub refuses one half (say organizations), the other half still shows.
        val mine = run(OVERVIEW_ME)
        val orgs = run(OVERVIEW_ORGS)
        val me = mine.data?.obj("viewer")
        val orgViewer = orgs.data?.obj("viewer")
        if (me == null && orgViewer == null) throw (if (mine.denied || orgs.errors.isEmpty()) mine else orgs).failure()
        val groups = ArrayList<ProjectOwnerGroup>()
        fun addGroup(owner: JsonObject, isOrg: Boolean) {
            val ownerLogin = owner.str("login") ?: return
            val projects = owner.obj("projectsV2")?.arr("nodes").orEmpty().mapNotNull { (it as? JsonObject)?.toSummary(ownerLogin) }
            if (projects.isNotEmpty()) groups += ProjectOwnerGroup(ownerLogin, owner.str("avatarUrl").orEmpty(), isOrg, projects)
        }
        me?.let { addGroup(it, isOrg = false) }
        orgViewer?.obj("organizations")?.arr("nodes").orEmpty()
            .mapNotNull { it as? JsonObject }
            .sortedBy { it.str("login")?.lowercase() }
            .forEach { addGroup(it, isOrg = true) }
        val denied = mine.denied || orgs.denied
        // Nothing at all and GitHub refused: that is a permission problem worth explaining, not an empty list.
        if (groups.isEmpty() && denied) throw (if (mine.denied) mine else orgs).failure()
        return ProjectsOverview(groups, needsAccess = denied, login = (me ?: orgViewer)?.str("login").orEmpty())
    }

    private fun JsonObject.toSummary(ownerLogin: String): ProjectSummary? {
        val id = str("id") ?: return null
        return ProjectSummary(
            id = id,
            number = int("number") ?: 0,
            title = str("title").orEmpty().ifBlank { "Untitled project" },
            description = str("shortDescription")?.takeIf { it.isNotBlank() },
            closed = bool("closed") ?: false,
            isPublic = bool("public") ?: false,
            url = str("url").orEmpty(),
            updatedAt = str("updatedAt"),
            itemCount = obj("items")?.int("totalCount") ?: 0,
            ownerLogin = ownerLogin,
        )
    }

    // ----- One project -----

    /** Loads the project and up to [MAX_ITEMS] cards (50 per request). */
    suspend fun project(id: String): ProjectDetail {
        var cursor: String? = null
        var head: JsonObject? = null
        val items = ArrayList<ProjectItem>()
        var total = 0
        do {
            val r = run(PROJECT, buildJsonObject {
                put("id", id)
                if (cursor != null) put("after", cursor)
            })
            val node = r.data?.obj("node") ?: throw r.failure()
            if (head == null) head = node
            val page = node.obj("items")
            total = page?.int("totalCount") ?: total
            page?.arr("nodes").orEmpty().forEach { n -> (n as? JsonObject)?.toItem()?.let(items::add) }
            val info = page?.obj("pageInfo")
            cursor = if (info?.bool("hasNextPage") == true) info.str("endCursor") else null
        } while (cursor != null && items.size < MAX_ITEMS)
        val node = head ?: throw AuthException("That project couldn’t be found.")
        val fields = node.obj("fields")?.arr("nodes").orEmpty().mapNotNull { f ->
            val o = f as? JsonObject ?: return@mapNotNull null
            val fid = o.str("id") ?: return@mapNotNull null
            val options = o.arr("options") ?: return@mapNotNull null   // only single-select fields have options
            ProjectField(
                fid, o.str("name").orEmpty(),
                options.mapNotNull { opt ->
                    val oo = opt as? JsonObject ?: return@mapNotNull null
                    ProjectOption(oo.str("id") ?: return@mapNotNull null, oo.str("name").orEmpty(), oo.str("color") ?: "GRAY")
                },
            )
        }
        return ProjectDetail(
            id = id,
            number = node.int("number") ?: 0,
            title = node.str("title").orEmpty().ifBlank { "Untitled project" },
            description = node.str("shortDescription")?.takeIf { it.isNotBlank() },
            url = node.str("url").orEmpty(),
            closed = node.bool("closed") ?: false,
            ownerLogin = node.obj("owner")?.str("login").orEmpty(),
            total = maxOf(total, items.size),
            fields = fields,
            items = items,
        )
    }

    private fun JsonObject.toItem(): ProjectItem? {
        val id = str("id") ?: return null
        if (bool("isArchived") == true) return null
        val content = obj("content")
        val kind = when (content?.str("__typename")) {
            "Issue" -> ItemKind.ISSUE
            "PullRequest" -> ItemKind.PULL
            "DraftIssue" -> ItemKind.DRAFT
            else -> ItemKind.OTHER
        }
        // Cards you can't see (private repository, no access) arrive without content.
        if (content == null) return ProjectItem(id, ItemKind.OTHER, "Hidden item", null, null, null, null, false, null, emptyList(), emptyList(), emptyMap())
        val values = HashMap<String, String>()
        obj("fieldValues")?.arr("nodes").orEmpty().forEach { v ->
            val o = v as? JsonObject ?: return@forEach
            val option = o.str("optionId") ?: return@forEach
            val field = o.obj("field")?.str("id") ?: return@forEach
            values[field] = option
        }
        return ProjectItem(
            id = id,
            kind = kind,
            title = content.str("title").orEmpty().ifBlank { "Untitled" },
            number = content.int("number"),
            repo = content.obj("repository")?.str("nameWithOwner"),
            url = content.str("url"),
            state = if (kind == ItemKind.DRAFT) null else content.str("state"),
            isDraftPull = content.bool("isDraft") == true,
            body = if (kind == ItemKind.DRAFT) content.str("body")?.takeIf { it.isNotBlank() } else null,
            assignees = content.obj("assignees")?.arr("nodes").orEmpty().mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                (o.str("login") ?: return@mapNotNull null) to o.str("avatarUrl").orEmpty()
            },
            labels = content.obj("labels")?.arr("nodes").orEmpty().mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                GhLabel(o.str("name").orEmpty(), o.str("color") ?: "8B8B9A")
            },
            values = values,
        )
    }

    // ----- Create -----

    /** You first, then your organizations, each with the id GitHub needs to create a project under it. */
    suspend fun owners(): List<ProjectOwner> {
        val r = run(OWNERS)
        val viewer = r.data?.obj("viewer") ?: throw r.failure()
        val list = ArrayList<ProjectOwner>()
        val myId = viewer.str("id")
        val myLogin = viewer.str("login")
        if (myId != null && myLogin != null) list += ProjectOwner(myId, myLogin, isOrg = false)
        viewer.obj("organizations")?.arr("nodes").orEmpty().mapNotNull { it as? JsonObject }
            .sortedBy { it.str("login")?.lowercase() }
            .forEach { o -> list += ProjectOwner(o.str("id") ?: return@forEach, o.str("login") ?: return@forEach, isOrg = true) }
        return list
    }

    /** Creates a project (it starts private, with GitHub's default Status columns) and returns its id. */
    suspend fun create(ownerId: String, title: String, description: String, isPublic: Boolean): String {
        val made = run(CREATE, buildJsonObject {
            put("o", ownerId); put("t", title.trim())
        })
        val id = made.data?.obj("createProjectV2")?.obj("projectV2")?.str("id") ?: throw made.failure()
        // The project exists now; a failed description or visibility change must not make it look like creation failed.
        if (description.isNotBlank() || isPublic) {
            runCatching {
                run(UPDATE, buildJsonObject {
                    put("p", id); put("d", description.trim()); put("pub", isPublic)
                })
            }
        }
        return id
    }

    // ----- Close, reopen and delete whole projects -----

    suspend fun setClosed(projectId: String, closed: Boolean) {
        val r = run(SET_CLOSED, buildJsonObject { put("p", projectId); put("c", closed) })
        if (r.data?.obj("updateProjectV2") == null) throw r.failure()
    }

    /** Deletes the project board. The issues and pull requests that were on it are untouched. */
    suspend fun delete(projectId: String) {
        val r = run(DELETE, buildJsonObject { put("p", projectId) })
        if (r.data?.obj("deleteProjectV2") == null) throw r.failure()
    }

    // ----- Move a card -----

    suspend fun setOption(projectId: String, itemId: String, fieldId: String, optionId: String) {
        val r = run(MOVE, buildJsonObject {
            put("p", projectId); put("i", itemId); put("f", fieldId); put("o", optionId)
        })
        if (r.data?.obj("updateProjectV2ItemFieldValue") == null) throw r.failure()
    }

    /** Empties a single-select field, which puts the card in the "No …" column. */
    suspend fun clearOption(projectId: String, itemId: String, fieldId: String) {
        val r = run(CLEAR, buildJsonObject { put("p", projectId); put("i", itemId); put("f", fieldId) })
        if (r.data?.obj("clearProjectV2ItemFieldValue") == null) throw r.failure()
    }

    // ----- Add, and remove, cards -----

    /** Issues and pull requests to choose from. Blank text means "what I have been working on". */
    suspend fun candidates(text: String, filter: CandidateFilter): List<ProjectCandidate> {
        val login = if (text.isBlank()) {
            run(VIEWER).data?.obj("viewer")?.str("login")
        } else null
        val r = run(SEARCH, buildJsonObject { put("q", candidateQuery(text, login, filter)) })
        val nodes = r.data?.obj("search")?.arr("nodes") ?: throw r.failure()
        return nodes.mapNotNull { (it as? JsonObject)?.toCandidate() }
    }

    private fun JsonObject.toCandidate(): ProjectCandidate? {
        val kind = when (str("__typename")) {
            "Issue" -> ItemKind.ISSUE
            "PullRequest" -> ItemKind.PULL
            else -> return null
        }
        return ProjectCandidate(
            contentId = str("id") ?: return null,
            kind = kind,
            number = int("number") ?: return null,
            title = str("title").orEmpty().ifBlank { "Untitled" },
            repo = obj("repository")?.str("nameWithOwner") ?: return null,
            url = str("url").orEmpty(),
            state = str("state").orEmpty(),
            isDraftPull = bool("isDraft") == true,
            assignees = obj("assignees")?.arr("nodes").orEmpty().mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                (o.str("login") ?: return@mapNotNull null) to o.str("avatarUrl").orEmpty()
            },
            labels = obj("labels")?.arr("nodes").orEmpty().mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                GhLabel(o.str("name").orEmpty(), o.str("color") ?: "8B8B9A")
            },
        )
    }

    /**
     * Puts an existing issue or pull request on the board and, when [field] and [option] are given, in that column.
     * Adding something that is already there is harmless: GitHub hands back the card it has.
     * If only the column step fails the card is still returned, without a column value.
     */
    suspend fun addExisting(projectId: String, c: ProjectCandidate, field: ProjectField?, option: ProjectOption?): ProjectItem {
        val r = run(ADD, buildJsonObject { put("p", projectId); put("c", c.contentId) })
        val itemId = r.data?.obj("addProjectV2ItemById")?.obj("item")?.str("id") ?: throw r.failure()
        return c.asItem(itemId, placeIn(projectId, itemId, field, option))
    }

    /** A quick note that is not an issue yet. Returns the new card. */
    suspend fun addDraft(projectId: String, title: String, body: String, field: ProjectField?, option: ProjectOption?): ProjectItem {
        val r = run(ADD_DRAFT, buildJsonObject {
            put("p", projectId); put("t", title.trim())
            if (body.isNotBlank()) put("b", body.trim())
        })
        val itemId = r.data?.obj("addProjectV2DraftIssue")?.obj("projectItem")?.str("id") ?: throw r.failure()
        return ProjectItem(
            id = itemId, kind = ItemKind.DRAFT, title = title.trim(), number = null, repo = null, url = null, state = null,
            isDraftPull = false, body = body.trim().ifBlank { null }, assignees = emptyList(), labels = emptyList(),
            values = placeIn(projectId, itemId, field, option),
        )
    }

    /** Takes a card off the board. The issue or pull request itself is untouched. */
    suspend fun removeItem(projectId: String, itemId: String) {
        val r = run(REMOVE, buildJsonObject { put("p", projectId); put("i", itemId) })
        if (r.data?.obj("deleteProjectV2Item") == null) throw r.failure()
    }

    /** Moves a fresh card into a column. A failure here must not undo the add, so it only reports "no value". */
    private suspend fun placeIn(projectId: String, itemId: String, field: ProjectField?, option: ProjectOption?): Map<String, String> {
        if (field == null || option == null) return emptyMap()
        return try {
            setOption(projectId, itemId, field.id, option.id)
            mapOf(field.id to option.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private companion object {
        const val MAX_ITEMS = 300

        // § stands for the GraphQL variable sigil, so the Kotlin string needs no escaping.
        fun String.gql() = replace('§', '$')

        const val PROJECT_FIELDS = """
            id number title url shortDescription closed public updatedAt
            items { totalCount }
        """

        val OVERVIEW_ME = """
            query {
              viewer {
                login avatarUrl
                projectsV2(first: 40, orderBy: {field: UPDATED_AT, direction: DESC}) { nodes { $PROJECT_FIELDS } }
              }
            }
        """.trimIndent()

        val OVERVIEW_ORGS = """
            query {
              viewer {
                login
                organizations(first: 30) {
                  nodes {
                    login avatarUrl
                    projectsV2(first: 30, orderBy: {field: UPDATED_AT, direction: DESC}) { nodes { $PROJECT_FIELDS } }
                  }
                }
              }
            }
        """.trimIndent()

        val PROJECT = """
            query(§id: ID!, §after: String) {
              node(id: §id) {
                ... on ProjectV2 {
                  number title url shortDescription closed
                  owner { ... on User { login } ... on Organization { login } }
                  fields(first: 40) {
                    nodes { ... on ProjectV2SingleSelectField { id name options { id name color } } }
                  }
                  items(first: 50, after: §after) {
                    totalCount
                    pageInfo { hasNextPage endCursor }
                    nodes {
                      id isArchived
                      content {
                        __typename
                        ... on Issue {
                          number title state url repository { nameWithOwner }
                          assignees(first: 3) { nodes { login avatarUrl } }
                          labels(first: 4) { nodes { name color } }
                        }
                        ... on PullRequest {
                          number title state isDraft url repository { nameWithOwner }
                          assignees(first: 3) { nodes { login avatarUrl } }
                          labels(first: 4) { nodes { name color } }
                        }
                        ... on DraftIssue { title body }
                      }
                      fieldValues(first: 20) {
                        nodes {
                          ... on ProjectV2ItemFieldSingleSelectValue {
                            optionId
                            field { ... on ProjectV2SingleSelectField { id } }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val OWNERS = """
            query {
              viewer {
                id login
                organizations(first: 50) { nodes { id login } }
              }
            }
        """.trimIndent()

        val CREATE = """
            mutation(§o: ID!, §t: String!) {
              createProjectV2(input: {ownerId: §o, title: §t}) { projectV2 { id } }
            }
        """.trimIndent()

        val UPDATE = """
            mutation(§p: ID!, §d: String, §pub: Boolean) {
              updateProjectV2(input: {projectId: §p, shortDescription: §d, public: §pub}) { projectV2 { id } }
            }
        """.trimIndent()

        val SET_CLOSED = """
            mutation(§p: ID!, §c: Boolean!) {
              updateProjectV2(input: {projectId: §p, closed: §c}) { projectV2 { id } }
            }
        """.trimIndent()

        val DELETE = """
            mutation(§p: ID!) {
              deleteProjectV2(input: {projectId: §p}) { projectV2 { id } }
            }
        """.trimIndent()

        val VIEWER = "query { viewer { login } }"

        val SEARCH = """
            query(§q: String!) {
              search(query: §q, type: ISSUE, first: 25) {
                nodes {
                  __typename
                  ... on Issue {
                    id number title state url repository { nameWithOwner }
                    assignees(first: 3) { nodes { login avatarUrl } }
                    labels(first: 4) { nodes { name color } }
                  }
                  ... on PullRequest {
                    id number title state isDraft url repository { nameWithOwner }
                    assignees(first: 3) { nodes { login avatarUrl } }
                    labels(first: 4) { nodes { name color } }
                  }
                }
              }
            }
        """.trimIndent()

        val ADD = """
            mutation(§p: ID!, §c: ID!) {
              addProjectV2ItemById(input: {projectId: §p, contentId: §c}) { item { id } }
            }
        """.trimIndent()

        val ADD_DRAFT = """
            mutation(§p: ID!, §t: String!, §b: String) {
              addProjectV2DraftIssue(input: {projectId: §p, title: §t, body: §b}) { projectItem { id } }
            }
        """.trimIndent()

        val REMOVE = """
            mutation(§p: ID!, §i: ID!) {
              deleteProjectV2Item(input: {projectId: §p, itemId: §i}) { deletedItemId }
            }
        """.trimIndent()

        val CLEAR = """
            mutation(§p: ID!, §i: ID!, §f: ID!) {
              clearProjectV2ItemFieldValue(input: {projectId: §p, itemId: §i, fieldId: §f}) { projectV2Item { id } }
            }
        """.trimIndent()

        val MOVE = """
            mutation(§p: ID!, §i: ID!, §f: ID!, §o: String!) {
              updateProjectV2ItemFieldValue(input: {projectId: §p, itemId: §i, fieldId: §f, value: {singleSelectOptionId: §o}}) {
                projectV2Item { id }
              }
            }
        """.trimIndent()
    }
}

// ---------- tiny JSON readers (a missing or null field is just null) ----------

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
