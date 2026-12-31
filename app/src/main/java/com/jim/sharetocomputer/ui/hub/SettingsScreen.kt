package com.jim.sharetocomputer.ui.hub

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jim.sharetocomputer.Application
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.data.AppPreferences
import com.jim.sharetocomputer.ext.getAppVersionCode
import com.jim.sharetocomputer.ext.getAppVersionName
import com.jim.sharetocomputer.ext.getIp
import com.jim.sharetocomputer.ext.isOnWifi
import com.jim.sharetocomputer.logging.MyLog
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val appPreferences: AppPreferences = koinInject()
    val customPort by appPreferences.customPort.collectAsStateWithLifecycle()
    var showPortDialog by rememberSaveable { mutableStateOf(false) }

    val portSubtitle = if (customPort == 0) {
        "Automatic (8080–8100)"
    } else {
        "Port $customPort (falls back if busy)"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCardItem(
                icon = Icons.Rounded.Router,
                title = "Server Port",
                subtitle = portSubtitle,
                onClick = { showPortDialog = true }
            )
            SettingsCardItem(
                icon = Icons.Rounded.Download,
                title = "Download log",
                subtitle = "Copy mylog.log to your Downloads folder",
                onClick = { downloadLogFile(context) }
            )
            SettingsCardItem(
                icon = Icons.Rounded.BugReport,
                title = "Send feedback on GitHub",
                subtitle = "Open an issue to report bugs or suggest features",
                onClick = { openGitHubIssues(context) }
            )
            SettingsCardItem(
                icon = Icons.Rounded.Info,
                title = "About",
                subtitle = "Version info, source code, and license",
                onClick = onOpenAbout
            )
        }
    }

    if (showPortDialog) {
        ServerPortDialog(
            currentPort = customPort,
            onDismiss = { showPortDialog = false },
            onSave = { port ->
                appPreferences.setCustomPort(port)
                showPortDialog = false
            }
        )
    }
}

@Composable
private fun ServerPortDialog(
    currentPort: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var useCustom by rememberSaveable(currentPort) { mutableStateOf(currentPort != 0) }
    var portInput by rememberSaveable(currentPort) {
        mutableStateOf(if (currentPort in 1024..65535) currentPort.toString() else "8080")
    }

    val parsedPort = portInput.toIntOrNull()
    val isCustomPortValid = parsedPort != null && parsedPort in 1024..65535
    val canSave = !useCustom || isCustomPortValid

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Server Port",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { useCustom = false }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = !useCustom,
                        onClick = { useCustom = false }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Automatic (8080–8100)",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { useCustom = true }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = useCustom,
                        onClick = { useCustom = true }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Custom port",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                if (useCustom) {
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { input ->
                            portInput = input.filter { it.isDigit() }.take(5)
                        },
                        label = { Text("Port (1024–65535)") },
                        singleLine = true,
                        isError = !isCustomPortValid,
                        supportingText = {
                            if (!isCustomPortValid) {
                                Text("Enter a port between 1024 and 65535")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "If the chosen port is busy, an available port will be used automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(if (useCustom && parsedPort != null) parsedPort else 0) },
                enabled = canSave,
                shape = CircleShape
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SettingsCardItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun downloadLogFile(context: Context) {
    val source = File(MyLog.logFilePath())
    if (!source.exists()) {
        Toast.makeText(context, "Log file not found", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, MyLog.LOG_FILE)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to create MediaStore entry")
        resolver.openOutputStream(uri)?.use { output ->
            FileInputStream(source).use { input ->
                input.copyTo(output)
            }
        } ?: throw IOException("Failed to open output stream")
        Toast.makeText(context, R.string.info_download_log_complete, Toast.LENGTH_SHORT).show()
    } catch (e: IOException) {
        MyLog.w("Fail copying log", e)
        Toast.makeText(context, "Unable to save log file", Toast.LENGTH_SHORT).show()
    }
}

private fun openGitHubIssues(context: Context) {
    val intent = Intent(
        Intent.ACTION_VIEW,
        "https://github.com/jimmod/ShareToComputer/issues/new".toUri()
    )
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        MyLog.w("No browser application found", e)
        Toast.makeText(context, R.string.error_fail_send_feedback, Toast.LENGTH_SHORT).show()
    }
}

private fun sendFeedbackEmail(context: Context) {
    try {
        val logFile = File(MyLog.logFilePath())
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(Application.EMAIL_ADDRESS))
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.feedback_mail_title))
            putExtra(Intent.EXTRA_TEXT, buildDeviceInfo(context))
            if (logFile.exists()) {
                val logFileUri = FileProvider.getUriForFile(
                    context,
                    "com.jim.sharetocomputer.provider",
                    logFile
                )
                putExtra(Intent.EXTRA_STREAM, logFileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            MyLog.w("No mail application found")
            Toast.makeText(context, R.string.error_fail_send_feedback, Toast.LENGTH_SHORT).show()
        }
    } catch (e: Exception) {
        MyLog.w("Fail sending feedback", e)
        Toast.makeText(context, R.string.error_fail_send_feedback, Toast.LENGTH_SHORT).show()
    }
}

private fun buildDeviceInfo(context: Context): String {
    return buildString {
        append(context.getString(R.string.feedback_email_body))
        append("\n\n--------------------\n")
        append("Version: ${context.getAppVersionName()}(${context.getAppVersionCode()})\n")
        append("Phone: ${Build.BRAND}|${Build.MODEL}|${Build.BOARD}|${Build.DEVICE}\n")
        append("Wifi: ${context.isOnWifi()}|${context.getIp()}\n")
    }
}
