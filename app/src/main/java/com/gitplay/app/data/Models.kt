package com.gitplay.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GhUser(
    val login: String,
    val id: Long,
    @SerialName("avatar_url") val avatarUrl: String,
    val name: String? = null,
    val bio: String? = null,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
    val email: String? = null,
    @SerialName("html_url") val htmlUrl: String,
    @SerialName("public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class GhOwner(
    val login: String,
    @SerialName("avatar_url") val avatarUrl: String = "",
)

@Serializable
data class GhLicense(val name: String? = null)

@Serializable
data class GhRepo(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val description: String? = null,
    @SerialName("private") val isPrivate: Boolean = false,
    val language: String? = null,
    @SerialName("stargazers_count") val stars: Int = 0,
    @SerialName("forks_count") val forks: Int = 0,
    @SerialName("open_issues_count") val openIssues: Int = 0,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("html_url") val htmlUrl: String = "",
    val fork: Boolean = false,
    val archived: Boolean = false,
    val topics: List<String> = emptyList(),
    val license: GhLicense? = null,
    val owner: GhOwner,
)

@Serializable
data class GhContent(
    val name: String,
    val path: String,
    val type: String,
    val size: Long = 0,
)

data class FileResult(val text: String?, val truncated: Boolean)

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresIn: Int,
    val interval: Int = 5,
)

@Serializable
data class AccessTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val interval: Int? = null,
)

@Serializable
data class GhBranch(
    val name: String,
    @SerialName("protected") val isProtected: Boolean = false,
)

@Serializable
data class GhCommitAuthor(
    val name: String? = null,
    val date: String? = null,
)

@Serializable
data class GhCommitDetail(
    val message: String = "",
    val author: GhCommitAuthor? = null,
)

@Serializable
data class GhCommitUser(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
)

@Serializable
data class GhCommit(
    val sha: String,
    val commit: GhCommitDetail,
    val author: GhCommitUser? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GhSearchResult(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<GhRepo> = emptyList(),
)
