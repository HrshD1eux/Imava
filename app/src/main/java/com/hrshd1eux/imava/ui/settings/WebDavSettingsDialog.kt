package com.hrshd1eux.imava.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.sync.webdav.UntrustedCertificateException
import com.hrshd1eux.imava.data.sync.webdav.WebDavClient
import com.hrshd1eux.imava.data.sync.webdav.WebDavConfig
import com.hrshd1eux.imava.data.sync.webdav.WebDavConfigManager
import com.hrshd1eux.imava.data.sync.webdav.WebDavSyncManager
import kotlinx.coroutines.launch
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WebDavSettingsDialog(
    allItems: List<MediaItem>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(WebDavConfigManager.loadConfig(context)) }
    var passwordVisible by remember { mutableStateOf(false) }

    var testStatusMessage by remember { mutableStateOf<String?>(null) }
    var isTestingConnection by remember { mutableStateOf(false) }
    var isTestSuccessful by remember { mutableStateOf<Boolean?>(null) }
    var pendingUntrustedCert by remember { mutableStateOf<UntrustedCertificateException?>(null) }

    fun extractHostSafe(url: String): String {
        return try {
            URI(url.trim()).host.orEmpty().lowercase(Locale.ROOT)
        } catch (_: Exception) {
            ""
        }
    }

    fun runConnectionTest(targetConfig: WebDavConfig) {
        isTestingConnection = true
        testStatusMessage = null
        isTestSuccessful = null
        scope.launch {
            val result = WebDavClient.testConnection(targetConfig, context)
            isTestingConnection = false
            if (result.isSuccess) {
                isTestSuccessful = true
                testStatusMessage = result.getOrNull() ?: context.getString(R.string.webdav_connected_ok)
            } else {
                val err = result.exceptionOrNull()
                val untrusted = WebDavClient.findUntrustedCertificateException(err)
                if (untrusted != null) {
                    pendingUntrustedCert = untrusted
                    isTestSuccessful = false
                    testStatusMessage = context.getString(R.string.webdav_cert_untrusted_msg)
                } else {
                    isTestSuccessful = false
                    testStatusMessage = err?.message ?: context.getString(R.string.webdav_conn_failed)
                }
            }
        }
    }

    val isSyncing by WebDavSyncManager.isSyncing.collectAsState()
    val syncStatusText by WebDavSyncManager.syncStatus.collectAsState()
    val syncFraction by WebDavSyncManager.syncProgressFraction.collectAsState()

    AlertDialog(
        onDismissRequest = {
            if (!isSyncing) onDismiss()
        },
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_nas_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss, enabled = !isSyncing, modifier = Modifier.size(28.dp)) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.webdav_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Server URL
                OutlinedTextField(
                    value = config.serverUrl,
                    onValueChange = {
                        val hostChanged = extractHostSafe(it) != extractHostSafe(config.serverUrl)
                        config = config.copy(
                            serverUrl = it,
                            trustedCertSha256 = if (hostChanged) "" else config.trustedCertSha256
                        )
                        testStatusMessage = null
                        isTestSuccessful = null
                    },
                    label = { Text(stringResource(R.string.webdav_server_url)) },
                    placeholder = { Text("http://192.168.1.100:8080/webdav") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Username
                OutlinedTextField(
                    value = config.username,
                    onValueChange = {
                        config = config.copy(username = it)
                        testStatusMessage = null
                        isTestSuccessful = null
                    },
                    label = { Text(stringResource(R.string.webdav_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Password
                OutlinedTextField(
                    value = config.password,
                    onValueChange = {
                        config = config.copy(password = it)
                        testStatusMessage = null
                        isTestSuccessful = null
                    },
                    label = { Text(stringResource(R.string.webdav_password_token)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (passwordVisible) stringResource(R.string.action_hide_password) else stringResource(R.string.action_show_password)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Remote directory
                OutlinedTextField(
                    value = config.remoteDirectory,
                    onValueChange = { config = config.copy(remoteDirectory = it) },
                    label = { Text(stringResource(R.string.webdav_remote_folder)) },
                    placeholder = { Text("Imava_Backup") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Test Connection Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { runConnectionTest(config) },
                        enabled = config.isConfigured && !isTestingConnection
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.webdav_testing))
                        } else {
                            Icon(imageVector = Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.webdav_test_conn))
                        }
                    }
                }

                if (config.trustedCertSha256.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.webdav_trusted_cert_fmt, config.trustedCertSha256.take(23)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val updated = config.copy(trustedCertSha256 = "")
                                config = updated
                                WebDavConfigManager.saveConfig(context, updated)
                            }
                        ) {
                            Text(stringResource(R.string.webdav_cert_reset))
                        }
                    }
                }

                val isRemoteCleartextUrl = config.serverUrl.trim().startsWith("http://", ignoreCase = true) &&
                    !WebDavClient.isPrivateOrLocalUrl(config.serverUrl)
                if (isRemoteCleartextUrl || config.allowCleartextHttp) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.webdav_allow_cleartext_http),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.webdav_allow_cleartext_http_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.allowCleartextHttp,
                            onCheckedChange = { config = config.copy(allowCleartextHttp = it) }
                        )
                    }
                }

                if (testStatusMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isTestSuccessful == true) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isTestSuccessful == true) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                contentDescription = null,
                                tint = if (isTestSuccessful == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = testStatusMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isTestSuccessful == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // Sync Options
                Text(
                    text = stringResource(R.string.webdav_backup_rules),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))

                // Wi-Fi only
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.webdav_wifi_only), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.webdav_wifi_only_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = config.syncWifiOnly, onCheckedChange = { config = config.copy(syncWifiOnly = it) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                // While charging only
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.webdav_charging_only), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.webdav_charging_only_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = config.syncChargingOnly, onCheckedChange = { config = config.copy(syncChargingOnly = it) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Include videos
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.webdav_include_videos), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.webdav_include_videos_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = config.includeVideos, onCheckedChange = { config = config.copy(includeVideos = it) })
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Daily auto backup
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.webdav_auto_daily), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.webdav_auto_daily_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = config.autoBackupEnabled,
                        onCheckedChange = {
                            config = config.copy(autoBackupEnabled = it)
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // Manual Backup & Live Progress Section
                Text(
                    text = stringResource(R.string.webdav_manual_backup),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))

                val currentLocale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
                var syncedIdsCount by remember { mutableStateOf(0) }
                androidx.compose.runtime.LaunchedEffect(isSyncing) {
                    syncedIdsCount = WebDavConfigManager.getSyncedIdsAsync(context).size
                }
                val displayStatus = if (config.lastBackupStatus.isBlank() || config.lastBackupStatus == "Never synced") {
                    stringResource(R.string.webdav_status_never_synced)
                } else {
                    config.lastBackupStatus
                }
                Text(
                    text = stringResource(R.string.webdav_status_tracked_fmt, displayStatus, syncedIdsCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (config.lastBackupTimestamp > 0L) {
                    val formattedTime = remember(config.lastBackupTimestamp, currentLocale) {
                        java.text.DateFormat.getDateTimeInstance(
                            java.text.DateFormat.MEDIUM,
                            java.text.DateFormat.SHORT,
                            currentLocale
                        ).format(Date(config.lastBackupTimestamp))
                    }
                    Text(
                        text = stringResource(R.string.webdav_last_sync_fmt, formattedTime),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (isSyncing) {
                    LinearProgressIndicator(
                        progress = { syncFraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                WebDavConfigManager.saveConfig(context, config)
                                WebDavSyncManager.startSync(
                                    context = context,
                                    scope = scope,
                                    allItems = allItems
                                )
                            },
                            enabled = config.isConfigured,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.webdav_back_up_now))
                        }

                        if (syncedIdsCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        WebDavConfigManager.clearSyncedIdsAsync(context)
                                        syncedIdsCount = 0
                                    }
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                }
                            ) {
                                Icon(imageVector = Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_reset), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.webdav_reset_history), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    WebDavConfigManager.saveConfig(context, config)
                    WebDavSyncManager.scheduleAutoBackup(context, config)
                    onDismiss()
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(stringResource(R.string.webdav_save_close))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSyncing
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )

    pendingUntrustedCert?.let { untrusted ->
        val hostLabel = extractHostSafe(config.serverUrl).ifBlank { config.serverUrl }
        AlertDialog(
            onDismissRequest = { pendingUntrustedCert = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.webdav_cert_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.webdav_cert_dialog_desc_fmt, hostLabel),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (untrusted.subject.isNotBlank()) {
                        Text(
                            text = untrusted.subject,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.webdav_cert_fingerprint_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    SelectionContainer {
                        Text(
                            text = untrusted.fingerprintSha256,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = config.copy(trustedCertSha256 = untrusted.fingerprintSha256)
                        config = updated
                        WebDavConfigManager.saveConfig(context, updated)
                        pendingUntrustedCert = null
                        runConnectionTest(updated)
                    }
                ) {
                    Text(stringResource(R.string.webdav_cert_trust_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUntrustedCert = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
