package com.omb9.glucosehero.ui.insights.learn

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omb9.glucosehero.data.learn.LearnArticle
import com.omb9.glucosehero.data.learn.LearnSource
import com.omb9.glucosehero.ui.chat.components.ChatMarkdown
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnArticleScreen(
    onBack: () -> Unit,
    viewModel: LearnArticleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val title = (state as? LearnArticleUiState.Loaded)?.article?.title ?: "Learn"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val current = state) {
                LearnArticleUiState.Loading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                )

                LearnArticleUiState.NotFound -> Text(
                    text = "This article is not available.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                )

                is LearnArticleUiState.Loaded -> LearnArticleContent(
                    article = current.article,
                    body = current.body,
                )
            }
        }
    }
}

@Composable
private fun LearnArticleContent(
    article: LearnArticle,
    body: String?,
) {
    val context = LocalContext.current
    // Links inside the Markdown go through the same browser-only opener as the
    // sources list, so a non-web link or a missing browser never crashes.
    val uriHandler = remember(context) {
        object : UriHandler {
            override fun openUri(uri: String) {
                openInBrowser(context, uri)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    ) {
        Text(
            text = article.category.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = reviewedLabel(article),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        if (body != null) {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                ChatMarkdown(content = body)
            }
        } else {
            Text(
                text = "This article could not be loaded.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        LearnSourcesSection(
            sources = article.sources,
            onOpen = { openInBrowser(context, it.url) },
        )
    }
}

@Composable
private fun LearnSourcesSection(
    sources: List<LearnSource>,
    onOpen: (LearnSource) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Sources",
            style = MaterialTheme.typography.titleMedium,
        )
        if (sources.isEmpty()) {
            Text(
                text = "No sources listed yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            sources.forEach { source ->
                TextButton(
                    onClick = { onOpen(source) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = source.title,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Opens in browser",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private val reviewedFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** "Reviewed on <date>" or "Not yet reviewed", shared by the list and the reader. */
internal fun reviewedLabel(article: LearnArticle): String =
    article.reviewedOn?.let { "Reviewed on ${it.format(reviewedFormatter)}" } ?: "Not yet reviewed"

/** Opens https links only, in whatever browser the device has. */
private fun openInBrowser(context: Context, url: String) {
    val uri = Uri.parse(url.trim())
    if (!uri.scheme.equals("https", ignoreCase = true)) return
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        // No browser installed; nothing to open.
    }
}
