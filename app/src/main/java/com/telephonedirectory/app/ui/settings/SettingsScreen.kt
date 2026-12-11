package com.telephonedirectory.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telephonedirectory.app.data.Release
import com.telephonedirectory.app.ui.components.IconBadge
import com.telephonedirectory.app.ui.components.LinedEntry
import com.telephonedirectory.app.ui.components.PageTitle
import com.telephonedirectory.app.ui.components.PaperPage
import com.telephonedirectory.app.ui.components.RoundIconButton
import com.telephonedirectory.app.ui.components.Rule
import com.telephonedirectory.app.ui.components.Sheet
import com.telephonedirectory.app.ui.theme.Paper
import com.telephonedirectory.app.ui.theme.Tint
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsContent(
    app: AppInfo,
    total: Int?,
    exporting: ExportFormat?,
    result: ExportResult?,
    onImport: () -> Unit,
    onExport: (ExportFormat) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null leaves the App updates section out. */
    update: UpdateState? = null,
    onUpdate: () -> Unit = {},
) {
    PaperPage(modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(Modifier.padding(start = 14.dp, top = 10.dp)) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
            PageTitle(
                title = "Settings",
                subtitle = "Telephone & Address Directory",
                modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 14.dp),
            )

            Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp)) {
                SectionLabel("Contacts")
                val nothing = total == 0
                ActionRow(
                    Icons.Rounded.Download, Tint.Blue,
                    title = "Import contacts",
                    detail = "From a .vcf contacts file or a CSV spreadsheet.",
                    onClick = onImport,
                    enabled = exporting == null,
                )
                Rule(Modifier.padding(start = 72.dp, end = 18.dp))
                ActionRow(
                    Icons.Rounded.Upload, Tint.Pink,
                    title = "Export contacts file",
                    detail = if (nothing) "Nothing to export yet." else
                        "A .vcf with photos, for another phone or a backup. Import reads it back.",
                    onClick = { onExport(ExportFormat.VCARD) },
                    enabled = !nothing && exporting == null,
                    busy = exporting == ExportFormat.VCARD,
                )
                Rule(Modifier.padding(start = 72.dp, end = 18.dp))
                ActionRow(
                    Icons.Rounded.TableChart, Tint.Yellow,
                    title = "Export spreadsheet",
                    detail = if (nothing) "Nothing to export yet." else
                        "A .csv for Excel or Google Sheets. Photos are left out.",
                    onClick = { onExport(ExportFormat.CSV) },
                    enabled = !nothing && exporting == null,
                    busy = exporting == ExportFormat.CSV,
                )
                if (result != null) {
                    Text(
                        result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (result.failed) Paper.Error else Paper.Title,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            if (update != null) {
                Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp)) {
                    SectionLabel("App updates")
                    UpdateRow(update, current = app.versionName, onClick = onUpdate)
                    Spacer(Modifier.height(10.dp))
                }
            }

            Sheet(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 20.dp)) {
                SectionLabel("About")
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
                    InfoRow(Icons.Rounded.Info, Tint.Pink, "Version", "${app.versionName} (build ${app.versionCode})")
                    val fresh = app.updated - app.installed < 60_000
                    InfoRow(
                        Icons.Rounded.Update, Tint.Yellow,
                        label = if (fresh) "Installed" else "Updated",
                        value = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(app.updated)),
                    )
                    InfoRow(
                        Icons.Rounded.Contacts, Tint.Blue,
                        label = "Contacts",
                        value = when (total) {
                            null -> "…"
                            1 -> "1 saved on this phone"
                            else -> "$total saved on this phone"
                        },
                    )
                    InfoRow(
                        Icons.Rounded.Lock, Tint.Pink,
                        label = "Privacy",
                        value = "Your contacts stay on this phone and are never sent anywhere. " +
                            "The app goes online only to look for a new version of itself on GitHub.",
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** A tappable line: badge, what it does, and a chevron (or a spinner while it runs). */
@Composable
private fun ActionRow(
    icon: ImageVector,
    tint: Tint,
    title: String,
    detail: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
    detailColor: Color = Color.Unspecified,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = title, onClick = onClick)
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
            .alpha(if (enabled || busy) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = detailColor)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Paper.Title, strokeWidth = 3.dp)
            } else {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Paper.Hint)
            }
        }
    }
}

/** Looking for a new version, and fetching it: the row reads as the next thing a tap will do. */
@Composable
private fun UpdateRow(state: UpdateState, current: String, onClick: () -> Unit) {
    val (title, detail) = when (state) {
        UpdateState.Checking -> "Checking for updates" to "Looking on GitHub for a newer version…"
        UpdateState.UpToDate -> "Check for updates" to "You have the latest version, $current."
        is UpdateState.Available -> {
            val size = megabytes(state.release)?.let { " ($it)" }.orEmpty()
            "Update now" to "Version ${state.release.version} is ready$size. You have $current. Your contacts stay as they are."
        }
        is UpdateState.Downloading -> {
            val done = state.progress?.let { "${(it * 100).roundToInt()}%" } ?: "Starting"
            "Downloading ${state.release.version}" to done + megabytes(state.release)?.let { " of $it" }.orEmpty()
        }
        is UpdateState.Downloaded ->
            "Install ${state.release.version}" to "Tap Update on the screen Android shows. If it closed, tap here."
        is UpdateState.Failed -> (if (state.release != null) "Update now" else "Check for updates") to state.message
    }
    val working = state is UpdateState.Checking || state is UpdateState.Downloading
    ActionRow(
        Icons.Rounded.SystemUpdate, Tint.Yellow,
        title = title,
        detail = detail,
        onClick = onClick,
        enabled = !working,
        busy = working,
        detailColor = if (state is UpdateState.Failed) Paper.Error else Color.Unspecified,
    )
    if (state is UpdateState.Available && state.release.notes.isNotBlank()) {
        Column(Modifier.padding(start = 72.dp, end = 18.dp, bottom = 6.dp)) {
            Text("WHAT'S NEW", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                state.release.notes,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "1.6 MB", or null when GitHub did not give the size. */
private fun megabytes(release: Release): String? =
    release.apkSize.takeIf { it > 0 }?.let { String.format(Locale.ROOT, "%.1f MB", it / 1_048_576.0) }

/** A label and its value on a ruled line, as on a contact's page. */
@Composable
private fun InfoRow(icon: ImageVector, tint: Tint, label: String, value: String) {
    LinedEntry(icon, tint, Modifier.fillMaxWidth().padding(top = 12.dp), badgeSize = 36.dp) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
