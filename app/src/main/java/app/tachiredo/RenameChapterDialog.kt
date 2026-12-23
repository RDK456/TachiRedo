package app.tachiredo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.download.DownloadManager
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun RenameChapterDialog(chapter: Chapter, onDone: () -> Unit) {
    var name by remember { mutableStateOf(chapter.name) }
    val scope = rememberCoroutineScope()
    val group = chapter.scanlator?.takeIf { it.isNotBlank() }
    var prefer by remember { mutableStateOf(group != null && TitleChoices.group(chapter.mangaId) == group) }
    var skip by remember { mutableStateOf(TitleChoices.skip(chapter.mangaId).takeIf { it > 0 }?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(MR.strings.action_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
                if (group != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { prefer = !prefer },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = prefer, onCheckedChange = { prefer = it })
                        Text(stringResource(KMR.strings.tachiredo_prefer_group, group))
                    }
                }
                OutlinedTextField(
                    value = skip,
                    onValueChange = { v -> skip = v.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(KMR.strings.tachiredo_skip_pages)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val groups = TitleChoices.groups
                    if (prefer) {
                        groups.set(TitleChoices.with(groups.get(), chapter.mangaId, group))
                    } else if (group != null && TitleChoices.group(chapter.mangaId) == group) {
                        groups.set(TitleChoices.with(groups.get(), chapter.mangaId, null))
                    }
                    TitleChoices.skips.set(
                        TitleChoices.with(TitleChoices.skips.get(), chapter.mangaId, skip.takeIf { (it.toIntOrNull() ?: 0) > 0 }),
                    )
                    scope.launch {
                        withNonCancellableContext {
                            val manga = Injekt.get<GetManga>().await(chapter.mangaId)
                            if (manga != null && name.trim() != chapter.name) {
                                ChapterNames.entries.set(
                                    ChapterNames.with(ChapterNames.entries.get(), ChapterNames.key(manga.source, chapter.url), name),
                                )
                                // The download is found by the chapter's name, so its folder follows
                                Injekt.get<SourceManager>().get(manga.source)?.let {
                                    Injekt.get<DownloadManager>().renameChapter(it, manga, chapter, chapter.copy(name = name.trim()))
                                }
                            }
                            Injekt.get<UpdateChapter>().await(ChapterUpdate(id = chapter.id, name = name.trim()))
                        }
                        onDone()
                    }
                },
            ) { Text(stringResource(MR.strings.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(MR.strings.action_cancel)) } },
    )
}
