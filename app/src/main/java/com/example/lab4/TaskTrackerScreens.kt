package com.example.lab4

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument

@Composable
fun TaskTrackerApp() {
    val app = LocalContext.current.applicationContext as Application
    val viewModel: TaskViewModel = viewModel(factory = TaskViewModel.Factory(app))
    val navController = rememberNavController()

    NavHost(navController, startDestination = "subjects") {
        composable("subjects") {
            SubjectListScreen(viewModel, navController)
        }
        composable("labs/{subjectId}", arguments = listOf(navArgument("subjectId") { type = NavType.LongType })) {
            val id = it.arguments?.getLong("subjectId") ?: -1L
            LaunchedEffect(id) { viewModel.setSubject(id) }
            LabListScreen(viewModel, navController)
        }
        composable("detail/{labId}", arguments = listOf(navArgument("labId") { type = NavType.LongType })) {
            val id = it.arguments?.getLong("labId") ?: -1L
            LaunchedEffect(id) { viewModel.loadLabDetail(id) }
            LabDetailScreen(viewModel, navController)
        }
    }
}

// === ЕКРАН ПРЕДМЕТІВ ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectListScreen(vm: TaskViewModel, nav: NavController) {
    val subjects by vm.subjectsState.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Мої Предмети") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) {
                Icon(Icons.Default.Add, "Додати")
            }
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp)) {
            items(subjects) { sub ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { nav.navigate("labs/${sub.subjectId}") }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(sub.name, style = MaterialTheme.typography.titleLarge)
                        Text("Лабораторних: ${sub.totalLabs}")
                    }
                }
            }
        }
        if (showDialog) {
            AddSubjectDialog({ showDialog = false }) { name, count ->
                vm.addSubject(name, count)
                showDialog = false
            }
        }
    }
}

@Composable
fun AddSubjectDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var countStr by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новий предмет") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Назва") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = countStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) countStr = it },
                    label = { Text("Кількість лаб") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank() && countStr.isNotBlank()) onConfirm(name, countStr.toInt()) }) { Text("Додати") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати") } }
    )
}

// === ЕКРАН ЛАБОРАТОРНИХ ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabListScreen(vm: TaskViewModel, nav: NavController) {
    val labs by vm.labWorksState.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Лабораторні") }, navigationIcon = {
                IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) {
                Icon(Icons.Default.Add, "Додати")
            }
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp)) {
            items(labs) { lab ->
                val color = when(lab.status) {
                    Status.COMPLETED -> Color.Green.copy(alpha=0.2f)
                    Status.IN_PROGRESS -> Color.Yellow.copy(alpha=0.2f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { nav.navigate("detail/${lab.labWorkId}") },
                    colors = CardDefaults.cardColors(containerColor = color)
                ) {
                    Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Лаб ${lab.number}: ${lab.name}", style = MaterialTheme.typography.titleMedium)
                            if (!lab.comment.isNullOrBlank()) Text(lab.comment, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(lab.status.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (showDialog) {
            AddLabDialog({ showDialog = false }) { name, num ->
                vm.addLabWork(vm.currentSubjectId, name, num)
                showDialog = false
            }
        }
    }
}

@Composable
fun AddLabDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var numStr by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Нова лабораторна") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Тема") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = numStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) numStr = it },
                    label = { Text("Номер") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank() && numStr.isNotBlank()) onConfirm(name, numStr.toInt()) }) { Text("Додати") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати") } }
    )
}

// === ЕКРАН ДЕТАЛЕЙ ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabDetailScreen(vm: TaskViewModel, nav: NavController) {
    val state = vm.labDetailState
    Scaffold(
        topBar = { TopAppBar(title = { Text(state.labWork?.name ?: "Деталі") }, navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) },
        floatingActionButton = {
            FloatingActionButton({ vm.saveLab(); nav.popBackStack() }) { Icon(Icons.Default.Done, "Save") }
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            Text("Статус:", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Status.entries.forEach { s ->
                    FilterChip(
                        selected = state.currentStatus == s,
                        onClick = { vm.updateStatus(s) },
                        label = { Text(s.label) },
                        leadingIcon = if (state.currentStatus == s) { { Icon(Icons.Default.Done, null, Modifier.size(FilterChipDefaults.IconSize)) } } else null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.currentComment,
                onValueChange = { vm.updateComment(it) },
                label = { Text("Коментар") },
                modifier = Modifier.fillMaxWidth().height(150.dp)
            )
        }
    }
}