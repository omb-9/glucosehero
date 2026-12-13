package com.omb9.glucosehero.ui.insights.learn

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omb9.glucosehero.data.learn.LearnArticle
import com.omb9.glucosehero.data.learn.LearnCategory
import com.omb9.glucosehero.data.learn.LearnFilter
import com.omb9.glucosehero.data.learn.LearnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class LearnLibraryUiState(
    val isLoading: Boolean = true,
    val totalCount: Int = 0,
    val articles: List<LearnArticle> = emptyList(),
    val selectedCategory: LearnCategory? = null,
)

@HiltViewModel
class LearnLibraryViewModel @Inject constructor(
    private val repository: LearnRepository,
) : ViewModel() {

    private val allArticles = MutableStateFlow<List<LearnArticle>?>(null)
    private val selectedCategory = MutableStateFlow<LearnCategory?>(null)
    // Kept outside uiState so the text field reads it directly and typing never lags a recomposition.
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val uiState: StateFlow<LearnLibraryUiState> =
        combine(allArticles, selectedCategory, _query) { all, category, query ->
            LearnLibraryUiState(
                isLoading = all == null,
                totalCount = all?.size ?: 0,
                articles = LearnFilter.filter(all.orEmpty(), category, query),
                selectedCategory = category,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearnLibraryUiState())

    init {
        viewModelScope.launch {
            allArticles.value = repository.index().articles
        }
    }

    /** Selecting the active category again clears the filter. */
    fun onCategorySelected(category: LearnCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }
}
