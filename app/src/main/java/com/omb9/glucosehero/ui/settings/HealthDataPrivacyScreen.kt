package com.omb9.glucosehero.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.omb9.glucosehero.ui.components.GlucoseHeroCard
import com.omb9.glucosehero.ui.theme.Spacing

/**
 * Health Connect permissions rationale. Opened from Settings, and directly by
 * Health Connect when the user taps the privacy policy link on its
 * permissions screen (see LaunchIntentRoutes and MainActivity).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthDataPrivacyScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(HealthDataPrivacyCopy.TITLE, maxLines = 2) },
                expandedHeight = settingsTopBarExpandedHeight(),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(top = Spacing.sm, bottom = Spacing.xl),
        ) {
            Text(
                HealthDataPrivacyCopy.INTRO,
                style = MaterialTheme.typography.bodyLarge,
            )

            PermissionGroup(
                title = HealthDataPrivacyCopy.READS_TITLE,
                uses = HealthDataPrivacyCopy.reads,
            )
            PermissionGroup(
                title = HealthDataPrivacyCopy.WRITES_TITLE,
                uses = HealthDataPrivacyCopy.writes,
                footer = HealthDataPrivacyCopy.WRITES_FOOTER,
            )
            PermissionGroup(
                title = HealthDataPrivacyCopy.SCOPE_TITLE,
                uses = HealthDataPrivacyCopy.scope,
            )

            SectionHeader(HealthDataPrivacyCopy.STORAGE_TITLE)
            BodyCard(HealthDataPrivacyCopy.STORAGE_BODY)

            SectionHeader(HealthDataPrivacyCopy.SHARING_TITLE)
            GlucoseHeroCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(Spacing.lg),
            ) {
                Column {
                    HealthDataPrivacyCopy.sharing.forEachIndexed { index, item ->
                        if (index > 0) Spacer(Modifier.height(Spacing.md))
                        Text(
                            item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionHeader(HealthDataPrivacyCopy.REVOKE_TITLE)
            BodyCard(HealthDataPrivacyCopy.REVOKE_BODY)
            Spacer(Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = { openHealthConnectPermissions(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(HealthDataPrivacyCopy.MANAGE_BUTTON)
            }

            SectionHeader(HealthDataPrivacyCopy.POLICY_TITLE)
            BodyCard(HealthDataPrivacyCopy.POLICY_BODY)
            Spacer(Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = { openPrivacyPolicy(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(HealthDataPrivacyCopy.POLICY_BUTTON)
            }
        }
    }
}

@Composable
private fun PermissionGroup(
    title: String,
    uses: List<HealthPermissionUse>,
    footer: String? = null,
) {
    SectionHeader(title)
    GlucoseHeroCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.lg),
    ) {
        Column {
            uses.forEachIndexed { index, use ->
                if (index > 0) Spacer(Modifier.height(Spacing.md))
                Text(use.title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    use.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (footer != null) {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    footer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BodyCard(text: String) {
    GlucoseHeroCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.lg),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
