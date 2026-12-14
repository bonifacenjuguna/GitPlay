package com.gitplay.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** An organization with the settings only its owners can see. Everything beyond the profile is optional. */
@Serializable
data class GhOrgDetail(
    val login: String,
    val id: Long = 0,
    @SerialName("avatar_url") val avatarUrl: String = "",
    val name: String? = null,
    val description: String? = null,
    val company: String? = null,
    val blog: String? = null,
    val location: String? = null,
    val email: String? = null,
    @SerialName("twitter_username") val twitter: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    @SerialName("default_repository_permission") val defaultRepositoryPermission: String? = null,
    @SerialName("members_can_create_repositories") val membersCanCreateRepositories: Boolean? = null,
    @SerialName("two_factor_requirement_enabled") val twoFactorRequired: Boolean? = null,
)

/** Your standing in an organization: "admin" (owner) or "member", and whether it is "active" or "pending". */
@Serializable
data class GhOrgRole(
    val state: String = "active",
    val role: String = "member",
)

@Serializable
data class GhOrgInvite(
    val id: Long = 0,
    val login: String? = null,
    val email: String? = null,
    /** "admin", "direct_member" or "billing_manager". */
    val role: String = "direct_member",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("failed_at") val failedAt: String? = null,
    val inviter: GhActor? = null,
)

@Serializable
data class GhTeam(
    val id: Long = 0,
    val name: String = "",
    val slug: String = "",
    val description: String? = null,
    /** "secret" or "closed". */
    val privacy: String = "closed",
    val permission: String = "pull",
    @SerialName("html_url") val htmlUrl: String = "",
)
