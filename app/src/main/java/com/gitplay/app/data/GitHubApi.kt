package com.gitplay.app.data

import com.gitplay.app.data.model.AccessTokenResponse
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCodeSearch
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhCommitFull
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhContributor
import com.gitplay.app.data.model.GhFileChange
import com.gitplay.app.data.model.GhInstallations
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhIssueSearch
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhRateLimit
import com.gitplay.app.data.model.GhRelease
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRuns
import com.gitplay.app.data.model.GhSearchResult
import com.gitplay.app.data.model.GhTree
import com.gitplay.app.data.model.GhUser
import com.gitplay.app.data.model.GhUserSearch
import com.gitplay.app.data.model.IssueState
import com.gitplay.app.data.model.NewComment
import com.gitplay.app.data.model.NewIssue
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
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

    @GET("user/repos")
    suspend fun getRepos(
        @Query("per_page") perPage: Int,
        @Query("page") page: Int,
        @Query("sort") sort: String = "updated",
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member",
    ): List<GhRepo>

    /** Where the GitHub App is installed for this user. GitHub App tokens only see repositories in these. */
    @GET("user/installations")
    suspend fun getInstallations(@Query("per_page") perPage: Int = 100): GhInstallations

    @GET("user/orgs")
    suspend fun getOrgs(@Query("per_page") perPage: Int = 100): List<GhUser>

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
        @Query("sort") sort: String = "updated",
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

    @GET("user/following/{login}")
    suspend fun isFollowing(@Path("login") login: String): retrofit2.Response<Unit>

    @PUT("user/following/{login}")
    suspend fun follow(@Path("login") login: String): retrofit2.Response<Unit>

    @DELETE("user/following/{login}")
    suspend fun unfollow(@Path("login") login: String): retrofit2.Response<Unit>

    // ----- Repository -----
    @GET("repos/{owner}/{repo}")
    suspend fun getRepo(@Path("owner") owner: String, @Path("repo") repo: String): GhRepo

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

    @Headers("Accept: application/vnd.github.raw+json")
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
        @Query("per_page") perPage: Int = 12,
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
    suspend fun requestDeviceCode(@Field("client_id") clientId: String): DeviceCodeResponse

    @FormUrlEncoded
    @Headers("Accept: application/json")
    @POST("login/oauth/access_token")
    suspend fun pollToken(
        @Field("client_id") clientId: String,
        @Field("device_code") deviceCode: String,
        @Field("grant_type") grantType: String = "urn:ietf:params:oauth:grant-type:device_code",
    ): AccessTokenResponse
}

class AuthInterceptor(private val tokenStore: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
        val token = tokenStore.get()
        if (token != null) builder.header("Authorization", "Bearer $token")
        if (original.header("Accept") == null) builder.header("Accept", "application/vnd.github+json")
        builder.header("X-GitHub-Api-Version", "2022-11-28")
        builder.header("User-Agent", "GitPlay/1.0.0")
        val response = chain.proceed(builder.build())
        if (response.code == 401 && token != null) tokenStore.clear()
        return response
    }
}
