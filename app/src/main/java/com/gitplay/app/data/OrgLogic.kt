package com.gitplay.app.data

import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhUser

/** Who an invitation is for: a GitHub username or an email address. */
sealed interface Invitee {
    data class Username(val login: String) : Invitee
    data class Email(val address: String) : Invitee
}

private val USERNAME = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Reads what was typed in an invite box. Null when it is neither a username nor an email address. */
fun parseInvitee(input: String): Invitee? {
    val text = input.trim().removePrefix("@")
    return when {
        text.isEmpty() -> null
        '@' in text -> if (EMAIL.matches(text)) Invitee.Email(text) else null
        USERNAME.matches(text) -> Invitee.Username(text)
        else -> null
    }
}

/** A member of an organization, with whether they are an owner. */
data class OrgMember(val user: GhUser, val owner: Boolean)

enum class MemberFilter(val label: String) {
    ALL("Everyone"), OWNERS("Owners"), MEMBERS("Members"),
}

/** Owners first, then by name; the search matches the username. */
fun arrangeMembers(members: List<OrgMember>, query: String, filter: MemberFilter): List<OrgMember> {
    val q = query.trim().removePrefix("@")
    return members
        .filter { m ->
            when (filter) {
                MemberFilter.ALL -> true
                MemberFilter.OWNERS -> m.owner
                MemberFilter.MEMBERS -> !m.owner
            }
        }
        .filter { q.isEmpty() || it.user.login.contains(q, ignoreCase = true) }
        .sortedWith(compareByDescending<OrgMember> { it.owner }.thenBy { it.user.login.lowercase() })
}

/** What GitHub will call a team in its address: lowercase words joined by hyphens. */
fun teamSlug(name: String): String =
    name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

fun inviteRoleLabel(role: String): String = when (role) {
    "admin" -> "Owner"
    "billing_manager" -> "Billing manager"
    else -> "Member"
}

/** The line shown under a pending invitation. */
fun inviteSummary(invite: GhOrgInvite): String = buildList {
    add(inviteRoleLabel(invite.role))
    invite.createdAt?.take(10)?.takeIf { it.length == 10 }?.let { add("sent $it") }
    invite.inviter?.login?.takeIf { it.isNotBlank() }?.let { add("by $it") }
    if (invite.failedAt != null) add("failed")
}.joinToString(" · ")

/** The choices for what every member can do on every repository. */
val DEFAULT_PERMISSIONS: List<Pair<String, String>> = listOf(
    "none" to "No access",
    "read" to "Read",
    "write" to "Write",
    "admin" to "Admin",
)
