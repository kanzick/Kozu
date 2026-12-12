package vn.kozu.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.kozu.R
import vn.kozu.domain.model.AppLanguage
import vn.kozu.util.AppLocaleManager

@Composable
fun LanguagePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val languageOptions = remember { AppLanguage.entries.toList() }
    val revision by AppLocaleManager.revision.collectAsStateWithLifecycle()
    val selectedTag =
        remember(revision) { AppLanguage.normalize(AppLocaleManager.currentLanguageTag(context)) }

    SettingsPageScaffold(
        title = stringResource(R.string.settings_language_title),
        onBack = onBack,
    ) {
        SettingsSection(title = null) {
            languageOptions.forEach { language ->
                custom {
                    val selected = selectedTag == language.tag
                    PrefItem(
                        title = stringResource(language.labelRes),
                        icon =
                            if (language == AppLanguage.SYSTEM) Icons.Rounded.Language
                            else Icons.Rounded.Translate,
                        selected = selected,
                        onClick = {
                            if (!selected) AppLocaleManager.applyLanguage(context, language.tag)
                        },
                        trailing = { RadioButton(selected = selected, onClick = null) },
                    )
                }
            }
        }
    }
}
