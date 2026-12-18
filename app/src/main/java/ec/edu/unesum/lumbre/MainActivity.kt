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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import ec.edu.unesum.lumbre.data.MediaEntry
import ec.edu.unesum.lumbre.data.MediaRepository
import ec.edu.unesum.lumbre.model.Sensor
import ec.edu.unesum.lumbre.model.SensorStatus
import ec.edu.unesum.lumbre.ui.LoginResult
import ec.edu.unesum.lumbre.ui.LumbreViewModel
import ec.edu.unesum.lumbre.ui.TvScreen
import ec.edu.unesum.lumbre.data.MediaManifestEntry
import ec.edu.unesum.lumbre.ui.theme.LumbreTheme
import kotlinx.coroutines.CancellationException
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

private val OccupiedColor = Color(0xFFE57373) // RED_400
private val FreeColor = Color(0xFF81C784) // GREEN_400
private val DisconnectedColor = Color(0xFFBDBDBD) // GREY_400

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
        LaunchedEffect(Unit) {
            try {
                mediaRepository.ensureAnonymousSignIn()
                mediaRepository.observeManifest().collect { manifest ->
                    mediaRepository.syncManifest(manifest)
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
        )
        return
    }
    var showLogin by remember { mutableStateOf(false) }
    var showAddDevice by remember { mutableStateOf(false) }
    var showMedia by remember { mutableStateOf(false) }
    // System back from Media returns to the classroom grid instead of exiting.
    BackHandler(enabled = showMedia && state.isAdmin) { showMedia = false }
    var showLogoutPrompt by remember { mutableStateOf(false) }
    // System back on the main screen while logged in as admin asks first.
    BackHandler(enabled = state.isAdmin && !showMedia) { showLogoutPrompt = true }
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

    if (showMedia && state.isAdmin) {
        MediaManagerScreen(onBack = { showMedia = false })
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.classroom_status_title)) },
                actions = {
                    if (state.isAdmin) {
                        IconButton(onClick = { showMedia = true }) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = stringResource(R.string.manage_media))
                        }
                        IconButton(onClick = { showAddDevice = true }) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_device))
                        }
                        IconButton(onClick = { viewModel.logout() }) {
                            Icon(Icons.Filled.Logout, contentDescription = stringResource(R.string.logout))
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!state.isConnected && !state.isLoading) {
                Text(
                    text = stringResource(R.string.waiting_connection),
                    textAlign = TextAlign.Center,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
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
                            onDelete = { viewModel.deleteDevice(sensor) },
                        )
                    }
                }
            }
            }
        }
    }

    if (showLogoutPrompt) {
        AlertDialog(
            onDismissRequest = { showLogoutPrompt = false },
            title = { Text(stringResource(R.string.logout_confirm_title)) },
            text = { Text(stringResource(R.string.logout_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutPrompt = false
                        showMedia = false
                        viewModel.logout()
                    },
                ) {
                    Text(stringResource(R.string.logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutPrompt = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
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
fun SensorCard(sensor: Sensor, showDelete: Boolean, onDelete: () -> Unit) {
    val background = when (sensor.status) {
        SensorStatus.OCCUPIED -> OccupiedColor
        SensorStatus.FREE -> FreeColor
        SensorStatus.DISCONNECTED -> DisconnectedColor
    }
    val statusText = sensorStatusText(sensor.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = background),
        modifier = Modifier.aspectRatio(1.2f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text(
                text = "${sensor.name}: $statusText",
                textAlign = TextAlign.Center,
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
            )
            if (showDelete) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_device))
                }
            }
        }
    }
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
    var mac by remember { mutableStateOf("") }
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
                    value = mac,
                    onValueChange = { mac = it },
                    label = { Text(stringResource(R.string.device_mac_label)) },
                    placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.device_name_label)) },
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
                    onAdd(mac, name) { errorMessage ->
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
private fun MediaThumbnail(entry: MediaManifestEntry, repository: MediaRepository) {
    val isVideo = entry.contentType?.startsWith("video/") == true ||
        ec.edu.unesum.lumbre.data.isVideoName(entry.name)
    var bitmap by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    if (!isVideo) {
        LaunchedEffect(entry.id) {
            bitmap = try {
                decodeSampledBytes(repository.downloadBytes(entry.path, 4_000_000L))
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
fun MediaManagerScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember(context) { MediaRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<MediaManifestEntry>>(emptyList()) }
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

    suspend fun uploadOne(uri: android.net.Uri) {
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
            repository.uploadMedia(uri, name, size, context.contentResolver.getType(uri)) { transferred, total ->
                uploadFraction = if (total > 0) transferred.toFloat() / total else -1f
                progressText = if (total > 0) "$name (${transferred * 100 / total}%)" else name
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                text = stringResource(R.string.manage_media_title),
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
            )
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
                        MediaThumbnail(entry, repository)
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
