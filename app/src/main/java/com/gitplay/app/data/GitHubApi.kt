package com.gitplay.app.data

import com.gitplay.app.data.model.SocialAccount
import com.gitplay.app.data.model.AccessTokenResponse
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCodeSearch
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhCommitFull
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhLicenseTemplate
import com.gitplay.app.data.model.GhContributor
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.data.model.GhInstallations
import com.gitplay.app.data.model.GhOrgDetail
import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhOrgMembership
import com.gitplay.app.data.model.GhOrgRole
import com.gitplay.app.data.model.GhTeam
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhIssueSearch
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhRateLimit
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhJobs
import com.gitplay.app.data.model.GhRun
import com.gitplay.app.data.model.GhRuns
import com.gitplay.app.data.model.GhSearchResult
import com.gitplay.app.data.model.GhTree
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.model.GhUserSearch
import com.gitplay.app.data.model.IssueState
import com.gitplay.app.data.model.NewComment
import com.gitplay.app.data.model.NewIssue
import com.gitplay.app.data.model.GhActor
import com.gitplay.app.data.model.GhCompare
import com.gitplay.app.data.model.GhFileWrite
import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhGitRef
import com.gitplay.app.data.model.GhLabel
import com.gitplay.app.data.model.GhMergeResult
import com.gitplay.app.data.model.GhReaction
import com.gitplay.app.data.model.GhReview
import com.gitplay.app.data.model.GhWorkflows
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApi {
    // ----- Account -----
    @GET("user")
    suspend fun getUser(): GhUser

    @Headers("Cache-Control: no-cache") // revalidate by ETag, so refresh is never stale
    @GET("user/repos")
    suspend fun getRepos(
        @Query("per_page") perPage: Int,
        @Query("page") page: Int,
        @Query("sort") sort: String = "pushed", // "updated" ignores plain pushes, so freshly pushed repos sank
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member",
    ): List<GhRepo>

    /** Where the GitHub App is installed for this user. GitHub App tokens only see repositories in these. */
    @GET("user/installations")
    suspend fun getInstallations(@Query("per_page") perPage: Int = 100): GhInstallations

    @GET("user/orgs")
    suspend fun getOrgs(@Query("per_page") perPage: Int = 100): List<GhUser>

    /** Another way to ask for your organizations; some sign-in types answer this when "user/orgs" comes back empty. */
    @GET("user/memberships/orgs")
    suspend fun getOrgMemberships(@Query("per_page") perPage: Int = 100): List<GhOrgMembership>

    /** Every repository of an organization that this sign-in can see (Spaces: the Repos tab of an organization). */
    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/repos")
    suspend fun getOrgRepos(
        @Path("org") org: String,
        @Query("type") type: String = "all",
        @Query("sort") sort: String = "pushed",
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhRepo>

    /** One member per page, so the `Link` header's last page is the member count (Spaces: the Pulse header). */
    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/members")
    suspend fun getOrgMemberPage(
        @Path("org") org: String,
        @Query("per_page") perPage: Int = 1,
    ): retrofit2.Response<List<GhUser>>

    /** The latest failed workflow run of a repository, always revalidated (Spaces: Pulse "Needs attention"). */
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun getFailedRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("status") status: String = "failure",
        @Query("per_page") perPage: Int = 1,
    ): GhRuns

    @GET("rate_limit")
    suspend fun getRateLimit(): GhRateLimit

    // ----- Stars -----
    @GET("user/starred")
    suspend fun getStarred(
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhRepo>

    @GET("user/starred/{owner}/{repo}")
    suspend fun isStarred(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    @PUT("user/starred/{owner}/{repo}")
    suspend fun star(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    @DELETE("user/starred/{owner}/{repo}")
    suspend fun unstar(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    // ----- People -----
    @GET("users/{login}")
    suspend fun getUserByLogin(@Path("login") login: String): GhUser

    @GET("users/{login}/repos")
    suspend fun getUserRepos(
        @Path("login") login: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
        @Query("sort") sort: String = "pushed",
    ): List<GhRepo>

    @GET("users/{login}/followers")
    suspend fun getFollowers(
        @Path("login") login: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhUser>

    @GET("users/{login}/following")
    suspend fun getFollowing(
        @Path("login") login: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhUser>

    @Headers("Cache-Control: no-cache")
    @GET("users/{login}/following/{target}")
    suspend fun userFollows(@Path("login") login: String, @Path("target") target: String): retrofit2.Response<Unit>

    @GET("user/following/{login}")
    suspend fun isFollowing(@Path("login") login: String): retrofit2.Response<Unit>

    @PUT("user/following/{login}")
    suspend fun follow(@Path("login") login: String): retrofit2.Response<Unit>

    @DELETE("user/following/{login}")
    suspend fun unfollow(@Path("login") login: String): retrofit2.Response<Unit>

    // ----- Repository -----
    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(@Path("owner") owner: String, @Path("repo") repo: String): GhRepo

    @GET("licenses/{key}")
    suspend fun getLicenseTemplate(@Path("key") key: String): GhLicenseTemplate

    @GET("repos/{owner}/{repo}/contents")
    suspend fun getRootContents(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("ref") ref: String? = null,
    ): List<GhContent>

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getContents(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Query("ref") ref: String? = null,
    ): List<GhContent>

    @Headers("Accept: application/vnd.github.html+json", "Cache-Control: no-cache") // GitHub renders it
    @GET("repos/{owner}/{repo}/readme")
    suspend fun getReadme(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("ref") ref: String? = null,
    ): ResponseBody

    @Headers("Accept: application/vnd.github.raw+json")
    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getRawFile(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Query("ref") ref: String? = null,
    ): ResponseBody

    @GET("repos/{owner}/{repo}/branches")
    suspend fun getBranches(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
    ): List<GhBranch>

    @GET("repos/{owner}/{repo}/languages")
    suspend fun getLanguages(@Path("owner") owner: String, @Path("repo") repo: String): Map<String, Long>

    @GET("repos/{owner}/{repo}/contributors")
    suspend fun getContributors(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
    ): List<GhContributor>

    @GET("repos/{owner}/{repo}/git/trees/{ref}")
    suspend fun getTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("ref") ref: String,
        @Query("recursive") recursive: Int = 1,
    ): GhTree

    // ----- Commits -----
    @GET("repos/{owner}/{repo}/commits")
    suspend fun getCommits(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("sha") ref: String? = null,
        @Query("path") path: String? = null,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhCommit>

    @GET("repos/{owner}/{repo}/commits/{sha}")
    suspend fun getCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("sha") sha: String,
    ): GhCommitFull

    // ----- Issues & pull requests -----
    @GET("repos/{owner}/{repo}/issues/{number}")
    suspend fun getIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
    ): GhIssue

    @GET("repos/{owner}/{repo}/issues/{number}/comments")
    suspend fun getComments(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhComment>

    @POST("repos/{owner}/{repo}/issues/{number}/comments")
    suspend fun postComment(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Body body: NewComment,
    ): GhComment

    @PATCH("repos/{owner}/{repo}/issues/{number}")
    suspend fun setIssueState(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Body body: IssueState,
    ): GhIssue

    @POST("repos/{owner}/{repo}/issues")
    suspend fun createIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: NewIssue,
    ): GhIssue

    @GET("repos/{owner}/{repo}/pulls/{number}")
    suspend fun getPull(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
    ): GhPull

    @GET("repos/{owner}/{repo}/pulls/{number}/files")
    suspend fun getPullFiles(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhFileChange>

    // ----- Releases & Actions -----
    @GET("repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 20,
        @Query("page") page: Int = 1,
    ): List<GhRelease>

    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun getRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 20,
        @Query("page") page: Int = 1,
    ): GhRuns

    /**
     * Workflow-run watching. Pass `"no-cache"` as [cacheControl] to make OkHttp revalidate with the ETag:
     * GitHub answers 304 for free (it does not count against the rate limit) but we never see a stale run.
     */
    @GET("repos/{owner}/{repo}/actions/runs/{run_id}")
    suspend fun getRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
        @Header("Cache-Control") cacheControl: String? = null,
    ): GhRun

    @GET("repos/{owner}/{repo}/actions/runs/{run_id}/jobs")
    suspend fun getRunJobs(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
        @Query("filter") filter: String = "latest",
        @Query("per_page") perPage: Int = 100,
        @Header("Cache-Control") cacheControl: String? = null,
    ): GhJobs

    /** Same list as [getRuns] but always revalidated; used by the background watcher. */
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun pollRuns(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 30,
    ): GhRuns

    // =====================================================================
    // Write endpoints. Bodies are JsonObject so that false / null values are always sent.
    // =====================================================================

    // ----- Profile -----
    @Headers("Cache-Control: no-cache")
    @GET("users/{login}/social_accounts")
    suspend fun socials(@Path("login") login: String): List<SocialAccount>

    @POST("user/social_accounts")
    suspend fun addSocials(@Body body: JsonObject): List<SocialAccount>

    @retrofit2.http.HTTP(method = "DELETE", path = "user/social_accounts", hasBody = true)
    suspend fun removeSocials(@Body body: JsonObject): retrofit2.Response<Unit>

    @PATCH("user")
    suspend fun updateProfile(@Body body: JsonObject): GhUser

    // ----- Repositories -----
    @POST("user/repos")
    suspend fun createUserRepo(@Body body: JsonObject): GhRepo

    @POST("orgs/{org}/repos")
    suspend fun createOrgRepo(@Path("org") org: String, @Body body: JsonObject): GhRepo

    // ----- Organization management -----
    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}")
    suspend fun orgDetail(@Path("org") org: String): GhOrgDetail

    @PATCH("orgs/{org}")
    suspend fun updateOrg(@Path("org") org: String, @Body body: JsonObject): GhOrgDetail

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/members")
    suspend fun orgMembers(
        @Path("org") org: String,
        @Query("role") role: String = "all",
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhUser>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/memberships/{login}")
    suspend fun orgRole(@Path("org") org: String, @Path("login") login: String): GhOrgRole

    /** Invites a person (or changes the role of a member). [body] holds "role": "member" or "admin". */
    @PUT("orgs/{org}/memberships/{login}")
    suspend fun setOrgRole(@Path("org") org: String, @Path("login") login: String, @Body body: JsonObject): GhOrgRole

    @DELETE("orgs/{org}/members/{login}")
    suspend fun removeOrgMember(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/public_members/{login}")
    suspend fun isPublicMember(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @PUT("orgs/{org}/public_members/{login}")
    suspend fun publicizeMembership(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @DELETE("orgs/{org}/public_members/{login}")
    suspend fun concealMembership(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/invitations")
    suspend fun orgInvites(@Path("org") org: String, @Query("per_page") perPage: Int = 100): List<GhOrgInvite>

    @POST("orgs/{org}/invitations")
    suspend fun inviteByEmail(@Path("org") org: String, @Body body: JsonObject): GhOrgInvite

    @DELETE("orgs/{org}/invitations/{id}")
    suspend fun cancelOrgInvite(@Path("org") org: String, @Path("id") id: Long): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/outside_collaborators")
    suspend fun outsideCollaborators(
        @Path("org") org: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhUser>

    @DELETE("orgs/{org}/outside_collaborators/{login}")
    suspend fun removeOutsideCollaborator(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/teams")
    suspend fun orgTeams(
        @Path("org") org: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhTeam>

    @POST("orgs/{org}/teams")
    suspend fun createTeam(@Path("org") org: String, @Body body: JsonObject): GhTeam

    @DELETE("orgs/{org}/teams/{slug}")
    suspend fun deleteTeam(@Path("org") org: String, @Path("slug") slug: String): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/teams/{slug}/members")
    suspend fun teamMembers(
        @Path("org") org: String,
        @Path("slug") slug: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhUser>

    @PUT("orgs/{org}/teams/{slug}/memberships/{login}")
    suspend fun addTeamMember(
        @Path("org") org: String,
        @Path("slug") slug: String,
        @Path("login") login: String,
    ): retrofit2.Response<Unit>

    @DELETE("orgs/{org}/teams/{slug}/memberships/{login}")
    suspend fun removeTeamMember(
        @Path("org") org: String,
        @Path("slug") slug: String,
        @Path("login") login: String,
    ): retrofit2.Response<Unit>

    /** People you have blocked on your own account (needs the "user" scope). */
    @Headers("Cache-Control: no-cache")
    @GET("user/blocks")
    suspend fun myBlocks(@Query("per_page") perPage: Int = 100, @Query("page") page: Int = 1): List<GhUser>

    @PUT("user/blocks/{login}")
    suspend fun blockUser(@Path("login") login: String): retrofit2.Response<Unit>

    @DELETE("user/blocks/{login}")
    suspend fun unblockUser(@Path("login") login: String): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("orgs/{org}/blocks")
    suspend fun orgBlocks(@Path("org") org: String, @Query("per_page") perPage: Int = 100): List<GhUser>

    @PUT("orgs/{org}/blocks/{login}")
    suspend fun blockInOrg(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @DELETE("orgs/{org}/blocks/{login}")
    suspend fun unblockInOrg(@Path("org") org: String, @Path("login") login: String): retrofit2.Response<Unit>

    @PATCH("repos/{owner}/{repo}")
    suspend fun updateRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): GhRepo

    @DELETE("repos/{owner}/{repo}")
    suspend fun deleteRepo(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    @PUT("repos/{owner}/{repo}/topics")
    suspend fun setTopics(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): retrofit2.Response<Unit>

    @POST("repos/{owner}/{repo}/forks")
    suspend fun forkRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): GhRepo

    @GET("repos/{owner}/{repo}/subscription")
    suspend fun getSubscription(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    @PUT("repos/{owner}/{repo}/subscription")
    suspend fun subscribe(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): retrofit2.Response<Unit>

    @DELETE("repos/{owner}/{repo}/subscription")
    suspend fun unsubscribe(@Path("owner") owner: String, @Path("repo") repo: String): retrofit2.Response<Unit>

    // ----- Files -----
    /** Metadata (including the blob sha needed to update or delete) of one file. */
    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getFileInfo(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Query("ref") ref: String? = null,
        @Header("Cache-Control") cacheControl: String? = null,
    ): GhContent

    @PUT("repos/{owner}/{repo}/contents/{path}")
    suspend fun putFile(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Body body: JsonObject,
    ): GhFileWrite

    @HTTP(method = "DELETE", path = "repos/{owner}/{repo}/contents/{path}", hasBody = true)
    suspend fun deleteFile(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Body body: JsonObject,
    ): GhFileWrite

    // ----- Raw Git objects -----
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/git/commits/{sha}")
    suspend fun getGitCommit(@Path("owner") owner: String, @Path("repo") repo: String, @Path("sha") sha: String): JsonObject

    @POST("repos/{owner}/{repo}/merges")
    suspend fun mergeRefs(@Path("owner") owner: String, @Path("repo") repo: String, @Body body: JsonObject): retrofit2.Response<Unit>

    // ----- Artifacts -----
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/actions/runs/{run}/artifacts")
    suspend fun getRunArtifacts(
        @Path("owner") owner: String, @Path("repo") repo: String, @Path("run") run: Long,
        @Query("per_page") perPage: Int = 100,
    ): com.gitplay.app.data.model.GhArtifacts

    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/actions/artifacts")
    suspend fun getArtifacts(
        @Path("owner") owner: String, @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 50,
    ): com.gitplay.app.data.model.GhArtifacts

    // ----- Branches -----
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}")
    suspend fun getBranchRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch", encoded = true) branch: String,
    ): GhGitRef

    // Git Data API: lets many files land in ONE commit (blobs -> tree -> commit -> move the branch).
    @POST("repos/{owner}/{repo}/git/blobs")
    suspend fun createBlob(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): com.gitplay.app.data.model.GhGitObject

    @POST("repos/{owner}/{repo}/git/trees")
    suspend fun createTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): com.gitplay.app.data.model.GhGitObject

    @POST("repos/{owner}/{repo}/git/commits")
    suspend fun createCommit(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): com.gitplay.app.data.model.GhGitObject

    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun updateRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch", encoded = true) branch: String,
        @Body body: JsonObject,
    ): GhGitRef

    @POST("repos/{owner}/{repo}/git/refs")
    suspend fun createRef(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): GhGitRef

    @DELETE("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun deleteBranch(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch", encoded = true) branch: String,
    ): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/compare/{basehead}")
    suspend fun compare(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("basehead", encoded = true) basehead: String,
    ): GhCompare

    // ----- Issues, comments, reactions -----
    @PATCH("repos/{owner}/{repo}/issues/{number}")
    suspend fun updateIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Body body: JsonObject,
    ): GhIssue

    @PATCH("repos/{owner}/{repo}/issues/comments/{id}")
    suspend fun editComment(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("id") id: Long,
        @Body body: JsonObject,
    ): GhComment

    @DELETE("repos/{owner}/{repo}/issues/comments/{id}")
    suspend fun deleteComment(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("id") id: Long,
    ): retrofit2.Response<Unit>

    @GET("repos/{owner}/{repo}/labels")
    suspend fun getLabels(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
    ): List<GhLabel>

    @GET("repos/{owner}/{repo}/assignees")
    suspend fun getAssignees(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
    ): List<GhActor>

    /** [target] is the issue number ("12") or "comments/{id}" for a comment. */
    @POST("repos/{owner}/{repo}/issues/{target}/reactions")
    suspend fun addReaction(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("target", encoded = true) target: String,
        @Body body: JsonObject,
    ): retrofit2.Response<GhReaction>

    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/issues/{target}/reactions")
    suspend fun getReactions(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("target", encoded = true) target: String,
        @Query("content") content: String,
        @Query("per_page") perPage: Int = 100,
    ): List<GhReaction>

    @DELETE("repos/{owner}/{repo}/issues/{target}/reactions/{reactionId}")
    suspend fun deleteReaction(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("target", encoded = true) target: String,
        @Path("reactionId") reactionId: Long,
    ): retrofit2.Response<Unit>

    // ----- Pull requests -----
    @POST("repos/{owner}/{repo}/pulls")
    suspend fun createPull(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): GhPull

    @PUT("repos/{owner}/{repo}/pulls/{number}/merge")
    suspend fun mergePull(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Body body: JsonObject,
    ): GhMergeResult

    @PUT("repos/{owner}/{repo}/pulls/{number}/update-branch")
    suspend fun updatePullBranch(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
    ): retrofit2.Response<Unit>

    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/pulls/{number}/reviews")
    suspend fun getReviews(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Query("per_page") perPage: Int = 100,
    ): List<GhReview>

    @POST("repos/{owner}/{repo}/pulls/{number}/reviews")
    suspend fun submitReview(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Body body: JsonObject,
    ): GhReview

    // ----- Actions -----
    @DELETE("repos/{owner}/{repo}/actions/runs/{run_id}")
    suspend fun deleteRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
    ): retrofit2.Response<Unit>

    /** Runs with one conclusion (failure, cancelled …), always revalidated: the list is about to be deleted. */
    @Headers("Cache-Control: no-cache")
    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun getRunsWithStatus(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("status") status: String,
        @Query("page") page: Int,
        @Query("per_page") perPage: Int = 100,
    ): GhRuns

    @POST("repos/{owner}/{repo}/actions/runs/{run_id}/rerun")
    suspend fun rerunRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
    ): retrofit2.Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{run_id}/rerun-failed-jobs")
    suspend fun rerunFailedJobs(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
    ): retrofit2.Response<Unit>

    @POST("repos/{owner}/{repo}/actions/runs/{run_id}/cancel")
    suspend fun cancelRun(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("run_id") runId: Long,
    ): retrofit2.Response<Unit>

    @GET("repos/{owner}/{repo}/actions/workflows")
    suspend fun getWorkflows(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
    ): GhWorkflows

    @POST("repos/{owner}/{repo}/actions/workflows/{workflow_id}/dispatches")
    suspend fun dispatchWorkflow(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("workflow_id") workflowId: Long,
        @Body body: JsonObject,
    ): retrofit2.Response<Unit>

    // ----- Releases -----
    @POST("repos/{owner}/{repo}/releases")
    suspend fun createRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: JsonObject,
    ): GhRelease

    @DELETE("repos/{owner}/{repo}/releases/{id}")
    suspend fun deleteRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("id") id: Long,
    ): retrofit2.Response<Unit>

    @GET("repos/{owner}/{repo}/releases/{id}/assets")
    suspend fun getReleaseAssets(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("id") releaseId: Long,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<com.gitplay.app.data.model.GhAsset>

    @DELETE("repos/{owner}/{repo}/releases/assets/{assetId}")
    suspend fun deleteReleaseAsset(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("assetId") assetId: Long,
    ): retrofit2.Response<Unit>

    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun getLatestRelease(@Path("owner") owner: String, @Path("repo") repo: String): GhRelease

    @retrofit2.http.PATCH("repos/{owner}/{repo}/releases/{id}")
    suspend fun updateRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("id") id: Long,
        @Body body: JsonObject,
    ): GhRelease

    @DELETE("repos/{owner}/{repo}/git/refs/tags/{tag}")
    suspend fun deleteTag(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("tag", encoded = true) tag: String,
    ): retrofit2.Response<Unit>

    // ----- Gists -----
    @GET("gists")
    suspend fun getGists(
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhGist>

    @Headers("Cache-Control: no-cache")
    @GET("gists/{id}")
    suspend fun getGist(@Path("id") id: String): GhGist

    @POST("gists")
    suspend fun createGist(@Body body: JsonObject): GhGist

    @PATCH("gists/{id}")
    suspend fun updateGist(@Path("id") id: String, @Body body: JsonObject): GhGist

    @DELETE("gists/{id}")
    suspend fun deleteGist(@Path("id") id: String): retrofit2.Response<Unit>

    // ----- GraphQL (Projects are only available here) -----
    @POST("graphql")
    suspend fun graphql(@Body body: JsonObject): JsonObject

    // ----- Search -----
    @GET("search/repositories")
    suspend fun searchRepos(
        @Query("q") query: String,
        @Query("sort") sort: String? = null,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): GhSearchResult

    @GET("search/users")
    suspend fun searchUsers(
        @Query("q") query: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): GhUserSearch

    @GET("search/issues")
    suspend fun searchIssues(
        @Query("q") query: String,
        @Query("sort") sort: String? = "updated",
        @Query("order") order: String = "desc",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): GhIssueSearch

    @Headers("Accept: application/vnd.github.text-match+json")
    @GET("search/code")
    suspend fun searchCode(
        @Query("q") query: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): GhCodeSearch
}

interface GitHubOAuthApi {
    @FormUrlEncoded
    @Headers("Accept: application/json")
    @POST("login/device/code")
    suspend fun requestDeviceCode(
        @Field("client_id") clientId: String,
        @Field("scope") scope: String? = null,
    ): DeviceCodeResponse

    @FormUrlEncoded
    @Headers("Accept: application/json")
    @POST("login/oauth/access_token")
    suspend fun pollToken(
        @Field("client_id") clientId: String,
        @Field("device_code") deviceCode: String,
        @Field("grant_type") grantType: String = "urn:ietf:params:oauth:grant-type:device_code",
    ): AccessTokenResponse
}

/**
 * GitHub tells clients a list is fresh for a while (max-age) and OkHttp may add its own guess from Last-Modified.
 * That made commits, releases and public repositories show old data. Every GET is stored as "revalidate first":
 * the ETag check answers 304 for free (it does not cost rate limit) and anything that changed arrives at once.
 */
class RevalidateInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (chain.request().method != "GET" || !response.isSuccessful) return response
        return response.newBuilder()
            .removeHeader("Expires")
            .removeHeader("Pragma")
            .header("Cache-Control", "private, no-cache")
            .build()
    }
}

class AuthInterceptor(private val tokenStore: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
        // The token is GitHub's: it is never sent to another site (README images, links), and another site's 401
        // can never sign the person out.
        val toGitHub = TrustedHosts.isGitHub(original.url.host)
        val token = if (toGitHub) tokenStore.get() else null
        if (token != null) builder.header("Authorization", "Bearer $token")
        if (original.header("Accept") == null) builder.header("Accept", "application/vnd.github+json")
        builder.header("X-GitHub-Api-Version", "2022-11-28")
        builder.header("User-Agent", "GitPlay/${com.gitplay.app.BuildConfig.VERSION_NAME}")
        val response = chain.proceed(builder.build())
        // An OAuth sign-in lists its permissions on every answer. Keep them, so missing ones can be spotted and approved.
        if (toGitHub && token != null) OAuthScopes.parse(response.header("X-OAuth-Scopes"))?.let { tokenStore.setScopes(token, it) }
        // Only drop the account whose token was actually refused: a slow answer arriving after the person switched
        // accounts or signed in again must not sign the new one out.
        if (response.code == 401 && token != null && tokenStore.get() == token) tokenStore.clear()
        return response
    }
}
