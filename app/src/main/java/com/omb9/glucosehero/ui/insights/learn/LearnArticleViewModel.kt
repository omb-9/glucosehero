package com.omb9.glucosehero.ui.insights.learn

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omb9.glucosehero.data.learn.LearnArticle
import com.omb9.glucosehero.data.learn.LearnRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
sealed interface LearnArticleUiState {
    data object Loading : LearnArticleUiState

    data object NotFound : LearnArticleUiState

    data class Loaded(
        val article: LearnArticle,
        /** Null when the Markdown file listed in the index could not be read. */
        val body: String?,
    ) : LearnArticleUiState
}

@HiltViewModel
class LearnArticleViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LearnRepository,
) : ViewModel() {

    private val articleId: String = checkNotNull(savedStateHandle[ARTICLE_ID_ARG])

    private val _uiState = MutableStateFlow<LearnArticleUiState>(LearnArticleUiState.Loading)
    val uiState: StateFlow<LearnArticleUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val article = repository.index().article(articleId)
            _uiState.value = if (article == null) {
                LearnArticleUiState.NotFound
            } else {
                LearnArticleUiState.Loaded(article = article, body = repository.articleText(article))
            }
        }
    }

    companion object {
        /** Navigation argument name; must match the placeholder in the reader route. */
        const val ARTICLE_ID_ARG = "articleId"
    }
}
