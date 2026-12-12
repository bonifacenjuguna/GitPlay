package com.gitplay.app.ui.feedback

import android.content.ContentResolver
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitplay.app.AppContainer
import com.gitplay.app.data.DeviceInfo
import com.gitplay.app.data.FeedbackCategory
import com.gitplay.app.data.FeedbackDraft
import com.gitplay.app.data.FeedbackImpact
import com.gitplay.app.data.FeedbackResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedbackUi(
    val sending: Boolean = false,
    val error: String? = null,
    /** Show "Email the developer instead" next to the error. */
    val offerEmail: Boolean = false,
    val posted: Boolean = false,
    val postedId: String? = null,
    val pending: Boolean = false,
)

class FeedbackViewModel(private val container: AppContainer) : ViewModel() {
    private val _draft = MutableStateFlow(FeedbackDraft())
    val draft: StateFlow<FeedbackDraft> = _draft.asStateFlow()

    private val _ui = MutableStateFlow(FeedbackUi())
    val ui: StateFlow<FeedbackUi> = _ui.asStateFlow()

    private val _shots = MutableStateFlow<List<ByteArray>>(emptyList())
    val shots: StateFlow<List<ByteArray>> = _shots.asStateFlow()

    fun addShot(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { shrinkScreenshot(resolver, uri) }
            val max = _draft.value.category?.maxShots ?: 0
            if (bytes == null) _ui.update { it.copy(error = "That picture couldn’t be added. Try another one.") }
            else _shots.update { (it + bytes).take(max) }
        }
    }
    fun removeShot(index: Int) = _shots.update { list -> list.filterIndexed { i, _ -> i != index } }

    /** The signed-in GitHub login, used only when the person doesn't choose anonymous. */
    val login: String? get() = container.tokenStore.activeLogin.value

    val device = DeviceInfo(
        android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        model = listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrBlank() }.joinToString(" "),
    )

    val boardUrl: (String?) -> String = { id -> container.feedback.boardUrl(id) }

    private fun edit(change: (FeedbackDraft) -> FeedbackDraft) {
        _draft.update(change)
        // Fixing the form clears a stale error.
        if (_ui.value.error != null) _ui.update { it.copy(error = null, offerEmail = false) }
    }

    fun setCategory(c: FeedbackCategory) = edit {
        _shots.update { list -> list.take(c.maxShots) }
        // Switching to a category without these fields drops what only technical reports carry.
        if (c.technical) it.copy(category = c) else it.copy(category = c, steps = "", impact = null)
    }
    fun setTitle(v: String) = edit { it.copy(title = v.replace("\n", " ")) }
    fun setBody(v: String) = edit { it.copy(body = v) }
    fun setSteps(v: String) = edit { it.copy(steps = v) }
    fun setArea(v: String?) = edit { it.copy(area = v) }
    fun setImpact(v: FeedbackImpact?) = edit { it.copy(impact = v) }
    fun setAnonymous(v: Boolean) = edit { it.copy(anonymous = v) }
    fun setAttachDevice(v: Boolean) = edit { it.copy(attachDevice = v) }

    fun submit() {
        val current = _draft.value
        if (_ui.value.sending || !current.isReady) return
        _ui.value = FeedbackUi(sending = true)
        viewModelScope.launch {
            when (val result = container.feedback.submit(current, login, device, _shots.value.map { Base64.encodeToString(it, Base64.NO_WRAP) })) {
                is FeedbackResult.Posted -> {
                    _draft.value = FeedbackDraft(anonymous = current.anonymous, attachDevice = current.attachDevice)
                    _shots.value = emptyList()
                    _ui.value = FeedbackUi(posted = true, postedId = result.id, pending = result.pending)
                }
                is FeedbackResult.Rejected -> _ui.value = FeedbackUi(error = result.message)
                is FeedbackResult.Failed -> _ui.value = FeedbackUi(error = result.message, offerEmail = result.offerEmail)
            }
        }
    }

    /** From the thank-you screen: a fresh form that remembers the privacy choices. */
    fun startOver() {
        _ui.value = FeedbackUi()
    }
}
