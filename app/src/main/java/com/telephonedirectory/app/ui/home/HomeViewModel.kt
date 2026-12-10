package com.telephonedirectory.app.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.domain.Section
import com.telephonedirectory.app.domain.buildSections
import com.telephonedirectory.app.domain.search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    val loaded: Boolean = false,
    val total: Int = 0,
    val sections: List<Section> = emptyList(),
)

class HomeViewModel(dao: ContactDao) : ViewModel() {
    /** Kept as Compose state so typing in the search box never lags behind the cursor. */
    var query by mutableStateOf("")
        private set

    fun onQueryChange(value: String) {
        query = value
    }

    val state: StateFlow<HomeState> =
        combine(dao.observeAll(), snapshotFlow { query }) { all, q ->
            HomeState(loaded = true, total = all.size, sections = buildSections(search(all, q)))
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}
