package com.voiceconnect.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.DiscoveryQuery
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.data.SafetyRepository
import com.voiceconnect.app.ui.cursorPager
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.safety.ReportReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class HomeViewModel(
    private val discovery: DiscoveryRepository,
    private val safety: SafetyRepository,
) : ViewModel() {
    private val _query = MutableStateFlow(DiscoveryQuery())
    val query: StateFlow<DiscoveryQuery> = _query

    /** Bumped to force a reload after favourite, block or report changes. */
    private val reload = MutableStateFlow(0)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    val profiles: Flow<PagingData<Profile>> = combine(_query.debounce(300).distinctUntilChanged(), reload) { q, _ -> q }
        .flatMapLatest { q -> cursorPager { key, size -> discovery.page(q, key, size) } }
        .cachedIn(viewModelScope)

    fun setSearch(text: String) = _query.update { it.copy(search = text.take(50)) }
    fun setLanguage(code: String?) = _query.update { it.copy(language = code) }
    fun setFavouritesOnly(v: Boolean) = _query.update { it.copy(favouritesOnly = v) }
    /** Home filter tabs: null = All, "Star" = featured, otherwise a category. */
    fun setFilter(tab: String?) = _query.update {
        it.copy(starOnly = tab == STAR_TAB, category = tab?.takeIf { t -> t != STAR_TAB })
    }

    companion object { const val STAR_TAB = "Star" }
    fun messageShown() { _message.value = null }

    fun toggleFavourite(p: Profile) = viewModelScope.launch {
        try {
            discovery.setFavourite(p.id, !p.isFavorite)
            reload.update { it + 1 }
        } catch (e: AppException) {
            _message.value = e.userMessage
        }
    }

    fun block(p: Profile) = viewModelScope.launch {
        try {
            safety.block(p.id)
            _message.value = "${p.displayName} is blocked. They can't see or call you."
            reload.update { it + 1 }
        } catch (e: AppException) {
            _message.value = e.userMessage
        }
    }

    fun report(p: Profile, reason: ReportReason, note: String, alsoBlock: Boolean) = viewModelScope.launch {
        try {
            safety.report(p.id, reason, note, null, alsoBlock)
            _message.value = "Thanks. Our team will review this report."
            if (alsoBlock) reload.update { it + 1 }
        } catch (e: AppException) {
            _message.value = e.userMessage
        }
    }
}
