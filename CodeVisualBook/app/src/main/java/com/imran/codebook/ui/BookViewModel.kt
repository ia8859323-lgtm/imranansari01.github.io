package com.imran.codebook.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.imran.codebook.data.BookRepository
import com.imran.codebook.data.ProgressStore
import com.imran.codebook.model.ChapterPage
import com.imran.codebook.model.LangId
import com.imran.codebook.model.MixResult
import com.imran.codebook.model.MixVerdict
import com.imran.codebook.model.ProgressState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BookTab { LIBRARY, SANDBOX, PROGRESS }

data class BookUiState(
    val activeTab: BookTab = BookTab.LIBRARY,
    val selectedLang: LangId? = null,
    val activePage: ChapterPage? = null,
    val sandboxLang: LangId = LangId.PYTHON,
    val searchQuery: String = "",
    val progress: ProgressState = ProgressState(),
    val toastMsg: String? = null
)

class BookViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ProgressStore(application)
    private val _state = MutableStateFlow(BookUiState(progress = store.load()))
    val state: StateFlow<BookUiState> = _state.asStateFlow()

    fun selectTab(tab: BookTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun updateSearch(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun openLanguage(lang: LangId) {
        _state.update { it.copy(activeTab = BookTab.LIBRARY, selectedLang = lang, activePage = null) }
    }

    fun openPage(page: ChapterPage) {
        _state.update { it.copy(activeTab = BookTab.LIBRARY, selectedLang = page.lang, activePage = page) }
    }

    fun navigateBack(): Boolean {
        val curr = _state.value
        return when {
            curr.activePage != null -> {
                _state.update { it.copy(activePage = null) }
                true
            }
            curr.selectedLang != null -> {
                _state.update { it.copy(selectedLang = null) }
                true
            }
            else -> false
        }
    }

    fun moveRelativePage(delta: Int) {
        val curr = _state.value.activePage ?: return
        val pages = BookRepository.pagesFor(curr.lang)
        val idx = pages.indexOfFirst { it.id == curr.id }
        val next = pages.getOrNull(idx + delta) ?: return
        openPage(next)
    }

    fun toggleRead(pageId: String) {
        _state.update { st ->
            val updated = st.progress.readPageIds.toMutableSet()
            val added = if (pageId in updated) {
                updated.remove(pageId); false
            } else {
                updated.add(pageId); true
            }
            val nextProg = st.progress.copy(readPageIds = updated)
            store.save(nextProg)
            st.copy(
                progress = nextProg,
                toastMsg = if (added) "✓ चैप्टर पूरा हुआ (+25 XP)!" else "रीड स्टेटस हटाया गया।"
            )
        }
    }

    fun toggleBookmark(pageId: String) {
        _state.update { st ->
            val updated = st.progress.bookmarkedIds.toMutableSet()
            val added = if (pageId in updated) {
                updated.remove(pageId); false
            } else {
                updated.add(pageId); true
            }
            val nextProg = st.progress.copy(bookmarkedIds = updated)
            store.save(nextProg)
            st.copy(
                progress = nextProg,
                toastMsg = if (added) "★ बुकमार्क सेव हो गया!" else "बुकमार्क हटाया गया।"
            )
        }
    }

    fun setSandboxLang(lang: LangId) {
        _state.update { it.copy(sandboxLang = lang) }
    }

    fun recordExperiment(result: MixResult, comboKey: String) {
        _state.update { st ->
            val p = st.progress
            val nextProg = p.copy(
                experimentsRun = p.experimentsRun + 1,
                errorsDiscovered = p.errorsDiscovered + if (result.verdict == MixVerdict.ERROR) 1 else 0,
                successDiscovered = p.successDiscovered + if (result.verdict == MixVerdict.SUCCESS) 1 else 0,
                uniqueCombos = p.uniqueCombos + comboKey
            )
            store.save(nextProg)
            st.copy(progress = nextProg)
        }
    }

    fun clearToast() {
        _state.update { it.copy(toastMsg = null) }
    }

    fun showToast(msg: String) {
        _state.update { it.copy(toastMsg = msg) }
    }
}
