package app.tachiredo.bookmark

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import tachiyomi.domain.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class PageBookmarksScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var bookmarks by remember { mutableStateOf(PageBookmarks.all()) }

        var editing by remember { mutableStateOf<PageBookmark?>(null) }
        editing?.let { bookmark ->
            var text by remember(bookmark) { mutableStateOf(bookmark.note) }
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(stringResource(KMR.strings.tachiredo_bookmark_note)) },
                text = { OutlinedTextField(text, { text = it }) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            PageBookmarks.note(bookmark, text)
                            bookmarks = PageBookmarks.all()
                            editing = null
                        },
                    ) { Text(stringResource(MR.strings.action_ok)) }
                },
                dismissButton = {
                    TextButton(onClick = { editing = null }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }

        fun open(bookmark: PageBookmark) = scope.launch {
            val manga = Injekt.get<GetMangaByUrlAndSourceId>().await(bookmark.mangaUrl, bookmark.source)
            val chapter = manga?.let { Injekt.get<GetChapterByUrlAndMangaId>().await(bookmark.chapterUrl, it.id) }
            if (chapter == null) {
                context.toast(KMR.strings.tachiredo_bookmark_missing)
            } else {
                context.startActivity(ReaderActivity.newIntent(context, manga.id, chapter.id, bookmark.page))
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tachiredo_page_bookmarks),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            if (bookmarks.isEmpty()) {
                EmptyScreen(KMR.strings.tachiredo_no_bookmarks, modifier = Modifier.padding(contentPadding))
                return@Scaffold
            }
            ScrollbarLazyColumn(contentPadding = contentPadding) {
                items(bookmarks) { bookmark ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { open(bookmark) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bookmark.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${bookmark.chapter} · ${bookmark.page + 1}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (bookmark.note.isNotEmpty()) {
                                Text(bookmark.note, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        IconButton(onClick = { editing = bookmark }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(KMR.strings.tachiredo_bookmark_note))
                        }
                        IconButton(
                            onClick = {
                                PageBookmarks.remove(bookmark)
                                bookmarks = PageBookmarks.all()
                            },
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(MR.strings.action_delete))
                        }
                    }
                }
            }
        }
    }
}
