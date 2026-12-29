package com.imran.codebook.data

import android.content.Context
import com.imran.codebook.model.ProgressState

class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("codevisual_book_progress", Context.MODE_PRIVATE)

    fun load(): ProgressState = ProgressState(
        readPageIds = prefs.getStringSet(KEY_READ, emptySet())?.toSet().orEmpty(),
        bookmarkedIds = prefs.getStringSet(KEY_BOOKMARKS, emptySet())?.toSet().orEmpty(),
        experimentsRun = prefs.getInt(KEY_EXPERIMENTS, 0),
        errorsDiscovered = prefs.getInt(KEY_ERRORS, 0),
        successDiscovered = prefs.getInt(KEY_SUCCESS, 0),
        uniqueCombos = prefs.getStringSet(KEY_COMBOS, emptySet())?.toSet().orEmpty()
    )

    fun save(state: ProgressState) {
        prefs.edit()
            .putStringSet(KEY_READ, state.readPageIds)
            .putStringSet(KEY_BOOKMARKS, state.bookmarkedIds)
            .putInt(KEY_EXPERIMENTS, state.experimentsRun)
            .putInt(KEY_ERRORS, state.errorsDiscovered)
            .putInt(KEY_SUCCESS, state.successDiscovered)
            .putStringSet(KEY_COMBOS, state.uniqueCombos)
            .apply()
    }

    companion object {
        private const val KEY_READ = "read_pages"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_EXPERIMENTS = "experiments_run"
        private const val KEY_ERRORS = "errors_discovered"
        private const val KEY_SUCCESS = "success_discovered"
        private const val KEY_COMBOS = "unique_combos"
    }
}
