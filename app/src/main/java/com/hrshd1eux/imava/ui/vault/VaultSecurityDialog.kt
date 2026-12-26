package com.hrshd1eux.imava.ui.vault

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.hrshd1eux.imava.core.util.findActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import com.hrshd1eux.imava.core.util.HapticUtil
import com.hrshd1eux.imava.core.util.VaultBackupManager
import com.hrshd1eux.imava.data.database.GalleryDatabase
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.ui.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun VaultSecurityDialog(
    viewModel: MainViewModel? = null,
    onDismiss: () -> Unit,
    onVaultDeleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var lockType by remember { mutableStateOf(prefs.getString("vault_lock_type", "PIN") ?: "PIN") }
    var isBiometricEnabled by remember { mutableStateOf(prefs.getBoolean("vault_biometric_enabled", false)) }
    var isStealthMode by remember { mutableStateOf(prefs.getBoolean("vault_stealth_mode", false)) }
    var isVaultDisabled by remember { mutableStateOf(prefs.getBoolean("vault_disabled", false)) }
    val savedSecretTrigger = remember(prefs) { prefs.getString("vault_secret_trigger", "#vault") ?: "#vault" }
    var draftSecretTrigger by remember { mutableStateOf(savedSecretTrigger) }
    var committedSecretTrigger by remember { mutableStateOf(savedSecretTrigger) }
    val hasUnsavedStealthCode = isStealthMode && draftSecretTrigger.trim() != committedSecretTrigger.trim()
    var showUnsavedChangesDialog by remember { mutableStateOf(false) }

    var hasDecoyPin by remember { mutableStateOf(prefs.getString("vault_decoy_pin_hash", null) != null) }
    var showDecoyPinDialog by remember { mutableStateOf(false) }

    var showPinChangeDialog by remember { mutableStateOf(false) }
    var showPatternSetupDialog by remember { mutableStateOf(false) }
    var showDisableConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var isProcessingDelete by remember { mutableStateOf(false) }

    val handleDismiss = {
        if (!isProcessingDelete) {
            if (hasUnsavedStealthCode) {
                showUnsavedChangesDialog = true
            } else {
                onDismiss()
            }
        }
    }

    BackHandler(enabled = hasUnsavedStealthCode) {
        showUnsavedChangesDialog = true
    }

    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var pendingExportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var exportPassword by remember { mutableStateOf("") }

    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var isProcessingBackup by remember { mutableStateOf(false) }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingExportUri = uri
            showExportPasswordDialog = true
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestorePasswordDialog = true
        }
    }

    AlertDialog(
        onDismissRequest = handleDismiss,
        title = {
            Text(text = stringResource(R.string.vault_security_settings), style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                val isRooted = remember { com.hrshd1eux.imava.core.util.RootDetectionUtil.isDeviceRooted() }
                if (isRooted) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.vault_dlg_root_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.vault_dlg_protection_type),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            lockType = "PIN"
                            isVaultDisabled = false
                            prefs.edit().putString("vault_lock_type", "PIN").putBoolean("vault_disabled", false).apply()
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = lockType == "PIN" && !isVaultDisabled,
                        onClick = {
                            lockType = "PIN"
                            isVaultDisabled = false
                            prefs.edit().putString("vault_lock_type", "PIN").putBoolean("vault_disabled", false).apply()
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.vault_dlg_numeric_pin), style = MaterialTheme.typography.bodyMedium)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            lockType = "PATTERN"
                            isVaultDisabled = false
                            prefs.edit().putString("vault_lock_type", "PATTERN").putBoolean("vault_disabled", false).apply()
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = lockType == "PATTERN" && !isVaultDisabled,
                        onClick = {
                            lockType = "PATTERN"
                            isVaultDisabled = false
                            prefs.edit().putString("vault_lock_type", "PATTERN").putBoolean("vault_disabled", false).apply()
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.vault_dlg_pattern_3x3), style = MaterialTheme.typography.bodyMedium)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (lockType == "PATTERN") {
                                showPatternSetupDialog = true
                            } else {
                                showPinChangeDialog = true
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (lockType == "PATTERN") stringResource(R.string.vault_dlg_set_change_pattern) else stringResource(R.string.vault_dlg_change_pin),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.vault_dlg_set_change_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Rounded.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.vault_dlg_biometric_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.vault_dlg_biometric_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isBiometricEnabled,
                        onCheckedChange = { enabled ->
                            val activity = context.findActivity()
                            if (enabled && activity != null) {
                                com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = context.getString(R.string.vault_dlg_confirm_bio),
                                    subtitle = context.getString(R.string.vault_dlg_auth_fingerprint_enable),
                                    onSuccess = {
                                        isBiometricEnabled = true
                                        prefs.edit().putBoolean("vault_biometric_enabled", true).apply()
                                    },
                                    onError = { _ ->
                                        isBiometricEnabled = false
                                        prefs.edit().putBoolean("vault_biometric_enabled", false).apply()
                                    }
                                )
                            } else {
                                isBiometricEnabled = false
                                prefs.edit().putBoolean("vault_biometric_enabled", false).apply()
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                var autoLockTimeout by remember { mutableStateOf(prefs.getLong("vault_autolock_timeout", 0L)) }
                var showTimeoutDialog by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimeoutDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Rounded.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.vault_dlg_autolock_title), style = MaterialTheme.typography.titleMedium)
                        val timeoutLabel = when (autoLockTimeout) {
                            0L -> stringResource(R.string.vault_timeout_immediate)
                            30000L -> stringResource(R.string.vault_timeout_30s)
                            60000L -> stringResource(R.string.vault_timeout_1m)
                            300000L -> stringResource(R.string.vault_timeout_5m)
                            else -> stringResource(R.string.vault_timeout_never)
                        }
                        Text(
                            text = timeoutLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (showTimeoutDialog) {
                    AlertDialog(
                        onDismissRequest = { showTimeoutDialog = false },
                        title = { Text(stringResource(R.string.vault_dlg_autolock_title)) },
                        text = {
                            Column {
                                val options = listOf(
                                    0L to stringResource(R.string.vault_timeout_immediate),
                                    30000L to stringResource(R.string.vault_timeout_30s),
                                    60000L to stringResource(R.string.vault_timeout_1m),
                                    300000L to stringResource(R.string.vault_timeout_5m),
                                    -1L to stringResource(R.string.vault_timeout_never)
                                )
                                options.forEach { (timeMs, label) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                autoLockTimeout = timeMs
                                                prefs.edit().putLong("vault_autolock_timeout", timeMs).apply()
                                                showTimeoutDialog = false
                                            }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = autoLockTimeout == timeMs,
                                            onClick = {
                                                autoLockTimeout = timeMs
                                                prefs.edit().putLong("vault_autolock_timeout", timeMs).apply()
                                                showTimeoutDialog = false
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(label)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showTimeoutDialog = false }) {
                                Text(stringResource(R.string.action_close))
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.vault_stealth_mode_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.vault_dlg_stealth_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isStealthMode,
                        onCheckedChange = { enabled ->
                            isStealthMode = enabled
                            prefs.edit().putBoolean("vault_stealth_mode", enabled).apply()
                            viewModel?.notifyVaultConfigChanged()
                        }
                    )
                }

                if (isStealthMode) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draftSecretTrigger,
                        onValueChange = { draftSecretTrigger = it },
                        label = { Text(stringResource(R.string.vault_dlg_secret_search_phrase)) },
                        placeholder = { Text("#vault") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (hasUnsavedStealthCode && draftSecretTrigger.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    val trimmed = draftSecretTrigger.trim()
                                    prefs.edit().putString("vault_secret_trigger", trimmed).apply()
                                    committedSecretTrigger = trimmed
                                    draftSecretTrigger = trimmed
                                    viewModel?.notifyVaultConfigChanged()
                                    HapticUtil.performSuccess(context)
                                    Toast.makeText(context, context.getString(R.string.vault_stealth_code_saved), Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_save))
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDecoyPinDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vault_dlg_decoy_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (hasDecoyPin) stringResource(R.string.vault_dlg_decoy_active_desc) else stringResource(R.string.vault_dlg_decoy_unset_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val dateStr = java.time.LocalDate.now().toString()
                            com.hrshd1eux.imava.core.util.AppLockManager.beginExpectedExternalFlow()
                            createDocLauncher.launch("imava_vault_backup_$dateStr.imava")
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vault_dlg_export_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.vault_dlg_export_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            com.hrshd1eux.imava.core.util.AppLockManager.beginExpectedExternalFlow()
                            openDocLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vault_dlg_restore_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.vault_dlg_restore_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDisableConfirmDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vault_dlg_disable_lock_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.vault_dlg_disable_lock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))


                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDeleteConfirmDialog = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vault_dlg_delete_vault_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.vault_dlg_delete_vault_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = handleDismiss) {
                Text(stringResource(R.string.action_done))
            }
        }
    )


    if (showDecoyPinDialog) {
        var decoyInput by remember { mutableStateOf("") }
        var confirmDecoyInput by remember { mutableStateOf("") }
        var decoyError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showDecoyPinDialog = false },
            icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.vault_decoy_modal_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.vault_decoy_modal_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = decoyInput,
                        onValueChange = {
                            if (it.length <= 8 && it.all { c -> c.isDigit() }) decoyInput = it
                        },
                        label = { Text(stringResource(R.string.vault_decoy_pin_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmDecoyInput,
                        onValueChange = {
                            if (it.length <= 8 && it.all { c -> c.isDigit() }) confirmDecoyInput = it
                        },
                        label = { Text(stringResource(R.string.vault_decoy_pin_confirm_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (decoyError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = decoyError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (decoyInput.length < 4) {
                            decoyError = context.getString(R.string.vault_decoy_err_min4)
                            return@Button
                        }
                        if (decoyInput != confirmDecoyInput) {
                            decoyError = context.getString(R.string.vault_decoy_err_mismatch)
                            return@Button
                        }
                        val decoySalt = VaultCrypto.generateSalt()
                        val decoyHash = VaultCrypto.hashPin(decoyInput, decoySalt)
                        val encHash = VaultCrypto.encryptString(decoyHash)
                        val decoySaltB64 = android.util.Base64.encodeToString(decoySalt, android.util.Base64.NO_WRAP)
                        prefs.edit()
                            .putString("vault_decoy_pin_hash", encHash)
                            .putString("vault_decoy_salt", decoySaltB64)
                            .putString("vault_decoy_lock_type", lockType)
                            .apply()
                        hasDecoyPin = true
                        showDecoyPinDialog = false
                        Toast.makeText(context, context.getString(R.string.vault_decoy_configured_toast), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.vault_decoy_save_btn))
                }
            },
            dismissButton = {
                Row {
                    if (hasDecoyPin) {
                        TextButton(
                            onClick = {
                                prefs.edit()
                                    .remove("vault_decoy_pin_hash")
                                    .remove("vault_decoy_salt")
                                    .remove("vault_decoy_lock_type")
                                    .apply()
                                hasDecoyPin = false
                                showDecoyPinDialog = false
                                Toast.makeText(context, context.getString(R.string.vault_decoy_removed_toast), Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    TextButton(onClick = { showDecoyPinDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }


    if (showDisableConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDisableConfirmDialog = false },
            icon = { Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.vault_disable_confirm_title)) },
            text = {
                Text(stringResource(R.string.vault_disable_confirm_desc))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisableConfirmDialog = false
                        viewModel?.disableVault(context) ?: run {
                            prefs.edit()
                                .putBoolean("vault_disabled", true)
                                .remove("vault_pin_hash")
                                .remove("vault_salt")
                                .remove("vault_pin")
                                .remove("vault_biometric_enabled")
                                .remove("vault_stealth_mode")
                                .apply()
                        }
                        isVaultDisabled = true
                        Toast.makeText(context, context.getString(R.string.vault_disabled_toast), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.vault_disable_lock_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisableConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }


    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isProcessingDelete) showDeleteConfirmDialog = false },
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.vault_dlg_delete_vault_title)) },
            text = {
                if (isProcessingDelete) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.vault_deleting_progress))
                    }
                } else {
                    Column {
                        Text(stringResource(R.string.vault_delete_choose_files))
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                isProcessingDelete = true
                                viewModel?.deleteVault(context, restoreMedia = true) {
                                    isProcessingDelete = false
                                    showDeleteConfirmDialog = false
                                    onVaultDeleted()
                                    onDismiss()
                                    Toast.makeText(context, context.getString(R.string.vault_deleted_restored_toast), Toast.LENGTH_LONG).show()
                                } ?: run {
                                    isProcessingDelete = false
                                    showDeleteConfirmDialog = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.vault_restore_all_delete_btn))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                isProcessingDelete = true
                                viewModel?.deleteVault(context, restoreMedia = false) {
                                    isProcessingDelete = false
                                    showDeleteConfirmDialog = false
                                    onVaultDeleted()
                                    onDismiss()
                                    Toast.makeText(context, context.getString(R.string.vault_deleted_wiped_toast), Toast.LENGTH_LONG).show()
                                } ?: run {
                                    isProcessingDelete = false
                                    showDeleteConfirmDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.vault_wipe_all_delete_btn))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                if (!isProcessingDelete) {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }


    if (showPinChangeDialog) {
        var currentPinInput by remember { mutableStateOf("") }
        var newPinInput by remember { mutableStateOf("") }
        var confirmPinInput by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPinChangeDialog = false },
            title = { Text(stringResource(R.string.vault_dlg_change_pin)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = currentPinInput,
                        onValueChange = { if (it.length <= 6 && it.all { char -> char.isDigit() }) currentPinInput = it },
                        label = { Text(stringResource(R.string.vault_current_pin_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { if (it.length <= 6 && it.all { char -> char.isDigit() }) newPinInput = it },
                        label = { Text(stringResource(R.string.vault_new_pin_4_6_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { if (it.length <= 6 && it.all { char -> char.isDigit() }) confirmPinInput = it },
                        label = { Text(stringResource(R.string.vault_confirm_new_pin_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinError?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val storedPinHash = prefs.getString("vault_pin_hash", null)
                        val storedSaltBase64 = prefs.getString("vault_salt", null)
                        val legacyPin = prefs.getString("vault_pin", null)

                        var currentValid = false
                        if (storedPinHash != null && storedSaltBase64 != null) {
                            val salt = android.util.Base64.decode(storedSaltBase64, android.util.Base64.NO_WRAP)
                            val res = VaultCrypto.verifyPin(currentPinInput, storedPinHash, salt)
                            currentValid = res.isValid
                        } else if (legacyPin != null && currentPinInput == legacyPin) {
                            currentValid = true
                        } else if (storedPinHash == null && legacyPin == null) {
                            currentValid = true
                        }

                        if (!currentValid) {
                            pinError = context.getString(R.string.vault_err_current_pin_wrong)
                            return@Button
                        }

                        if (newPinInput.length < 4) {
                            pinError = context.getString(R.string.vault_err_pin_min_4_dot)
                            return@Button
                        }
                        if (newPinInput != confirmPinInput) {
                            pinError = context.getString(R.string.vault_err_new_pins_mismatch)
                            return@Button
                        }

                        val saltBytes = VaultCrypto.generateSalt()
                        val saltBase64 = android.util.Base64.encodeToString(saltBytes, android.util.Base64.NO_WRAP)
                        val pinHash = VaultCrypto.hashPin(newPinInput, saltBytes)
                        val encryptedHash = VaultCrypto.encryptString(pinHash)

                        prefs.edit()
                            .putString("vault_pin_hash", encryptedHash)
                            .putString("vault_salt", saltBase64)
                            .putString("vault_lock_type", "PIN")
                            .putBoolean("vault_disabled", false)
                            .remove("vault_pin")
                            .apply()

                        lockType = "PIN"
                        isVaultDisabled = false
                        showPinChangeDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinChangeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }


    if (showPatternSetupDialog) {
        var setupStep by remember { mutableStateOf(1) }
        var firstPattern by remember { mutableStateOf("") }
        var patternError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPatternSetupDialog = false },
            title = { Text(if (setupStep == 1) stringResource(R.string.vault_draw_new_pattern) else stringResource(R.string.vault_confirm_pattern_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (setupStep == 1) stringResource(R.string.vault_draw_pattern_min4) else stringResource(R.string.vault_draw_pattern_again),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    patternError?.let { err ->
                        Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    PatternLockView(
                        onPatternComplete = { drawn ->
                            if (setupStep == 1) {
                                if (drawn.split("-").size < 4) {
                                    patternError = context.getString(R.string.vault_connect_min4_dots)
                                } else {
                                    firstPattern = drawn
                                    setupStep = 2
                                    patternError = null
                                }
                            } else {
                                if (drawn == firstPattern) {
                                    val saltBytes = VaultCrypto.generateSalt()
                                    val saltBase64 = android.util.Base64.encodeToString(saltBytes, android.util.Base64.NO_WRAP)
                                    val pinHash = VaultCrypto.hashPin(drawn, saltBytes)
                                    val encryptedHash = VaultCrypto.encryptString(pinHash)

                                    prefs.edit()
                                        .putString("vault_pin_hash", encryptedHash)
                                        .putString("vault_salt", saltBase64)
                                        .putString("vault_lock_type", "PATTERN")
                                        .putBoolean("vault_disabled", false)
                                        .remove("vault_pin")
                                        .apply()

                                    lockType = "PATTERN"
                                    isVaultDisabled = false
                                    showPatternSetupDialog = false
                                } else {
                                    patternError = context.getString(R.string.vault_err_patterns_mismatch_retry)
                                    setupStep = 1
                                }
                            }
                        },
                        isError = patternError != null,
                        modifier = Modifier.height(260.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPatternSetupDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }


    if (showExportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { if (!isProcessingBackup) showExportPasswordDialog = false },
            title = { Text(stringResource(R.string.vault_export_modal_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.vault_export_modal_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text(stringResource(R.string.vault_backup_pass_min6)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.vault_backup_security_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isProcessingBackup) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.vault_encrypting_exporting), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = exportPassword.length >= 6 && !isProcessingBackup && pendingExportUri != null,
                    onClick = {
                        val targetUri = pendingExportUri ?: return@Button
                        isProcessingBackup = true
                        scope.launch {
                            try {
                                val outputStream = context.contentResolver.openOutputStream(targetUri)
                                if (outputStream != null) {
                                    val db = GalleryDatabase.getInstance(context)
                                    val result = VaultBackupManager.exportVaultBackup(
                                        context = context,
                                        database = db,
                                        targetOutputStream = outputStream,
                                        passphrase = exportPassword.toCharArray()
                                    )
                                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                    if (result.success) {
                                        showExportPasswordDialog = false
                                        exportPassword = ""
                                        pendingExportUri = null
                                    }
                                } else {
                                    Toast.makeText(context, context.getString(R.string.vault_err_open_target), Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, context.getString(R.string.vault_export_err_fmt, e.localizedMessage ?: ""), Toast.LENGTH_LONG).show()
                            } finally {
                                isProcessingBackup = false
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.vault_export_btn))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessingBackup,
                    onClick = {
                        showExportPasswordDialog = false
                        exportPassword = ""
                        pendingExportUri = null
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }


    if (showRestorePasswordDialog) {
        AlertDialog(
            onDismissRequest = { if (!isProcessingBackup) showRestorePasswordDialog = false },
            title = { Text(stringResource(R.string.vault_dlg_restore_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.vault_restore_modal_desc),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text(stringResource(R.string.vault_backup_pass_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isProcessingBackup) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.vault_decrypting_restoring), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = restorePassword.isNotBlank() && !isProcessingBackup && pendingRestoreUri != null,
                    onClick = {
                        val sourceUri = pendingRestoreUri ?: return@Button
                        isProcessingBackup = true
                        scope.launch {
                            try {
                                val inputStream = context.contentResolver.openInputStream(sourceUri)
                                if (inputStream != null) {
                                    val db = GalleryDatabase.getInstance(context)
                                    val result = VaultBackupManager.restoreVaultBackup(
                                        context = context,
                                        database = db,
                                        inputStream = inputStream,
                                        passphrase = restorePassword.toCharArray()
                                    )
                                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                    if (result.success) {
                                        viewModel?.refreshAll()
                                        showRestorePasswordDialog = false
                                        restorePassword = ""
                                        pendingRestoreUri = null
                                    }
                                } else {
                                    Toast.makeText(context, context.getString(R.string.vault_err_open_source), Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, context.getString(R.string.vault_restore_err_fmt, e.localizedMessage ?: ""), Toast.LENGTH_LONG).show()
                            } finally {
                                isProcessingBackup = false
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessingBackup,
                    onClick = {
                        showRestorePasswordDialog = false
                        restorePassword = ""
                        pendingRestoreUri = null
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showUnsavedChangesDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedChangesDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes_title)) },
            text = { Text(stringResource(R.string.unsaved_changes_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draftSecretTrigger.trim()
                        if (trimmed.isNotBlank()) {
                            prefs.edit().putString("vault_secret_trigger", trimmed).apply()
                            committedSecretTrigger = trimmed
                            viewModel?.notifyVaultConfigChanged()
                        }
                        showUnsavedChangesDialog = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        draftSecretTrigger = committedSecretTrigger
                        showUnsavedChangesDialog = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.action_discard))
                }
            }
        )
    }
}
