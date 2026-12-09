package com.gitplay.app

import android.app.Application
import android.content.Context
import com.gitplay.app.data.AuthInterceptor
import com.gitplay.app.data.AuthRepository
import com.gitplay.app.data.GitHubApi
import com.gitplay.app.data.GitHubOAuthApi
import com.gitplay.app.data.GitHubRepository
import com.gitplay.app.data.RepoRef
import com.gitplay.app.data.UserPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import com.gitplay.app.data.TokenStore
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class GitPlayApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val tokenStore = TokenStore(context)
    val prefs = UserPrefs(context)

    /** Set when a github.com repository link is opened with GitPlay; consumed by the navigation host. */
    val pendingRepo = MutableStateFlow<RepoRef?>(null)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val converter = json.asConverterFactory("application/json".toMediaType())

    private val apiClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor(tokenStore))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val plainClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(apiClient)
        .addConverterFactory(converter)
        .build()
        .create(GitHubApi::class.java)

    private val oauthApi: GitHubOAuthApi = Retrofit.Builder()
        .baseUrl("https://github.com/")
        .client(plainClient)
        .addConverterFactory(converter)
        .build()
        .create(GitHubOAuthApi::class.java)

    val gitHub = GitHubRepository(api)
    val auth = AuthRepository(oauthApi, tokenStore, context)
}
