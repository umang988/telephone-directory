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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
                        value = "Your contacts stay on this phone. The app has no internet access and asks for no permissions.",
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
            Text(detail, style = MaterialTheme.typography.bodySmall)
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

/** A label and its value on a ruled line, as on a contact's page. */
@Composable
private fun InfoRow(icon: ImageVector, tint: Tint, label: String, value: String) {
    LinedEntry(icon, tint, Modifier.fillMaxWidth().padding(top = 12.dp), badgeSize = 36.dp) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
