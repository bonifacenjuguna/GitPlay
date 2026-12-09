package com.gitplay.app.data

import com.gitplay.app.data.model.AccessTokenResponse
import com.gitplay.app.data.model.DeviceCodeResponse
import com.gitplay.app.data.model.GhBranch
import com.gitplay.app.data.model.GhCommit
import com.gitplay.app.data.model.GhComment
import com.gitplay.app.data.model.GhContent
import com.gitplay.app.data.model.GhIssue
import com.gitplay.app.data.model.GhPull
import com.gitplay.app.data.model.GhPullFile
import com.gitplay.app.data.model.GhSearchResult
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhUser
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApi {
    @GET("user")
    suspend fun getUser(): GhUser

    @GET("user/repos")
    suspend fun getRepos(
        @Query("per_page") perPage: Int,
        @Query("page") page: Int,
        @Query("sort") sort: String = "updated",
        @Query("affiliation") affiliation: String = "owner,collaborator,organization_member",
    ): List<GhRepo>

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

    @GET("repos/{owner}/{repo}/commits")
    suspend fun getCommits(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("sha") ref: String? = null,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhCommit>

    @GET("repos/{owner}/{repo}/languages")
    suspend fun getLanguages(@Path("owner") owner: String, @Path("repo") repo: String): Map<String, Long>

    @GET("repos/{owner}/{repo}/issues")
    suspend fun getIssues(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("state") state: String = "open",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhIssue>

    @GET("repos/{owner}/{repo}/issues/{number}")
    suspend fun getIssue(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
    ): GhIssue

    @GET("repos/{owner}/{repo}/issues/{number}/comments")
    suspend fun getIssueComments(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("number") number: Int,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): List<GhComment>

    @GET("repos/{owner}/{repo}/pulls")
    suspend fun getPulls(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("state") state: String = "open",
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
    ): List<GhPull>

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
    ): List<GhPullFile>

    @GET("search/repositories")
    suspend fun searchRepos(
        @Query("q") query: String,
        @Query("sort") sort: String? = null,
        @Query("per_page") perPage: Int = 30,
    ): GhSearchResult
}

/** Scopes requested at sign-in. Needed for OAuth Apps (no scope = public repos only); GitHub Apps ignore them. */
const val OAUTH_SCOPE = "repo read:user read:org"

interface GitHubOAuthApi {
    @FormUrlEncoded
    @Headers("Accept: application/json")
    @POST("login/device/code")
    suspend fun requestDeviceCode(
        @Field("client_id") clientId: String,
        @Field("scope") scope: String = OAUTH_SCOPE,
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

class AuthInterceptor(private val tokenStore: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val builder = original.newBuilder()
        val token = tokenStore.get()
        if (token != null) builder.header("Authorization", "Bearer $token")
        if (original.header("Accept") == null) builder.header("Accept", "application/vnd.github+json")
        builder.header("X-GitHub-Api-Version", "2022-11-28")
        builder.header("User-Agent", "GitPlay/0.0.0-beta")
        val response = chain.proceed(builder.build())
        if (response.code == 401 && token != null) tokenStore.clear()
        return response
    }
}
