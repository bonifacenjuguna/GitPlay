package com.gitplay.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Url

/** Repository administration. Paths are built by [RepoAdmin], which encodes every part a person typed. */
interface RepoAdminApi {
    @GET suspend fun get(@Url url: String): JsonElement
    @POST suspend fun post(@Url url: String, @Body body: JsonObject): Response<Unit>
    @PUT suspend fun put(@Url url: String, @Body body: JsonObject): Response<Unit>
    @PATCH suspend fun patch(@Url url: String, @Body body: JsonObject): Response<Unit>
    @DELETE suspend fun delete(@Url url: String): Response<Unit>
}

data class Collaborator(val login: String, val role: String)
data class Invitation(val id: Long, val who: String, val role: String, val repo: String)
data class DeployKey(val id: Long, val title: String, val key: String, val readOnly: Boolean)
data class Webhook(val id: Long, val url: String, val events: List<String>, val active: Boolean)
data class Variable(val name: String, val value: String)
data class BranchRow(val name: String, val isProtected: Boolean)

/** What GitHub calls each level, and what a person calls it. */
enum class Role(val api: String, val label: String, val hint: String) {
    READ("pull", "Read", "View and clone"),
    TRIAGE("triage", "Triage", "Manage issues and pull requests"),
    WRITE("push", "Write", "Push code"),
    MAINTAIN("maintain", "Maintain", "Manage without destructive actions"),
    ADMIN("admin", "Admin", "Everything");

    companion object {
        /** Invitations say "read" and "write" where the collaborator calls say "pull" and "push". */
        fun from(text: String): Role = entries.firstOrNull { it.api == text || it.label.equals(text, ignoreCase = true) } ?: READ
    }
}

/** The checks made before anything is sent. Pure. */
object AdminRules {
    private val PUBLIC_KEY = Regex("^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp(256|384|521)|sk-ssh-ed25519@openssh\\.com|sk-ecdsa-sha2-nistp256@openssh\\.com) [A-Za-z0-9+/]+={0,3}( .*)?$")

    /** A private key must never leave the phone, so anything that isn't a single public key is refused. */
    fun publicKeyProblem(text: String): String? {
        val key = text.trim()
        return when {
            "PRIVATE KEY" in key.uppercase() -> "That is a private key. Never share it. Paste the .pub file instead."
            '\n' in key -> "Paste one key, on a single line."
            !PUBLIC_KEY.matches(key) -> "That doesn’t look like a public SSH key. It starts with ssh-ed25519 or ssh-rsa."
            else -> null
        }
    }

    fun topicProblem(topic: String): String? =
        if (topic.matches(Regex("[a-z0-9][a-z0-9-]{0,49}"))) null else "Lowercase letters, numbers and dashes, up to 50."

    fun variableNameProblem(name: String): String? = when {
        !name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) -> "Letters, numbers and underscores; don’t start with a number."
        name.startsWith("GITHUB_", ignoreCase = true) -> "Names starting with GITHUB_ are reserved."
        else -> null
    }

    fun webhookProblem(url: String): String? =
        if (url.trim().matches(Regex("https?://[^\\s/]+(/\\S*)?"))) null else "Enter a full address, starting with https://"
}

class RepoAdmin(private val api: RepoAdminApi) {
    private fun part(text: String) = java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    private fun repo(owner: String, name: String) = "repos/${part(owner)}/${part(name)}"

    private fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())
    private fun JsonElement?.list(): List<JsonObject> = (this as? JsonArray)?.map { it.obj() }.orEmpty()
    private fun JsonElement?.text(): String = if (this == null || this is JsonNull) "" else (this as? JsonPrimitive)?.content.orEmpty()
    private fun JsonElement?.id(): Long = text().toLongOrNull() ?: 0L

    /** Runs a write and turns GitHub's explanation of a refusal into the error message. */
    private suspend fun send(call: suspend () -> Response<Unit>) {
        val r = call()
        if (r.isSuccessful) return
        val said = runCatching {
            val body = Json.parseToJsonElement(r.errorBody()?.string().orEmpty()).obj()
            val first = (body["errors"] as? JsonArray)?.firstOrNull()
            (first as? JsonObject)?.get("message").text().ifBlank { body["message"].text() }
        }.getOrDefault("")
        if (r.code() == 422 && said.isNotBlank()) throw AuthException(said)
        throw HttpException(r)
    }

    // ----- People -----

    suspend fun collaborators(o: String, n: String): List<Collaborator> =
        api.get("${repo(o, n)}/collaborators?affiliation=direct&per_page=100").list()
            .map { Collaborator(it["login"].text(), it["role_name"].text()) }

    /** Also changes the level of someone who already has access. */
    suspend fun invite(o: String, n: String, login: String, role: Role) =
        send { api.put("${repo(o, n)}/collaborators/${part(login)}", buildJsonObject { put("permission", role.api) }) }

    suspend fun removeCollaborator(o: String, n: String, login: String) =
        send { api.delete("${repo(o, n)}/collaborators/${part(login)}") }

    suspend fun invitations(o: String, n: String): List<Invitation> =
        api.get("${repo(o, n)}/invitations?per_page=100").list()
            .map { Invitation(it["id"].id(), it["invitee"].obj()["login"].text(), it["permissions"].text(), "$o/$n") }

    suspend fun cancelInvitation(o: String, n: String, id: Long) = send { api.delete("${repo(o, n)}/invitations/$id") }

    suspend fun myInvitations(): List<Invitation> =
        api.get("user/repository_invitations?per_page=100").list()
            .map { Invitation(it["id"].id(), it["inviter"].obj()["login"].text(), it["permissions"].text(), it["repository"].obj()["full_name"].text()) }

    suspend fun answerInvitation(id: Long, accept: Boolean) = send {
        if (accept) api.patch("user/repository_invitations/$id", JsonObject(emptyMap())) else api.delete("user/repository_invitations/$id")
    }

    // ----- Deploy keys -----

    suspend fun keys(o: String, n: String): List<DeployKey> =
        api.get("${repo(o, n)}/keys?per_page=100").list()
            .map { DeployKey(it["id"].id(), it["title"].text(), it["key"].text(), it["read_only"].text() != "false") }

    suspend fun addKey(o: String, n: String, title: String, key: String, readOnly: Boolean) {
        AdminRules.publicKeyProblem(key)?.let { throw AuthException(it) }
        send { api.post("${repo(o, n)}/keys", buildJsonObject { put("title", title); put("key", key.trim()); put("read_only", readOnly) }) }
    }

    suspend fun removeKey(o: String, n: String, id: Long) = send { api.delete("${repo(o, n)}/keys/$id") }

    // ----- Topics -----

    suspend fun topics(o: String, n: String): List<String> =
        (api.get("${repo(o, n)}/topics").obj()["names"] as? JsonArray)?.map { it.text() }.orEmpty()

    suspend fun setTopics(o: String, n: String, topics: List<String>) =
        send { api.put("${repo(o, n)}/topics", buildJsonObject { putJsonArray("names") { topics.forEach { add(it) } } }) }

    // ----- Webhooks -----

    suspend fun hooks(o: String, n: String): List<Webhook> =
        api.get("${repo(o, n)}/hooks?per_page=100").list().map { h ->
            Webhook(
                h["id"].id(), h["config"].obj()["url"].text(),
                (h["events"] as? JsonArray)?.map { it.text() }.orEmpty(), h["active"].text() == "true",
            )
        }

    suspend fun addHook(o: String, n: String, url: String, secret: String, everything: Boolean) {
        AdminRules.webhookProblem(url)?.let { throw AuthException(it) }
        send {
            api.post("${repo(o, n)}/hooks", buildJsonObject {
                put("name", "web")
                put("active", true)
                putJsonArray("events") { add(if (everything) "*" else "push") }
                putJsonObject("config") {
                    put("url", url.trim())
                    put("content_type", "json")
                    if (secret.isNotEmpty()) put("secret", secret)
                }
            })
        }
    }

    suspend fun pingHook(o: String, n: String, id: Long) = send { api.post("${repo(o, n)}/hooks/$id/pings", JsonObject(emptyMap())) }
    suspend fun removeHook(o: String, n: String, id: Long) = send { api.delete("${repo(o, n)}/hooks/$id") }

    // ----- Actions variables (plain settings; secrets are a different thing and aren't shown here) -----

    suspend fun variables(o: String, n: String): List<Variable> =
        api.get("${repo(o, n)}/actions/variables?per_page=30").obj()["variables"].list()
            .map { Variable(it["name"].text(), it["value"].text()) }

    suspend fun saveVariable(o: String, n: String, name: String, value: String, exists: Boolean) {
        AdminRules.variableNameProblem(name)?.let { throw AuthException(it) }
        val body = buildJsonObject { put("name", name); put("value", value) }
        send { if (exists) api.patch("${repo(o, n)}/actions/variables/${part(name)}", body) else api.post("${repo(o, n)}/actions/variables", body) }
    }

    suspend fun removeVariable(o: String, n: String, name: String) = send { api.delete("${repo(o, n)}/actions/variables/${part(name)}") }

    // ----- Branch protection -----

    suspend fun branches(o: String, n: String): List<BranchRow> =
        api.get("${repo(o, n)}/branches?per_page=100").list().map { BranchRow(it["name"].text(), it["protected"].text() == "true") }

    /** Only offered for branches without rules, because this call replaces whatever rules there are. */
    suspend fun protect(o: String, n: String, branch: String, requireReview: Boolean, adminsToo: Boolean) = send {
        api.put("${repo(o, n)}/branches/${part(branch)}/protection", buildJsonObject {
            put("required_status_checks", JsonNull)
            put("enforce_admins", adminsToo)
            if (requireReview) putJsonObject("required_pull_request_reviews") { put("required_approving_review_count", 1) }
            else put("required_pull_request_reviews", JsonNull)
            put("restrictions", JsonNull)
            put("allow_force_pushes", false)
            put("allow_deletions", false)
        })
    }

    suspend fun unprotect(o: String, n: String, branch: String) = send { api.delete("${repo(o, n)}/branches/${part(branch)}/protection") }

    // ----- Transfer -----

    suspend fun transfer(o: String, n: String, newOwner: String) =
        send { api.post("${repo(o, n)}/transfer", buildJsonObject { put("new_owner", newOwner) }) }
}
