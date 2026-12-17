package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderPageActionsDialog(
    onDismissRequest: () -> Unit,
    onSetAsCover: (/* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    onShare: (copyToClipboard: Boolean, /* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    onSave: (/* SY --> */useExtraPage: Boolean/* SY <-- */) -> Unit,
    // SY -->
    onShareCombined: (copyToClipboard: Boolean) -> Unit,
    onSaveCombined: () -> Unit,
    hasExtraPage: Boolean,
    // SY <--
    // KMK -->
    onReadAloud: (() -> Unit)? = null,
    onBookmarkPage: () -> Unit = {},
    onTranslate: () -> Unit = {},
    onPanels: () -> Unit = {},
    onSend: () -> Unit = {},
    onBubbles: () -> Unit = {},
    onAllPages: () -> Unit = {},
    onQuote: () -> Unit = {},
    onCharacters: () -> Unit = {},
    onAdPage: () -> Unit = {},
    onGlossary: () -> Unit = {},
    onMusic: () -> Unit = {},
    onRemote: () -> Unit = {},
    onCompare: () -> Unit = {},
    // KMK <--
) {
    var showSetCoverDialog by remember { mutableStateOf(false) }
    // SY -->
    var useExtraPage by remember { mutableStateOf(false) }
    // SY <--

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_set_first_page_cover
                        } else {
                            MR.strings.set_as_cover
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Photo,
                    onClick = { showSetCoverDialog = true },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            KMR.strings.action_copy_to_clipboard_first_page
                        } else {
                            MR.strings.action_copy_to_clipboard
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.ContentCopy,
                    onClick = {
                        // SY -->
                        onShare(true, false)
                        // SY <--
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_share_first_page
                        } else {
                            MR.strings.action_share
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Share,
                    onClick = {
                        // SY -->
                        onShare(false, false)
                        // SY <--
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        // SY -->
                        if (hasExtraPage) {
                            SYMR.strings.action_save_first_page
                        } else {
                            MR.strings.action_save
                        },
                        // SY <--
                    ),
                    icon = Icons.Outlined.Save,
                    onClick = {
                        // SY -->
                        onSave(false)
                        // SY <--
                        onDismissRequest()
                    },
                )
            }
            // KMK -->
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onBookmarkPage()
                    onDismissRequest()
                },
            ) {
                Text(stringResource(KMR.strings.tachiredo_bookmark_page))
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onTranslate()
                    onDismissRequest()
                },
            ) {
                Text("Translate this page")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onCompare()
                    onDismissRequest()
                },
            ) {
                Text("Compare with other sources")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onPanels()
                    onDismissRequest()
                },
            ) {
                Text("Read panel by panel")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onSend()
                    onDismissRequest()
                },
            ) {
                Text("Send this page to another device")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onBubbles()
                    onDismissRequest()
                },
            ) {
                Text("Zoom speech bubbles")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onAllPages()
                    onDismissRequest()
                },
            ) {
                Text("All pages of this chapter")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onQuote()
                    onDismissRequest()
                },
            ) {
                Text("Make a quote card")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onCharacters()
                    onDismissRequest()
                },
            ) {
                Text("Who is in this?")
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onAdPage()
                    onDismissRequest()
                },
            ) {
                Text("This is an ad: skip pages like it")
            }
            listOf(
                "Glossary for this series" to onGlossary,
                "Reading music on / off" to onMusic,
                "Turn pages from a watch or headset on / off" to onRemote,
            ).forEach { (label, action) ->
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        action()
                        onDismissRequest()
                    },
                ) {
                    Text(label)
                }
            }
            if (onReadAloud != null) {
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onReadAloud()
                        onDismissRequest()
                    },
                ) {
                    Text(stringResource(KMR.strings.action_read_aloud))
                }
            }
            // KMK <--
            if (hasExtraPage) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_set_second_page_cover),
                        icon = Icons.Outlined.Photo,
                        onClick = {
                            showSetCoverDialog = true
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.action_copy_to_clipboard_second_page),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            onShare(true, true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_share_second_page),
                        icon = Icons.Outlined.Share,
                        onClick = {
                            onShare(false, true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_save_second_page),
                        icon = Icons.Outlined.Save,
                        onClick = {
                            onSave(true)
                            onDismissRequest()
                        },
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(KMR.strings.action_copy_to_clipboard_combined_page),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            onShareCombined(true)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_share_combined_page),
                        icon = Icons.Outlined.Share,
                        onClick = {
                            onShareCombined(false)
                            onDismissRequest()
                        },
                    )
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(SYMR.strings.action_save_combined_page),
                        icon = Icons.Outlined.Save,
                        onClick = {
                            onSaveCombined()
                            onDismissRequest()
                        },
                    )
                }
            }
        }
    }

    if (showSetCoverDialog) {
        SetCoverDialog(
            onConfirm = {
                // SY -->
                onSetAsCover(useExtraPage)
                showSetCoverDialog = false
                useExtraPage = false
                // SY <--
            },
            onDismiss = { showSetCoverDialog = false },
        )
    }
}

@Composable
private fun SetCoverDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        text = {
            Text(stringResource(MR.strings.confirm_set_image_as_cover))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        onDismissRequest = onDismiss,
    )
}
