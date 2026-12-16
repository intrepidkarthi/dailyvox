package com.dailyvox.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyvox.app.R
import com.dailyvox.app.audio.SpeechCapture
import com.dailyvox.app.audio.pickRecognizerLanguage
import com.dailyvox.app.system.PrivacyCheck
import com.dailyvox.app.ui.components.backGlyph
import com.dailyvox.app.ui.components.forwardGlyph

/**
 * Settings › Privacy check (1.5). A plain page of live facts, each with one
 * line saying what it means. Facts, not adjectives: every value is read from
 * the phone when the page opens ([PrivacyCheck]), so the list is the proof.
 *
 * The "0 calls" on Speak is a fixed line, not a counter, so this page does not
 * invent one: it shows that the app holds no internet permission, and the
 * permission list above it is the evidence.
 */
@Composable
fun PrivacyCheckScreen(
    entryCount: Int,
    onExport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val positive = scheme.tertiary
    val perms = remember { PrivacyCheck.permissions(context) }
    val internet = PrivacyCheck.holdsInternet(perms)
    val backup = remember { PrivacyCheck.allowsBackup(context) }
    val onDevice = remember {
        android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
    val locale = LocalConfiguration.current.locales[0]
    val want = SpeechCapture.wanted(context)
    val languageName = want.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }

    // The pack, asked of the recogniser now (the same probe Settings' language
    // picker runs). Null while it answers.
    var pack by remember { mutableStateOf<Boolean?>(null) }
    var packReported by remember { mutableStateOf(true) }
    val capture = remember { SpeechCapture(context) }
    DisposableEffect(Unit) { onDispose { capture.release() } }
    LaunchedEffect(onDevice) {
        if (!onDevice) { pack = false; return@LaunchedEffect }
        capture.refreshLanguages { installed, supported ->
            packReported = installed.isNotEmpty() || supported.isNotEmpty()
            pack = pickRecognizerLanguage(installed, want) != null
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backDescription = stringResource(R.string.year_back_description)
            Text(backGlyph(), fontSize = 30.sp,
                 style = LocalTextStyle.current.merge(com.dailyvox.app.ui.components.Directional.GlyphStyle),
                 color = scheme.onBackground,
                 modifier = Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onBack)
                     .semantics { contentDescription = backDescription; role = Role.Button }
                     .defaultMinSize(48.dp, 48.dp).wrapContentSize())
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.privacy_check_title), fontFamily = com.dailyvox.app.ui.theme.FunnelDisplay,
                 fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onBackground,
                 modifier = Modifier.semantics { heading() })
            com.dailyvox.app.ui.components.GrilleTitleMark()
        }
        com.dailyvox.app.ui.components.GrilleHeaderRule(Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        Text(
            stringResource(R.string.privacy_check_intro),
            fontSize = 13.sp, lineHeight = 19.sp, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
        )

        // ── Permissions ─────────────────────────────────────────────────────
        Card {
            Label(stringResource(R.string.privacy_permissions_label))
            perms.forEach { p ->
                val label = PrivacyCheck.label(p.name, context.packageName)
                Fact(
                    title = label?.let { stringResource(it) } ?: p.name.substringAfterLast('.'),
                    value = stringResource(if (p.granted) R.string.privacy_perm_allowed else R.string.privacy_perm_not_allowed),
                    valueColor = if (p.granted) scheme.onSurface else scheme.onSurfaceVariant,
                    raw = p.name,
                )
            }
            Note(stringResource(R.string.privacy_permissions_note))
        }

        // ── Network ─────────────────────────────────────────────────────────
        Card {
            Label(stringResource(R.string.privacy_network_label))
            Fact(
                title = stringResource(if (internet) R.string.privacy_network_present else R.string.privacy_network_none),
                value = null, valueColor = positive,
            )
            Note(stringResource(if (internet) R.string.privacy_network_present_body else R.string.privacy_network_none_body))
        }

        // ── Android cloud backup ────────────────────────────────────────────
        Card {
            Label(stringResource(R.string.privacy_backup_label))
            Fact(
                title = stringResource(R.string.privacy_backup_row),
                value = stringResource(if (backup) R.string.privacy_backup_on else R.string.privacy_backup_off),
                valueColor = if (backup) scheme.onSurface else positive,
            )
            Note(stringResource(if (backup) R.string.privacy_backup_on_body else R.string.privacy_backup_off_body))
        }

        // ── Speech recognition ──────────────────────────────────────────────
        Card {
            Label(stringResource(R.string.privacy_speech_label))
            Fact(
                title = stringResource(R.string.privacy_speech_row),
                value = stringResource(if (onDevice) R.string.privacy_speech_on_device else R.string.privacy_speech_unavailable),
                valueColor = if (onDevice) positive else scheme.onSurfaceVariant,
            )
            Fact(
                title = stringResource(R.string.privacy_pack_row, languageName),
                value = stringResource(
                    when {
                        pack == null -> R.string.privacy_pack_checking
                        pack == true -> R.string.privacy_pack_installed
                        !packReported && onDevice -> R.string.privacy_pack_not_reported
                        else -> R.string.privacy_pack_missing
                    }
                ),
                valueColor = if (pack == true) positive else scheme.onSurfaceVariant,
            )
            Note(stringResource(R.string.privacy_speech_body))
        }

        // ── Your entries ────────────────────────────────────────────────────
        Card {
            Label(stringResource(R.string.privacy_storage_label))
            Fact(
                title = pluralStringResource(R.plurals.privacy_storage_count, entryCount, entryCount),
                value = null, valueColor = scheme.onSurface,
            )
            Note(stringResource(R.string.privacy_storage_body))
            Spacer(Modifier.height(6.dp))
            Link(stringResource(R.string.privacy_export), stringResource(R.string.privacy_export_hint), onExport)
            Link(stringResource(R.string.privacy_delete), stringResource(R.string.privacy_delete_hint)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null),
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            Note(stringResource(R.string.privacy_delete_body))
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(10.dp))
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        content = content,
    )
}

@Composable
private fun Label(text: String) {
    Text(text, fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 10.5.sp, letterSpacing = 1.2.sp,
         fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
         modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })
}

@Composable
private fun Fact(title: String, value: String?, valueColor: Color, raw: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 5.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            raw?.let {
                Text(it, fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 10.5.sp, lineHeight = 14.sp,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        value?.let {
            Text(it, fontFamily = com.dailyvox.app.ui.theme.RedditMono, fontSize = 12.sp, letterSpacing = 0.5.sp,
                 fontWeight = FontWeight.SemiBold, color = valueColor)
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
         modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Link(label: String, hint: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            Text(hint, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(forwardGlyph(), fontSize = 16.sp,
             style = LocalTextStyle.current.merge(com.dailyvox.app.ui.components.Directional.GlyphStyle),
             color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
