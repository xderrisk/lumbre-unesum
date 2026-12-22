package ec.edu.unesum.lumbre

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.material3.ripple
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.unesum.lumbre.data.BackgroundEntry
import ec.edu.unesum.lumbre.data.MediaEntry
import ec.edu.unesum.lumbre.data.DocentesRepository
import ec.edu.unesum.lumbre.data.MediaRepository
import ec.edu.unesum.lumbre.data.ParalelosRepository
import ec.edu.unesum.lumbre.data.SensorRepository
import ec.edu.unesum.lumbre.model.Sensor
import ec.edu.unesum.lumbre.model.SensorAssignment
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ec.edu.unesum.lumbre.model.cursorAfterDigits
import ec.edu.unesum.lumbre.model.formatMacInput
import ec.edu.unesum.lumbre.model.isValidMac
import ec.edu.unesum.lumbre.model.SensorStatus
import ec.edu.unesum.lumbre.model.TeacherAssignment
import ec.edu.unesum.lumbre.model.isGradeInUse
import ec.edu.unesum.lumbre.model.isSubjectInUse
import ec.edu.unesum.lumbre.model.isTeacherInUse
import ec.edu.unesum.lumbre.model.isParallelInUse
import ec.edu.unesum.lumbre.ui.LoginResult
import ec.edu.unesum.lumbre.ui.LumbreViewModel
import ec.edu.unesum.lumbre.ui.UiState
import ec.edu.unesum.lumbre.ui.TvScreen
import ec.edu.unesum.lumbre.data.MediaManifestEntry
import ec.edu.unesum.lumbre.ui.theme.LumbreTheme
import ec.edu.unesum.lumbre.ui.theme.statusCardColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun Context.isTvDevice(): Boolean {
    val uiModeTv =
        (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    return uiModeTv || packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LumbreTheme {
                LumbreApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LumbreApp(viewModel: LumbreViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = remember(context) { context.isTvDevice() }
    if (isTv) {
        val mediaRepository = remember(context) { MediaRepository(context.applicationContext) }
        var mediaEntries by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
        LaunchedEffect(Unit) {
            mediaRepository.observeMedia().collect { mediaEntries = it }
        }
        var backgroundUri by remember { mutableStateOf<android.net.Uri?>(null) }
        LaunchedEffect(Unit) {
            try {
                mediaRepository.ensureAnonymousSignIn()
                coroutineScope {
                    launch {
                        mediaRepository.observeManifest().collect { manifest ->
                            mediaRepository.syncManifest(manifest)
                        }
                    }
                    launch {
                        mediaRepository.observeBackground().collect { entry ->
                            mediaRepository.syncBackground(entry)
                            backgroundUri = entry
                                ?.let { mediaRepository.localBackgroundFile(it) }
                                ?.let { android.net.Uri.fromFile(it) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anonymous sign-in unavailable (provider disabled/offline):
                // keep showing whatever is already stored locally.
            }
        }
        TvScreen(
            sensors = state.sensors,
            isLoading = state.isLoading,
            isConnected = state.isConnected,
            mediaEntries = mediaEntries,
            backgroundUri = backgroundUri,
        )
        return
    }
    var showLogin by remember { mutableStateOf(false) }
    var showAddDevice by remember { mutableStateOf(false) }
    var adminTab by remember { mutableStateOf(AdminTab.CLASSROOMS) }
    var pendingAssignSensor by remember { mutableStateOf<Sensor?>(null) }
    var pendingTeacherSensor by remember { mutableStateOf<Sensor?>(null) }
    var pendingDeleteSensor by remember { mutableStateOf<Sensor?>(null) }
    var pendingEditSensor by remember { mutableStateOf<Sensor?>(null) }
    // System back from any admin tab returns to Classrooms; on Classrooms
    // it exits the app (the session persists). Dialogs handle back first.
    BackHandler(enabled = state.isAdmin && adminTab != AdminTab.CLASSROOMS) {
        adminTab = AdminTab.CLASSROOMS
    }
    // Classrooms is the landing tab whenever an admin session is active
    // (fresh login or restored on cold start).
    LaunchedEffect(state.isAdmin) {
        adminTab = AdminTab.CLASSROOMS
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val connectionFailedText = stringResource(R.string.connection_failed)
    val errorLabel = stringResource(R.string.error_label)

    LaunchedEffect(state.connectionFailed) {
        if (state.connectionFailed) snackbarHostState.showSnackbar(connectionFailedText)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.actionError) {
        state.actionError?.let {
            snackbarHostState.showSnackbar("$errorLabel: $it")
            viewModel.clearActionError()
        }
    }

    // Hoisted above the admin sub-screen branches: reachable from the admin
    // home shortcut even though that branch returns before the Scaffold.
    if (showAddDevice) {
        AddDeviceDialog(
            onDismiss = { showAddDevice = false },
            onAdd = { mac, name, onResult ->
                viewModel.addDevice(mac, name) { error ->
                    onResult(error)
                    if (error == null) showAddDevice = false
                }
            },
        )
    }

    pendingDeleteSensor?.let { sensor ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSensor = null },
            title = { Text(stringResource(R.string.delete_lab_title)) },
            text = { Text("${sensor.name}\n${stringResource(R.string.delete_lab_message)}") },
            confirmButton = {
                TextButton(
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    onClick = {
                        pendingDeleteSensor = null
                        viewModel.deleteDevice(sensor)
                    },
                ) {
                    Text(stringResource(R.string.delete_device))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSensor = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    pendingAssignSensor?.let { sensor ->
        AssignParaleloDialog(sensor = sensor, onDismiss = { pendingAssignSensor = null })
    }
    pendingTeacherSensor?.let { sensor ->
        AssignTeacherDialog(sensor = sensor, onDismiss = { pendingTeacherSensor = null })
    }
    pendingEditSensor?.let { sensor ->
        EditClassroomDialog(
            sensor = sensor,
            onDismiss = { pendingEditSensor = null },
            onSave = { newName, onResult ->
                viewModel.renameDevice(sensor, newName) { error ->
                    onResult(error)
                    if (error == null) pendingEditSensor = null
                }
            },
        )
    }

    if (state.isAdmin) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    AdminTabItem(AdminTab.CLASSROOMS, adminTab, Icons.Filled.GridView, stringResource(R.string.classrooms_tab)) { adminTab = it }
                    AdminTabItem(AdminTab.MEDIA, adminTab, Icons.Filled.PhotoLibrary, stringResource(R.string.manage_media)) { adminTab = it }
                    AdminTabItem(AdminTab.PARALLELS, adminTab, Icons.Filled.School, stringResource(R.string.manage_parallels)) { adminTab = it }
                    AdminTabItem(AdminTab.TEACHERS, adminTab, Icons.Filled.Person, stringResource(R.string.manage_teachers)) { adminTab = it }
                    AdminTabItem(AdminTab.SESSION, adminTab, Icons.Filled.AccountCircle, stringResource(R.string.session_tab)) { adminTab = it }
                }
            },
        ) { innerPadding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (adminTab) {
                    AdminTab.SESSION -> AdminHomeScreen(
                        email = state.email,
                        onLogout = { viewModel.logout() },
                    )
                    AdminTab.MEDIA -> MediaManagerScreen()
                    AdminTab.PARALLELS -> ParallelsManagerScreen()
                    AdminTab.TEACHERS -> TeachersManagerScreen()
                    AdminTab.CLASSROOMS -> Column(Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.manage_classrooms_title),
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { showAddDevice = true }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_device))
                            }
                        }
                        ClassroomGridContent(
                            state = state,
                            onDelete = { pendingDeleteSensor = it },
                            onAssign = { pendingAssignSensor = it },
                            onAssignTeacher = { pendingTeacherSensor = it },
                            onEdit = { pendingEditSensor = it },
                        )
                    }
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isAdmin) R.string.manage_classrooms_title
                            else R.string.classroom_status_title,
                        ),
                    )
                },
                actions = {
                    // Admin management lives on the admin home; the grid top
                    // bar keeps only Add device (admin) / login (visitors).
                    if (state.isAdmin) {
                        IconButton(onClick = { showAddDevice = true }) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_device))
                        }
                    } else {
                        IconButton(onClick = { showLogin = true }) {
                            Icon(Icons.Filled.Login, contentDescription = stringResource(R.string.login))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            ClassroomGridContent(
                state = state,
                onDelete = { pendingDeleteSensor = it },
                onAssign = { pendingAssignSensor = it },
                onAssignTeacher = { pendingTeacherSensor = it },
                onEdit = { pendingEditSensor = it },
            )
        }
    }

    if (showLogin) {
        LoginDialog(
            onDismiss = { showLogin = false },
            onLogin = { email, password, onResult ->
                viewModel.login(email, password, onResult)
            },
            onSuccess = { showLogin = false },
        )
    }
}

private enum class AdminTab { CLASSROOMS, MEDIA, PARALLELS, TEACHERS, SESSION }

// NavigationBarItem is internal in material3 1.5's Kotlin metadata, so the
// tab item is built manually: pill indicator + icon + label, M3-style.
@Composable
private fun androidx.compose.foundation.layout.RowScope.AdminTabItem(
    tab: AdminTab,
    current: AdminTab,
    icon: ImageVector,
    label: String,
    onSelect: (AdminTab) -> Unit,
) {
    val selected = current == tab
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = ripple(bounded = false),
            ) { onSelect(tab) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                )
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Text(
            text = label,
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** Waiting banner + sensor grid, shared by the visitor screen and the admin Classrooms tab. */
@Composable
fun ClassroomGridContent(
    state: UiState,
    onDelete: (Sensor) -> Unit,
    onAssign: (Sensor) -> Unit,
    onAssignTeacher: (Sensor) -> Unit,
    onEdit: (Sensor) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!state.isConnected && !state.isLoading) {
            Text(
                text = stringResource(R.string.waiting_connection),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 170.dp),
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.sensors, key = { it.id }) { sensor ->
                        SensorCard(
                            sensor = sensor,
                            showDelete = state.isAdmin,
                            onDelete = { onDelete(sensor) },
                            onAssign = { onAssign(sensor) },
                            onAssignTeacher = { onAssignTeacher(sensor) },
                            onEdit = { onEdit(sensor) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun sensorStatusText(status: SensorStatus): String = stringResource(
    when (status) {
        SensorStatus.OCCUPIED -> R.string.status_occupied
        SensorStatus.FREE -> R.string.status_free
        SensorStatus.DISCONNECTED -> R.string.status_disconnected
    },
)

@Composable
fun SensorCard(
    sensor: Sensor,
    showDelete: Boolean,
    onDelete: () -> Unit,
    onAssign: () -> Unit = {},
    onAssignTeacher: () -> Unit = {},
    onEdit: () -> Unit = {},
) {
    val colors = statusCardColors(sensor.status, androidx.compose.foundation.isSystemInDarkTheme())
    val statusText = sensorStatusText(sensor.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
        // Taller than square-ish so a two-line name plus pill, metadata and
        // admin icons still fit without clipping.
        modifier = Modifier.aspectRatio(0.75f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
        ) {
            Text(
                text = sensor.name,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                // Tapping the name itself opens the rename dialog (admin only).
                modifier = if (showDelete) {
                    Modifier.clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { onEdit() }
                } else {
                    Modifier
                },
            )
            Surface(
                shape = CircleShape,
                color = colors.content.copy(alpha = 0.18f),
                contentColor = colors.content,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors.content),
                    )
                    Text(
                        text = statusText,
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            val metadata = listOfNotNull(sensor.assignmentLabel, sensor.teacherLabel).joinToString(" · ")
            if (metadata.isNotEmpty()) {
                Text(
                    text = metadata,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.content.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (showDelete) {
                Row {
                    IconButton(onClick = onAssign) {
                        Icon(Icons.Filled.School, contentDescription = stringResource(R.string.assign_parallel))
                    }
                    IconButton(onClick = onAssignTeacher) {
                        Icon(Icons.Filled.Person, contentDescription = stringResource(R.string.assign_teacher))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_device))
                    }
                }
            }
        }
    }
}

@Composable
fun EditClassroomDialog(
    sensor: Sensor,
    onDismiss: () -> Unit,
    onSave: (String, (String?) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(sensor.name) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val errorLabel = stringResource(R.string.error_label)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_classroom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    // linkDevice caps names at 60 chars; stop typing there.
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text(stringResource(R.string.classroom_name_label)) },
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                onClick = {
                    busy = true
                    onSave(name.trim()) { errorMessage ->
                        busy = false
                        error = errorMessage?.let { "$errorLabel: $it" }
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun LoginDialog(
    onDismiss: () -> Unit,
    onLogin: (String, String, (LoginResult, String?) -> Unit) -> Unit,
    onSuccess: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val notAdminText = stringResource(R.string.not_admin)
    val errorLabel = stringResource(R.string.error_label)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.admin_login_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.email_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    onLogin(email.trim(), password) { result, message ->
                        busy = false
                        when (result) {
                            LoginResult.SUCCESS -> onSuccess()
                            LoginResult.NOT_ADMIN -> error = notAdminText
                            LoginResult.ERROR -> error = "$errorLabel: ${message ?: ""}"
                        }
                    }
                },
            ) { Text(stringResource(R.string.login)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun AddDeviceDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, (String?) -> Unit) -> Unit,
) {
    var mac by remember { mutableStateOf(TextFieldValue("")) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val errorLabel = stringResource(R.string.error_label)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_device_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.device_name_label)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = mac,
                    onValueChange = { newValue ->
                        // Reformat, then restore the cursor after the same
                        // number of hex digits so inserted colons never
                        // strand it mid-pair and scramble typed digits.
                        val formatted = formatMacInput(newValue.text)
                        val digitsBefore = newValue.text.take(newValue.selection.start)
                            .count { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }
                        mac = TextFieldValue(formatted, TextRange(cursorAfterDigits(formatted, digitsBefore)))
                    },
                    label = { Text(stringResource(R.string.device_mac_label)) },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                )
                if (mac.text.isNotEmpty() && !isValidMac(mac.text)) {
                    Text(
                        text = stringResource(R.string.invalid_mac),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank() && isValidMac(mac.text),
                onClick = {
                    busy = true
                    onAdd(mac.text, name) { errorMessage ->
                        busy = false
                        error = errorMessage?.let { "$errorLabel: $it" }
                    }
                },
            ) { Text(stringResource(R.string.register)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private fun decodeSampledBytes(bytes: ByteArray, reqSize: Int = 256): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > reqSize || bounds.outHeight / sample > reqSize) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

@Composable
private fun MediaThumbnail(
    id: String,
    path: String,
    name: String,
    contentType: String?,
    repository: MediaRepository,
) {
    val isVideo = contentType?.startsWith("video/") == true ||
        ec.edu.unesum.lumbre.data.isVideoName(name)
    var bitmap by remember(id) { mutableStateOf<Bitmap?>(null) }
    if (!isVideo) {
        LaunchedEffect(id) {
            bitmap = try {
                decodeSampledBytes(repository.downloadBytes(path, 4_000_000L))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.ImageIcon,
                contentDescription = null,
            )
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / 1048576.0)
}

/** Admin-only media management: lists what the TV has, uploads and deletes files. */
@Composable
fun MediaManagerScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) { MediaRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<MediaManifestEntry>>(emptyList()) }
    var background by remember { mutableStateOf<BackgroundEntry?>(null) }
    var pendingDeleteBackground by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf<String?>(null) }
    var uploadFraction by remember { mutableFloatStateOf(-1f) }
    var pendingDelete by remember { mutableStateOf<MediaManifestEntry?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val errorLabel = stringResource(R.string.error_label)

    LaunchedEffect(Unit) {
        try {
            repository.observeManifest().collect { entries = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }
    LaunchedEffect(Unit) {
        try {
            repository.observeBackground().collect { background = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }

    suspend fun uploadOne(uri: android.net.Uri, asBackground: Boolean = false) {
        var name = uri.lastPathSegment ?: "media"
        var size = 0L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                name = cursor.getString(0) ?: name
                size = cursor.getLong(1)
            }
        }
        progressText = name
        uploadFraction = 0f
        try {
            val onProgress: (Long, Long) -> Unit = { transferred, total ->
                uploadFraction = if (total > 0) transferred.toFloat() / total else -1f
                progressText = if (total > 0) "$name (${transferred * 100 / total}%)" else name
            }
            val type = context.contentResolver.getType(uri)
            if (asBackground) {
                repository.uploadBackground(uri, name, size, type, onProgress)
            } else {
                repository.uploadMedia(uri, name, size, type, onProgress)
            }
            errorText = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = "$errorLabel: ${e.message ?: ""}"
        } finally {
            progressText = null
            uploadFraction = -1f
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                for (uri in uris) uploadOne(uri)
            }
        }
    }

    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { uploadOne(uri, asBackground = true) }
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.manage_media_title),
            style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.tv_background_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                val bg = background
                if (bg == null) {
                    Text(
                        text = stringResource(R.string.no_background_set),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MediaThumbnail(
                            id = bg.path,
                            path = bg.path,
                            name = bg.name,
                            contentType = bg.contentType,
                            repository = repository,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bg.name, maxLines = 2)
                            val typeLabel = bg.contentType?.substringAfter('/')
                                ?: bg.name.substringAfterLast('.', "").uppercase()
                            Text(
                                text = "${formatSize(bg.size)} • $typeLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.background_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { backgroundPicker.launch(arrayOf("image/*")) },
                        enabled = progressText == null,
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.upload_background))
                    }
                    if (bg != null) {
                        TextButton(
                            onClick = { pendingDeleteBackground = true },
                            enabled = progressText == null,
                        ) {
                            Text(stringResource(R.string.remove_background))
                        }
                    }
                }
            }
        }
        Button(
            onClick = { picker.launch(arrayOf("image/*", "video/*")) },
            enabled = progressText == null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Upload, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.upload_media))
        }
        progressText?.let {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(it)
                if (uploadFraction >= 0f) {
                    LinearProgressIndicator(
                        progress = { uploadFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        errorText?.let { Text(it) }
        if (entries.isEmpty() && progressText == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(72.dp),
                    )
                    Text(
                        text = stringResource(R.string.no_media),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        LazyColumn {
            items(entries, key = { it.id }) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MediaThumbnail(
                            id = entry.id,
                            path = entry.path,
                            name = entry.name,
                            contentType = entry.contentType,
                            repository = repository,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, maxLines = 2)
                            val typeLabel = entry.contentType?.substringAfter('/')
                                ?: entry.name.substringAfterLast('.', "").uppercase()
                            Text(
                                text = "${formatSize(entry.size)} • $typeLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            enabled = progressText == null,
                            onClick = { pendingDelete = entry },
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_device))
                        }
                    }
                }
            }
        }
        pendingDelete?.let { entry ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text(stringResource(R.string.delete_media_title)) },
                text = { Text(stringResource(R.string.delete_media_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingDelete = null
                            scope.launch {
                                progressText = entry.name
                                try {
                                    repository.deleteMedia(entry)
                                    errorText = null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorText = "$errorLabel: ${e.message ?: ""}"
                                } finally {
                                    progressText = null
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.delete_device))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
        if (pendingDeleteBackground) {
            val bg = background
            AlertDialog(
                onDismissRequest = { pendingDeleteBackground = false },
                title = { Text(stringResource(R.string.remove_background)) },
                text = { Text(stringResource(R.string.delete_background_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingDeleteBackground = false
                            if (bg != null) {
                                scope.launch {
                                    progressText = bg.name
                                    try {
                                        repository.deleteBackground(bg)
                                        errorText = null
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        errorText = "$errorLabel: ${e.message ?: ""}"
                                    } finally {
                                        progressText = null
                                    }
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.delete_device))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteBackground = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
    }
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> String?,
) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(label) },
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                onClick = {
                    scope.launch {
                        busy = true
                        error = try {
                            onConfirm(name.trim())
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            e.message
                        }
                        busy = false
                        if (error == null) onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Admin-only catalog: grades ordered, parallels ordered inside each grade. */
@Composable
fun ParallelsManagerScreen() {
    val repository = remember { ParalelosRepository() }
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<ec.edu.unesum.lumbre.model.GradeGroup>>(emptyList()) }
    var assignments by remember { mutableStateOf<Map<String, SensorAssignment>>(emptyMap()) }
    var activeSensorIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val activeAssignments = remember(assignments, activeSensorIds) {
        assignments.filterKeys { it in activeSensorIds }
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showAddGrade by remember { mutableStateOf(false) }
    var addParallelGradeId by remember { mutableStateOf<String?>(null) }
    val gradeInUseText = stringResource(R.string.grade_in_use)
    val parallelInUseText = stringResource(R.string.parallel_in_use)

    LaunchedEffect(Unit) {
        try {
            coroutineScope {
                launch { repository.observeCatalog().collect { catalog = it } }
                launch {
                    SensorRepository().observeRaw().collect { raw ->
                        activeSensorIds = raw.sensors.filterValues { !it.blocked }.keys
                    }
                }
                repository.observeAssignments().collect { assignments = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.manage_parallels_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Button(
                onClick = { showAddGrade = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_grade))
            }
            errorText?.let { Text(it) }
            if (catalog.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(72.dp),
                        )
                        Text(
                            text = stringResource(R.string.no_parallels_yet),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(catalog, key = { it.id }) { grade ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = grade.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { addParallelGradeId = grade.id }) {
                                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_parallel))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (isGradeInUse(activeAssignments, grade.id)) {
                                                errorText = gradeInUseText
                                            } else {
                                                scope.launch {
                                                    try {
                                                        repository.deleteGrade(grade.id)
                                                        errorText = null
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: Exception) {
                                                        errorText = e.message
                                                    }
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_grade))
                                    }
                                }
                                grade.paralelos.forEach { parallel ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(parallel.name, modifier = Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                if (isParallelInUse(activeAssignments, grade.id, parallel.id)) {
                                                    errorText = parallelInUseText
                                                } else {
                                                    scope.launch {
                                                        try {
                                                            repository.deleteParallel(grade.id, parallel.id)
                                                            errorText = null
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            errorText = e.message
                                                        }
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_parallel))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddGrade) {
        NameInputDialog(
            title = stringResource(R.string.add_grade),
            label = stringResource(R.string.grade_name_label),
            onDismiss = { showAddGrade = false },
            onConfirm = { name ->
                repository.addGrade(name)
                errorText = null
                null
            },
        )
    }
    addParallelGradeId?.let { gradeId ->
        NameInputDialog(
            title = stringResource(R.string.add_parallel),
            label = stringResource(R.string.parallel_name_label),
            onDismiss = { addParallelGradeId = null },
            onConfirm = { name ->
                repository.addParallel(gradeId, name)
                errorText = null
                null
            },
        )
    }
}

/** Admin dialog to set (or clear) the grade+parallel currently using a lab. */
@Composable
fun AssignParaleloDialog(sensor: Sensor, onDismiss: () -> Unit) {
    val repository = remember { ParalelosRepository() }
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<ec.edu.unesum.lumbre.model.GradeGroup>>(emptyList()) }
    var assignments by remember { mutableStateOf<Map<String, SensorAssignment>>(emptyMap()) }
    var selectedGradeId by remember { mutableStateOf<String?>(null) }
    var selectedParallelId by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            coroutineScope {
                launch { repository.observeCatalog().collect { catalog = it } }
                repository.observeAssignments().collect { assignments = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }

    val current = assignments[sensor.id]
    val selectedGrade = catalog.find { it.id == selectedGradeId }
    val selectedParallel = selectedGrade?.paralelos?.find { it.id == selectedParallelId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sensor.name) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (catalog.isEmpty()) {
                    Text(stringResource(R.string.no_parallels_yet))
                }
                catalog.forEach { grade ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedGradeId == grade.id,
                            onClick = {
                                selectedGradeId = grade.id
                                selectedParallelId = null
                            },
                        )
                        Text(grade.name)
                    }
                    if (selectedGradeId == grade.id) {
                        grade.paralelos.forEach { parallel ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 24.dp),
                            ) {
                                RadioButton(
                                    selected = selectedParallelId == parallel.id,
                                    onClick = { selectedParallelId = parallel.id },
                                )
                                Text(parallel.name)
                            }
                        }
                    }
                }
                current?.let {
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    repository.clearAssignment(sensor.id)
                                    onDismiss()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorText = e.message
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.clear_assignment))
                    }
                }
                errorText?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedGrade != null && selectedParallel != null,
                onClick = {
                    val grade = selectedGrade ?: return@TextButton
                    val parallel = selectedParallel ?: return@TextButton
                    scope.launch {
                        try {
                            repository.setAssignment(
                                sensor.id,
                                SensorAssignment(grade.id, grade.name, parallel.id, parallel.name),
                            )
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            errorText = e.message
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun TeacherInputDialog(
    onDismiss: () -> Unit,
    onConfirm: suspend (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_teacher)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.teacher_name_label)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text(stringResource(R.string.teacher_subject_label)) },
                    singleLine = true,
                )
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank() && subject.isNotBlank(),
                onClick = {
                    scope.launch {
                        busy = true
                        error = try {
                            onConfirm(name.trim(), subject.trim())
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            e.message
                        }
                        busy = false
                        if (error == null) onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Admin-only teacher catalog: add/remove teachers (blocked while assigned). */
@Composable
fun TeachersManagerScreen() {
    val repository = remember { DocentesRepository() }
    val scope = rememberCoroutineScope()
    var teachers by remember { mutableStateOf<List<ec.edu.unesum.lumbre.model.Teacher>>(emptyList()) }
    var assignments by remember { mutableStateOf<Map<String, TeacherAssignment>>(emptyMap()) }
    var activeSensorIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val activeAssignments = remember(assignments, activeSensorIds) {
        assignments.filterKeys { it in activeSensorIds }
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showAddTeacher by remember { mutableStateOf(false) }
    var addSubjectTeacherId by remember { mutableStateOf<String?>(null) }
    val teacherInUseText = stringResource(R.string.teacher_in_use)
    val subjectInUseText = stringResource(R.string.subject_in_use)

    LaunchedEffect(Unit) {
        try {
            coroutineScope {
                launch { repository.observeTeachers().collect { teachers = it } }
                launch {
                    SensorRepository().observeRaw().collect { raw ->
                        activeSensorIds = raw.sensors.filterValues { !it.blocked }.keys
                    }
                }
                repository.observeTeacherAssignments().collect { assignments = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.manage_teachers_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Button(
                onClick = { showAddTeacher = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_teacher))
            }
            errorText?.let { Text(it) }
            if (teachers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(72.dp),
                        )
                        Text(
                            text = stringResource(R.string.no_teachers_yet),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(teachers, key = { it.id }) { teacher ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = teacher.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { addSubjectTeacherId = teacher.id }) {
                                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_subject))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (isTeacherInUse(activeAssignments, teacher.id)) {
                                                errorText = teacherInUseText
                                            } else {
                                                scope.launch {
                                                    try {
                                                        repository.deleteTeacher(teacher.id)
                                                        errorText = null
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: Exception) {
                                                        errorText = e.message
                                                    }
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_teacher))
                                    }
                                }
                                if (teacher.subjects.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.no_subjects_yet),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                teacher.subjects.forEach { subject ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(subject.name, modifier = Modifier.weight(1f).padding(start = 8.dp))
                                        IconButton(
                                            onClick = {
                                                if (isSubjectInUse(activeAssignments, teacher.id, subject.id)) {
                                                    errorText = subjectInUseText
                                                } else {
                                                    scope.launch {
                                                        try {
                                                            repository.deleteTeacherSubject(teacher.id, subject.id)
                                                            errorText = null
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            errorText = e.message
                                                        }
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_subject))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTeacher) {
        TeacherInputDialog(
            onDismiss = { showAddTeacher = false },
            onConfirm = { name, subject ->
                repository.addTeacher(name, subject)
                errorText = null
            },
        )
    }
    addSubjectTeacherId?.let { teacherId ->
        NameInputDialog(
            title = stringResource(R.string.add_subject),
            label = stringResource(R.string.subject_name_label),
            onDismiss = { addSubjectTeacherId = null },
            onConfirm = { name ->
                repository.addTeacherSubject(teacherId, name)
                errorText = null
                null
            },
        )
    }
}

/** Admin dialog to set (or clear) the teacher currently using a lab. */
@Composable
fun AssignTeacherDialog(sensor: Sensor, onDismiss: () -> Unit) {
    val repository = remember { DocentesRepository() }
    val scope = rememberCoroutineScope()
    var teachers by remember { mutableStateOf<List<ec.edu.unesum.lumbre.model.Teacher>>(emptyList()) }
    var assignments by remember { mutableStateOf<Map<String, TeacherAssignment>>(emptyMap()) }
    var selectedTeacherId by remember { mutableStateOf<String?>(null) }
    var selectedSubjectId by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            coroutineScope {
                launch { repository.observeTeachers().collect { teachers = it } }
                repository.observeTeacherAssignments().collect { assignments = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = e.message
        }
    }

    val current = assignments[sensor.id]
    val selected = teachers.find { it.id == selectedTeacherId }
    val selectedSubject = selected?.subjects?.find { it.id == selectedSubjectId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sensor.name) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (teachers.isEmpty()) {
                    Text(stringResource(R.string.no_teachers_yet))
                }
                teachers.forEach { teacher ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedTeacherId == teacher.id,
                            onClick = {
                                selectedTeacherId = teacher.id
                                selectedSubjectId = null
                            },
                        )
                        Text(teacher.name)
                    }
                    if (selectedTeacherId == teacher.id) {
                        if (teacher.subjects.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_subjects_yet),
                                modifier = Modifier.padding(start = 24.dp),
                            )
                        }
                        teacher.subjects.forEach { subject ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 24.dp),
                            ) {
                                RadioButton(
                                    selected = selectedSubjectId == subject.id,
                                    onClick = { selectedSubjectId = subject.id },
                                )
                                Text(subject.name)
                            }
                        }
                    }
                }
                current?.let {
                    TextButton(
                        onClick = {
                            scope.launch {
                                try {
                                    repository.clearTeacherAssignment(sensor.id)
                                    onDismiss()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorText = e.message
                                }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.clear_teacher))
                    }
                }
                errorText?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected != null && selectedSubject != null,
                onClick = {
                    val teacher = selected ?: return@TextButton
                    val subject = selectedSubject ?: return@TextButton
                    scope.launch {
                        try {
                            repository.setTeacherAssignment(
                                sensor.id,
                                TeacherAssignment(teacher.id, teacher.name, subject.name, subject.id),
                            )
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            errorText = e.message
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Admin home tab: session summary and the only logout affordance. */
@Composable
fun AdminHomeScreen(
    email: String?,
    onLogout: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.manage_admin_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.weight(1f))
            email?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.logout))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SensorCardPreview() {
    LumbreTheme {
        SensorCard(
            sensor = Sensor(id = "device_AA:BB:CC:DD:EE:FF", name = "Room 1", status = SensorStatus.FREE),
            showDelete = false,
            onDelete = {},
        )
    }
}
