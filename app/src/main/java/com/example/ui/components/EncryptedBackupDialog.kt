package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.AppCopy
import com.example.ui.BackupUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EncryptedBackupDialog(
    backupState: BackupUiState,
    copy: AppCopy,
    initialRestoreTab: Boolean = false,
    peerNumberFilter: String? = null,
    peerDisplayName: String? = null,
    onDismiss: () -> Unit,
    onExportToUri: (uri: Uri, password: String, peerScope: String?) -> Unit,
    onInspectBackupUri: (uri: Uri) -> Unit,
    onRestoreFromUri: (uri: Uri, password: String) -> Unit
) {
    var isRestoreTab by rememberSaveable { mutableStateOf(initialRestoreTab) }
    var exportAllLogs by rememberSaveable { mutableStateOf(peerNumberFilter.isNullOrBlank()) }
    var exportPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var restorePassword by rememberSaveable { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }

    // Holds validated credentials across the SAF document picker round-trip
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingExportScope by remember { mutableStateOf<String?>(null) }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val pw = pendingExportPassword
        val scope = pendingExportScope
        pendingExportPassword = null
        pendingExportScope = null
        if (uri != null && !pw.isNullOrBlank()) {
            onExportToUri(uri, pw, scope)
            exportPassword = ""
            confirmPassword = ""
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectBackupUri(uri)
        }
    }

    val passwordsMatch = exportPassword.trim().length >= 6 && exportPassword == confirmPassword
    val visualTransformation = if (showPasswords) {
        VisualTransformation.None
    } else {
        PasswordVisualTransformation()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.EnhancedEncryption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = copy.backupSectionTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !isRestoreTab,
                        onClick = { isRestoreTab = false },
                        label = { Text(copy.backupExportAction) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_tab_export")
                    )
                    FilterChip(
                        selected = isRestoreTab,
                        onClick = { isRestoreTab = true },
                        label = { Text(copy.backupRestoreAction) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backup_tab_restore")
                    )
                }

                if (!isRestoreTab) {
                    if (!peerNumberFilter.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !exportAllLogs,
                                onClick = { exportAllLogs = false },
                                label = {
                                    Text(peerDisplayName ?: copy.backupScopePeer, maxLines = 1)
                                },
                                modifier = Modifier.testTag("backup_scope_peer")
                            )
                            FilterChip(
                                selected = exportAllLogs,
                                onClick = { exportAllLogs = true },
                                label = { Text(copy.backupScopeAll, maxLines = 1) },
                                modifier = Modifier.testTag("backup_scope_all")
                            )
                        }
                    }

                    Text(
                        text = copy.backupSectionSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text(copy.backupPasswordLabel) },
                        singleLine = true,
                        visualTransformation = visualTransformation,
                        trailingIcon = {
                            IconButton(onClick = { showPasswords = !showPasswords }) {
                                Icon(
                                    imageVector = if (showPasswords) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text(copy.backupConfirmPasswordLabel) },
                        singleLine = true,
                        visualTransformation = visualTransformation,
                        isError = confirmPassword.isNotEmpty() && exportPassword != confirmPassword,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_confirm_input")
                    )

                    Button(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                            val scope = if (exportAllLogs) null else peerNumberFilter
                            val prefix = if (scope.isNullOrBlank()) "simtalk-backup" else "simtalk-peer"
                            pendingExportPassword = exportPassword.trim()
                            pendingExportScope = scope
                            createDocumentLauncher.launch("$prefix-$stamp.stbak.json")
                        },
                        enabled = passwordsMatch && !backupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_save_button")
                    ) {
                        if (backupState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.SaveAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(copy.backupSaveFileButton)
                    }

                    backupState.lastExportSummary?.let { summary ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Encrypted Backup Saved",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = summary.fileName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                                )
                                Text(
                                    text = "${summary.messageCount} messages • ${summary.peerCount} peers • ${summary.byteSize} bytes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Key Fingerprint: ${summary.fingerprint}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            openDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !backupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_pick_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(copy.backupPickFileButton)
                    }

                    backupState.inspectedEnvelope?.let { env ->
                        val createdStr = remember(env.createdAt) {
                            SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                                .format(Date(env.createdAt))
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = backupState.inspectedFileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${env.cipher} • ${env.kdf} (${env.iterations} iter)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Created $createdStr • ${env.recordHintCount} encrypted messages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text(copy.backupPasswordLabel) },
                        singleLine = true,
                        visualTransformation = visualTransformation,
                        trailingIcon = {
                            IconButton(onClick = { showPasswords = !showPasswords }) {
                                Icon(
                                    imageVector = if (showPasswords) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_password_input")
                    )

                    Button(
                        onClick = {
                            val targetUri = backupState.inspectedUri ?: return@Button
                            onRestoreFromUri(targetUri, restorePassword.trim())
                            restorePassword = ""
                        },
                        enabled = backupState.inspectedUri != null &&
                            restorePassword.isNotBlank() &&
                            !backupState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_confirm_button")
                    ) {
                        if (backupState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(copy.backupDecryptRestoreButton)
                    }

                    backupState.lastRestoreSummary?.let { summary ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Backup Verified & Restored",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Imported ${summary.restoredMessages} new messages and ${summary.restoredPeers} peers (Scope: ${summary.scopeLabel}).",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                backupState.errorMessage?.let { err ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("backup_dialog_close_button")
            ) {
                Text("Close")
            }
        }
    )
}
