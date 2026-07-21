package com.snotes.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mohamedrejeb.richeditor.annotation.ExperimentalRichTextApi
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.model.rememberRichTextState
import com.mohamedrejeb.richeditor.ui.material3.RichTextEditor
import com.mohamedrejeb.richeditor.ui.material3.RichTextEditorDefaults
import com.snotes.app.ui.EditorViewModel
import com.snotes.app.ui.LocalBiometricActions
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Heading sizes the 'T' button cycles through: large -> medium -> small -> off. */
private val HEADING_LARGE = 28.sp
private val HEADING_MEDIUM = 22.sp
private val HEADING_SMALL = 18.sp
private val HEADING_SIZES = listOf(HEADING_LARGE, HEADING_MEDIUM, HEADING_SMALL)

/**
 * Advances the heading style at the cursor/selection to the next size in the cycle,
 * returning to normal body text after the smallest one.
 */
@OptIn(ExperimentalRichTextApi::class)
private fun cycleHeading(rich: RichTextState, current: TextUnit?) {
    val next = when (current) {
        HEADING_LARGE -> HEADING_MEDIUM
        HEADING_MEDIUM -> HEADING_SMALL
        HEADING_SMALL -> null
        else -> HEADING_LARGE
    }
    if (current != null) {
        rich.removeSpanStyle(SpanStyle(fontSize = current, fontWeight = FontWeight.Bold))
    }
    if (next != null) {
        rich.addSpanStyle(SpanStyle(fontSize = next, fontWeight = FontWeight.Bold))
    }
}

@Composable
fun EditorScreen(
    noteId: Long,
    onDone: () -> Unit,
    vm: EditorViewModel = viewModel()
) {
    androidx.compose.runtime.LaunchedEffect(noteId) { vm.load(noteId) }
    val state by vm.state.collectAsStateWithLifecycle()

    if (!state.loaded) {
        // Opaque themed placeholder — a transparent one would let the window
        // background flash through while the note loads.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }
    // Seed the editor once the note has loaded; body is Markdown.
    EditorContent(vm = vm, initialBody = state.body, onDone = onDone)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalRichTextApi::class, FlowPreview::class)
@Composable
private fun EditorContent(
    vm: EditorViewModel,
    initialBody: String,
    onDone: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val actions = LocalBiometricActions.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Rich-text state, seeded once from the note's Markdown body.
    val rich = rememberRichTextState()
    androidx.compose.runtime.LaunchedEffect(Unit) { rich.setMarkdown(initialBody) }

    // Undo history as a stack of Markdown checkpoints (debounced typing bursts),
    // plus a redo stack of checkpoints that were undone.
    val history = remember { mutableStateListOf(initialBody) }
    val redoStack = remember { mutableStateListOf<String>() }
    val canUndo = history.size > 1
    val canRedo = redoStack.isNotEmpty()

    androidx.compose.runtime.LaunchedEffect(rich) {
        snapshotFlow { rich.annotatedString }
            .drop(1)
            .debounce(400)
            .collect {
                val md = rich.toMarkdown()
                // After an undo/redo the content equals history.last(), so it is skipped
                // here — only a genuine new edit records a checkpoint and drops the
                // redo trail.
                if (history.lastOrNull() != md) {
                    history.add(md)
                    redoStack.clear()
                }
            }
    }

    fun save(withFeedback: Boolean, after: () -> Unit) {
        vm.save(rich.toMarkdown()) { saved ->
            if (withFeedback) {
                scope.launch { snackbar.showSnackbar(if (saved) "Saved" else "Nothing to save") }
            }
            after()
        }
    }

    fun undo() {
        if (history.size <= 1) return
        val undone = history.removeAt(history.lastIndex)
        redoStack.add(undone)
        rich.setMarkdown(history.last())
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val restored = redoStack.removeAt(redoStack.lastIndex)
        history.add(restored)
        rich.setMarkdown(restored)
    }

    BackHandler { save(withFeedback = false) { onDone() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.id == 0L) "New note" else "Edit note") },
                navigationIcon = {
                    IconButton(onClick = { save(withFeedback = false) { onDone() } }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back")
                    }
                },
                actions = {
                    IconButton(onClick = { undo() }, enabled = canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { redo() }, enabled = canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { save(withFeedback = true) {} }) {
                        Icon(Icons.Filled.Check, contentDescription = "Save")
                    }
                    if (state.id != 0L) {
                        IconButton(onClick = {
                            actions.confirm(
                                "Delete note",
                                "Authenticate to move this note to the trash"
                            ) { vm.moveToTrash(onDone) }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Move to trash")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val transparentFields = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        )
        val editorColors = RichTextEditorDefaults.richTextEditorColors(
            containerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.primary
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TextField(
                value = state.title,
                onValueChange = vm::onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Title") },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                colors = transparentFields
            )
            RichTextEditor(
                state = rich,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                placeholder = { Text("Start writing…") },
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = editorColors
            )
            FormattingToolbar(rich = rich)
        }
    }
}

@OptIn(ExperimentalRichTextApi::class)
@Composable
private fun FormattingToolbar(rich: RichTextState) {
    val span = rich.currentSpanStyle
    val isBold = span.fontWeight == FontWeight.Bold
    val isItalic = span.fontStyle == FontStyle.Italic
    val headingSize: TextUnit? = HEADING_SIZES.firstOrNull { it == span.fontSize }
    val headingLabel = when (headingSize) {
        HEADING_LARGE -> "large"
        HEADING_MEDIUM -> "medium"
        HEADING_SMALL -> "small"
        else -> "off"
    }

    Surface(tonalElevation = 2.dp) {
        Column(modifier = Modifier.navigationBarsPadding().imePadding()) {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FormatToggle(
                    checked = isBold,
                    onCheckedChange = {
                        rich.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    },
                    icon = { Icon(Icons.Filled.FormatBold, contentDescription = "Bold") }
                )
                FormatToggle(
                    checked = isItalic,
                    onCheckedChange = {
                        rich.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    },
                    icon = { Icon(Icons.Filled.FormatItalic, contentDescription = "Italic") }
                )
                FormatToggle(
                    checked = headingSize != null,
                    onCheckedChange = { cycleHeading(rich, headingSize) },
                    icon = {
                        Icon(
                            Icons.Filled.Title,
                            contentDescription = "Heading size: $headingLabel",
                            // Icon shrinks with the heading size so the active step is visible.
                            modifier = Modifier.size(
                                when (headingSize) {
                                    HEADING_MEDIUM -> 20.dp
                                    HEADING_SMALL -> 16.dp
                                    else -> 24.dp
                                }
                            )
                        )
                    }
                )
                FormatToggle(
                    checked = rich.isUnorderedList,
                    onCheckedChange = { rich.toggleUnorderedList() },
                    icon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Bullet list") }
                )
                FormatToggle(
                    checked = rich.isOrderedList,
                    onCheckedChange = { rich.toggleOrderedList() },
                    icon = { Icon(Icons.Filled.FormatListNumbered, contentDescription = "Numbered list") }
                )
            }
        }
    }
}

@Composable
private fun FormatToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: @Composable () -> Unit
) {
    FilledIconToggleButton(checked = checked, onCheckedChange = onCheckedChange) {
        icon()
    }
}
