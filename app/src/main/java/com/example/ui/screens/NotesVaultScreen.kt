package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ALL_SEMESTERS
import com.example.data.NoteAiTool
import com.example.data.StudyNote
import com.example.ui.components.ClavioTopAppBar
import com.example.ui.components.FormattedAcademicText
import com.example.ui.theme.ClavioCoralSpark
import com.example.ui.theme.ClavioMidnightNavy
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalClavioColors
import com.example.viewmodel.AiStudioViewModel
import com.example.viewmodel.AiTextUiState
import com.example.viewmodel.ClavioViewModel

@Composable
fun NotesVaultScreen(
    viewModel: ClavioViewModel,
    aiViewModel: AiStudioViewModel,
    notes: List<StudyNote>,
    defaultSemester: String,
    triggerPdfPickerOnOpen: Boolean,
    onPdfPickerConsumed: () -> Unit,
    onQuizFromNote: (StudyNote) -> Unit
) {
    val context = LocalContext.current
    val selectedSemester by viewModel.selectedSemesterFilter.collectAsStateWithLifecycle()
    val selectedSubject by viewModel.selectedSubjectFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.noteSearchQuery.collectAsStateWithLifecycle()
    val clavioColors = LocalClavioColors.current

    var editingNote by remember { mutableStateOf<StudyNote?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var pendingPdfUri by remember { mutableStateOf<String?>(null) }
    var pendingPdfName by remember { mutableStateOf<String?>(null) }
    var viewingNote by remember { mutableStateOf<StudyNote?>(null) }
    var activePdfViewerUri by remember { mutableStateOf<Pair<String, String>?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some providers don't support persistable URI grants; still readable in current session
            }
            val displayName = resolveDocumentDisplayName(context, uri) ?: "Attached_Study_Material.pdf"
            pendingPdfUri = uri.toString()
            pendingPdfName = displayName
            editingNote = null
            showEditorSheet = true
        }
    }

    LaunchedEffect(triggerPdfPickerOnOpen) {
        if (triggerPdfPickerOnOpen) {
            onPdfPickerConsumed()
            pdfPickerLauncher.launch(arrayOf("application/pdf"))
        }
    }

    val subjects = remember(notes) {
        listOf("All") + notes.map { it.subject }.distinct().sorted()
    }

    val filteredNotes = remember(notes, selectedSemester, selectedSubject, searchQuery) {
        notes.filter { note ->
            val semOk = selectedSemester == "All" || note.semester == selectedSemester
            val subjOk = selectedSubject == "All" || note.subject == selectedSubject
            val q = searchQuery.trim().lowercase()
            val searchOk = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.subject.lowercase().contains(q) ||
                note.content.lowercase().contains(q) ||
                note.keyFormulas.lowercase().contains(q)
            semOk && subjOk && searchOk
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ClavioTopAppBar(
                subtitle = "PDF & Notes Vault",
                trailingContent = {
                    FilledTonalButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("attach_pdf_toolbar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = "Attach PDF",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Attach PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Instant Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::setNoteSearchQuery,
                        placeholder = { Text("Search notes, subjects, or formulas...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setNoteSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notes_search_input")
                    )
                }

                // Semester Filter Chips (Sem 1..8)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (listOf("All") + ALL_SEMESTERS).forEach { sem ->
                            FilterChip(
                                selected = selectedSemester == sem,
                                onClick = { viewModel.setSemesterFilter(sem) },
                                label = { Text(sem) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ClavioMidnightNavy,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Subject Folder Chips
                if (subjects.size > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            subjects.forEach { subj ->
                                FilterChip(
                                    selected = selectedSubject == subj,
                                    onClick = { viewModel.setSubjectFilter(subj) },
                                    leadingIcon = if (subj != "All") {
                                        { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                    } else null,
                                    label = { Text(subj) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ClavioCoralSpark,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                if (filteredNotes.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, clavioColors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = ClavioCoralSpark,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = if (notes.isEmpty()) "Your Notes Vault is Empty" else "No matching notes found",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Create structured formula notes, attach semester PDFs, or save AI-generated exam answers directly here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredNotes, key = { it.id }) { note ->
                        NoteVaultCard(
                            note = note,
                            onClick = {
                                aiViewModel.clearNoteToolState()
                                viewingNote = note
                            },
                            onOpenPdf = { uriStr, name ->
                                activePdfViewerUri = uriStr to name
                            }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingNote = null
                pendingPdfUri = null
                pendingPdfName = null
                showEditorSheet = true
            },
            containerColor = ClavioCoralSpark,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_note_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "New study note")
        }
    }

    if (showEditorSheet) {
        NoteEditorBottomSheet(
            existingNote = editingNote,
            defaultSemester = defaultSemester,
            initialPdfUri = pendingPdfUri ?: editingNote?.pdfUri,
            initialPdfName = pendingPdfName ?: editingNote?.pdfDisplayName,
            onAttachPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
            onSave = { title, subject, semester, content, formulas, pdfUri, pdfName ->
                viewModel.saveStudyNote(
                    existingNoteId = editingNote?.id,
                    title = title,
                    subject = subject,
                    semester = semester,
                    content = content,
                    keyFormulas = formulas,
                    pdfUri = pdfUri,
                    pdfDisplayName = pdfName,
                    aiSummary = editingNote?.aiSummary,
                    onSaved = {
                        showEditorSheet = false
                        editingNote = null
                        pendingPdfUri = null
                        pendingPdfName = null
                    }
                )
            },
            onDismiss = {
                showEditorSheet = false
                editingNote = null
                pendingPdfUri = null
                pendingPdfName = null
            }
        )
    }

    viewingNote?.let { note ->
        val freshNote = notes.firstOrNull { it.id == note.id } ?: note
        NoteDetailAndAiToolsSheet(
            note = freshNote,
            aiViewModel = aiViewModel,
            onEdit = {
                viewingNote = null
                editingNote = freshNote
                showEditorSheet = true
            },
            onDelete = {
                viewingNote = null
                viewModel.deleteNote(freshNote.id)
            },
            onSaveAiInsight = { insight ->
                viewModel.saveNoteAiSummary(freshNote.id, insight)
            },
            onOpenPdf = { uriStr, name ->
                activePdfViewerUri = uriStr to name
            },
            onQuizMe = {
                viewingNote = null
                onQuizFromNote(freshNote)
            },
            onDismiss = {
                aiViewModel.clearNoteToolState()
                viewingNote = null
            }
        )
    }

    activePdfViewerUri?.let { (uriStr, title) ->
        InAppPdfViewerDialog(
            uriString = uriStr,
            title = title,
            onDismiss = { activePdfViewerUri = null }
        )
    }
}

@Composable
private fun NoteVaultCard(
    note: StudyNote,
    onClick: () -> Unit,
    onOpenPdf: (String, String) -> Unit
) {
    val clavioColors = LocalClavioColors.current
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, clavioColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("note_card_${note.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = note.semester,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = note.subject,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!note.aiSummary.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Has AI summary",
                        tint = ClavioCoralSpark,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = note.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (note.content.isNotBlank()) {
                Text(
                    text = note.content.replace("#", "").replace("**", "").trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!note.pdfUri.isNullOrBlank()) {
                Surface(
                    color = ClavioMidnightNavy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable {
                        onOpenPdf(note.pdfUri, note.pdfDisplayName ?: "Document.pdf")
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = "Open attached PDF",
                            tint = ClavioCoralSpark,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = note.pdfDisplayName ?: "Open Attached PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorBottomSheet(
    existingNote: StudyNote?,
    defaultSemester: String,
    initialPdfUri: String?,
    initialPdfName: String?,
    onAttachPdf: () -> Unit,
    onSave: (title: String, subject: String, semester: String, content: String, formulas: String, pdfUri: String?, pdfName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(existingNote, initialPdfName) {
        mutableStateOf(existingNote?.title ?: initialPdfName?.removeSuffix(".pdf").orEmpty())
    }
    var subject by remember(existingNote) { mutableStateOf(existingNote?.subject.orEmpty()) }
    var semester by remember(existingNote, defaultSemester) {
        mutableStateOf(existingNote?.semester ?: defaultSemester)
    }
    var keyFormulas by remember(existingNote) { mutableStateOf(existingNote?.keyFormulas.orEmpty()) }
    var content by remember(existingNote) { mutableStateOf(existingNote?.content.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existingNote == null) "New Study Note" else "Edit Study Note",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorMsg = null },
                label = { Text("Note Title") },
                placeholder = { Text("e.g., Unit 3: Normalization & BCNF") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_editor_title")
            )

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it; errorMsg = null },
                label = { Text("Subject Folder") },
                placeholder = { Text("e.g., DBMS") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_editor_subject")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ALL_SEMESTERS.forEach { sem ->
                    FilterChip(
                        selected = semester == sem,
                        onClick = { semester = sem },
                        label = { Text(sem) }
                    )
                }
            }

            OutlinedTextField(
                value = keyFormulas,
                onValueChange = { keyFormulas = it },
                label = { Text("Key Formulas / Equations (Optional)") },
                placeholder = { Text("e.g., R(A,B,C) lossless iff R1 ∩ R2 -> R1 or R2") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Structured Notes & Keypoints") },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_editor_content")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onAttachPdf) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (initialPdfName != null) "PDF Attached" else "Attach PDF")
                }
                if (!initialPdfName.isNullOrBlank()) {
                    Text(
                        text = initialPdfName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .weight(1f)
                    )
                }
            }

            errorMsg?.let {
                Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (title.isBlank() || subject.isBlank()) {
                        errorMsg = "Please enter both a note title and subject name."
                    } else {
                        onSave(title, subject, semester, content, keyFormulas, initialPdfUri, initialPdfName)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ClavioCoralSpark,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_note_button")
            ) {
                Text("Save to Notes Vault", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteDetailAndAiToolsSheet(
    note: StudyNote,
    aiViewModel: AiStudioViewModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSaveAiInsight: (String) -> Unit,
    onOpenPdf: (String, String) -> Unit,
    onQuizMe: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val aiToolState by aiViewModel.noteToolState.collectAsStateWithLifecycle()
    val activeTool by aiViewModel.activeNoteTool.collectAsStateWithLifecycle()
    val clavioColors = LocalClavioColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${note.semester} • ${note.subject}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ClavioCoralSpark,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit note")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete note",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (!note.pdfUri.isNullOrBlank()) {
                Button(
                    onClick = { onOpenPdf(note.pdfUri, note.pdfDisplayName ?: "Study PDF") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ClavioMidnightNavy,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = ClavioCoralSpark)
                    Spacer(Modifier.width(8.dp))
                    Text("Read PDF: ${note.pdfDisplayName ?: "Attached Document"}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // 1-Tap AI Study Tools Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, clavioColors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ClavioCoralSpark, modifier = Modifier.size(18.dp))
                        Text(
                            text = "1-Tap AI Study Tools",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NoteAiTool.entries.forEach { tool ->
                            FilledTonalButton(
                                onClick = { aiViewModel.runNoteAiTool(note, tool) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("note_ai_tool_${tool.name}")
                            ) {
                                Text(tool.shortLabel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        FilledTonalButton(
                            onClick = onQuizMe,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Quiz Me", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    when (val state = aiToolState) {
                        AiTextUiState.Idle -> Unit
                        AiTextUiState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = ClavioCoralSpark, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Running ${activeTool?.label ?: "AI tool"}...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        is AiTextUiState.Error -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        is AiTextUiState.Streaming, is AiTextUiState.Success -> {
                            val outputText = when (state) {
                                is AiTextUiState.Streaming -> state.text
                                is AiTextUiState.Success -> state.text
                                else -> ""
                            }
                            HorizontalDivider()
                            FormattedAcademicText(markdown = outputText)
                            if (state is AiTextUiState.Success) {
                                OutlinedButton(
                                    onClick = { onSaveAiInsight(outputText) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.BookmarkAdded, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pin AI Output to This Note")
                                }
                            }
                        }
                    }
                }
            }

            if (note.keyFormulas.isNotBlank()) {
                Surface(
                    color = clavioColors.codeBackground,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "KEY FORMULAS",
                            style = MaterialTheme.typography.labelSmall,
                            color = ClavioCoralSpark
                        )
                        Text(
                            text = note.keyFormulas,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }

            if (!note.aiSummary.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PINNED AI REVISION INSIGHT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FormattedAcademicText(markdown = note.aiSummary)
                    }
                }
            }

            if (note.content.isNotBlank()) {
                FormattedAcademicText(markdown = note.content)
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InAppPdfViewerDialog(
    uriString: String,
    title: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentPage by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    val rendererHolder = remember(uriString) {
        try {
            val pfd = context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")
            if (pfd != null) {
                val renderer = PdfRenderer(pfd)
                pageCount = renderer.pageCount
                Pair(pfd, renderer)
            } else {
                loadError = "Unable to open PDF descriptor. Re-attach the PDF if moved."
                null
            }
        } catch (e: Exception) {
            loadError = e.localizedMessage ?: "Cannot render this PDF file."
            null
        }
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            try {
                rendererHolder?.second?.close()
                rendererHolder?.first?.close()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(rendererHolder, currentPage) {
        val renderer = rendererHolder?.second ?: return@LaunchedEffect
        if (renderer.pageCount > 0 && currentPage in 0 until renderer.pageCount) {
            try {
                val page = renderer.openPage(currentPage)
                val bmp = Bitmap.createBitmap(
                    (page.width * 2).coerceAtMost(1600),
                    (page.height * 2).coerceAtMost(2200),
                    Bitmap.Config.ARGB_8888
                )
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                renderedBitmap = bmp
            } catch (e: Exception) {
                loadError = e.localizedMessage ?: "Failed to render PDF page."
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ClavioMidnightNavy)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close PDF", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loadError != null -> Text(
                            text = loadError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        renderedBitmap != null -> {
                            val bmp = renderedBitmap!!
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "PDF page ${currentPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                            )
                        }
                        else -> CircularProgressIndicator(color = ClavioCoralSpark)
                    }
                }

                if (pageCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (currentPage > 0) currentPage-- },
                            enabled = currentPage > 0
                        ) { Text("Previous") }

                        Text(
                            text = "Page ${currentPage + 1} / $pageCount",
                            style = MaterialTheme.typography.labelLarge
                        )

                        Button(
                            onClick = { if (currentPage < pageCount - 1) currentPage++ },
                            enabled = currentPage < pageCount - 1,
                            colors = ButtonDefaults.buttonColors(containerColor = ClavioCoralSpark, contentColor = Color.White)
                        ) { Text("Next") }
                    }
                }
            }
        }
    }
}

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}
