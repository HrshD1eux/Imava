package com.hrshd1eux.imava.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.draw.shadow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.heightIn
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.LocaleHelper
import com.hrshd1eux.imava.core.util.findActivity
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Checkbox
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hrshd1eux.imava.ui.MainViewModel

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appTheme = viewModel.appTheme
    var showWebDavDialog by remember { mutableStateOf(false) }
    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var showDropHistoryDialog by remember { mutableStateOf(false) }
    val allMediaItems by viewModel.visibleMediaItems.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(ImavaTestTags.SCREEN_SETTINGS)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 100.dp)
    ) {

        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_language), icon = Icons.Rounded.Language)

            var showLanguageDialog by remember { mutableStateOf(false) }
            val currentTag = remember(context) { LocaleHelper.getSavedLanguageTag(context) }
            val currentLang = remember(currentTag) {
                LocaleHelper.SUPPORTED_LANGUAGES.firstOrNull { it.code.equals(currentTag, ignoreCase = true) }
                    ?: LocaleHelper.SUPPORTED_LANGUAGES.first()
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLanguageDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (currentLang.code.isBlank()) {
                                stringResource(R.string.settings_system_default)
                            } else if (currentLang.displayName == currentLang.nativeName) {
                                currentLang.displayName
                            } else {
                                "${currentLang.displayName} (${currentLang.nativeName})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_language_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showLanguageDialog) {
                LanguageSelectionDialog(
                    currentTag = currentTag,
                    onDismiss = { showLanguageDialog = false },
                    onSelectLanguage = { lang ->
                        showLanguageDialog = false
                        LocaleHelper.setLocale(context, lang.code)
                        context.findActivity()?.recreate()
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_customization), icon = Icons.Rounded.Palette)
            
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = stringResource(R.string.settings_choose_theme), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    ThemeOptionRow(
                        title = stringResource(R.string.theme_system),
                        selected = appTheme == "system",
                        onClick = { viewModel.appTheme = "system" }
                    )
                    ThemeOptionRow(
                        title = stringResource(R.string.theme_dark),
                        selected = appTheme == "dark",
                        onClick = { viewModel.appTheme = "dark" }
                    )
                    ThemeOptionRow(
                        title = stringResource(R.string.theme_amoled),
                        selected = appTheme == "amoled",
                        onClick = { viewModel.appTheme = "amoled" }
                    )
                    ThemeOptionRow(
                        title = stringResource(R.string.theme_light),
                        selected = appTheme == "light",
                        onClick = { viewModel.appTheme = "light" }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = stringResource(R.string.settings_startup_screen), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    val galleryPrefs = remember(context) { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) }
                    var startScreen by remember { mutableStateOf(galleryPrefs.getString("default_start_screen", "timeline") ?: "timeline") }

                    ThemeOptionRow(
                        title = stringResource(R.string.startup_timeline),
                        selected = startScreen == "timeline",
                        onClick = {
                            startScreen = "timeline"
                            galleryPrefs.edit().putString("default_start_screen", "timeline").apply()
                        }
                    )
                    ThemeOptionRow(
                        title = stringResource(R.string.startup_albums),
                        selected = startScreen == "albums",
                        onClick = {
                            startScreen = "albums"
                            galleryPrefs.edit().putString("default_start_screen", "albums").apply()
                        }
                    )
                    ThemeOptionRow(
                        title = stringResource(R.string.startup_last_active),
                        selected = startScreen == "last_active",
                        onClick = {
                            startScreen = "last_active"
                            galleryPrefs.edit().putString("default_start_screen", "last_active").apply()
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(16.dp))

                    var boostBrightness by remember { mutableStateOf(galleryPrefs.getBoolean("viewer_boost_brightness", false)) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_brightness_boost),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.settings_brightness_boost_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = boostBrightness,
                            onCheckedChange = { enabled ->
                                boostBrightness = enabled
                                galleryPrefs.edit().putBoolean("viewer_boost_brightness", enabled).apply()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }


        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_grid_title), icon = Icons.Rounded.GridView)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val currentCols = viewModel.gridColumnCount
                    val label = when (currentCols) {
                        1 -> stringResource(R.string.column_single)
                        2 -> stringResource(R.string.column_double)
                        3 -> stringResource(R.string.column_triple)
                        4 -> stringResource(R.string.column_compact)
                        5 -> stringResource(R.string.column_dense)
                        6 -> stringResource(R.string.column_overview)
                        else -> stringResource(R.string.columns_count_format, currentCols)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_timeline_columns),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_grid_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Slider(
                        value = currentCols.toFloat(),
                        onValueChange = { newValue ->
                            val cols = newValue.toInt().coerceIn(1, 6)
                            if (cols != currentCols) {
                                viewModel.setGridColumns(cols)
                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                            }
                        },
                        valueRange = 1f..6f,
                        steps = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = stringResource(R.string.column_label_big), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = stringResource(R.string.column_label_normal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(text = stringResource(R.string.column_label_dense), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }


        item {
            val galleryPrefs = remember(context) { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) }
            var hapticsEnabled by remember { mutableStateOf(galleryPrefs.getBoolean("haptics_enabled", true)) }

            SettingsCategoryHeader(title = stringResource(R.string.settings_touch_haptics), icon = Icons.Rounded.Vibration)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_haptics),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_haptics_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = { enabled ->
                            hapticsEnabled = enabled
                            galleryPrefs.edit().putBoolean("haptics_enabled", enabled).apply()
                            if (enabled) {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            val webDavConfig = remember(showWebDavDialog) { com.hrshd1eux.imava.data.sync.webdav.WebDavConfigManager.loadConfig(context) }

            SettingsCategoryHeader(title = stringResource(R.string.settings_nas_title), icon = Icons.Rounded.CloudUpload)

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showWebDavDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_nas_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (webDavConfig.isConfigured) {
                                stringResource(R.string.settings_nas_configured, webDavConfig.lastBackupStatus)
                            } else {
                                stringResource(R.string.settings_nas_card_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.settings_configure),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Imava Drop Transfer History Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showDropHistoryDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.drop_history_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.drop_history_settings_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }


        item {
            val excludedSet by viewModel.excludedBucketIds.collectAsState()
            val allBuckets by viewModel.buckets.collectAsState()
            var showManageExcludedDialog by remember { mutableStateOf(false) }
            val autoScrubSet by viewModel.autoScrubBucketIds.collectAsState()
            var showManageAutoScrubDialog by remember { mutableStateOf(false) }

            // 1. Folders & Media Access Group
            SettingsCategoryHeader(title = stringResource(R.string.settings_folders_access), icon = Icons.Rounded.Folder)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showManageExcludedDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_excluded_folders),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (excludedSet.isEmpty()) stringResource(R.string.settings_excluded_folders_none) else stringResource(R.string.settings_excluded_folders_count, excludedSet.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showManageAutoScrubDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_auto_scrub_albums),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (autoScrubSet.isEmpty()) stringResource(R.string.settings_auto_scrub_none) else stringResource(R.string.settings_auto_scrub_count, autoScrubSet.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                val mergeSameNamed by viewModel.mergeSameNamedAlbums.collectAsState()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_merge_albums),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_merge_albums_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = mergeSameNamed,
                        onCheckedChange = { viewModel.setMergeSameNamedAlbums(it) }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                val storagePrefs = remember(context) { context.getSharedPreferences("storage_prefs", Context.MODE_PRIVATE) }
                var sdTreeUri by remember { mutableStateOf(storagePrefs.getString("sd_tree_uri", null)) }

                val sdLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri ->
                    if (uri != null) {
                        try {
                            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            context.contentResolver.takePersistableUriPermission(uri, flags)
                            storagePrefs.edit().putString("sd_tree_uri", uri.toString()).apply()
                            sdTreeUri = uri.toString()
                            viewModel.refreshAll()
                            com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            android.widget.Toast.makeText(context, context.getString(R.string.settings_storage_perm_granted), android.widget.Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            com.hrshd1eux.imava.core.util.AppLockManager.beginExpectedExternalFlow()
                            sdLauncher.launch(null)
                        }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_sd_card),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (sdTreeUri != null) stringResource(R.string.settings_sd_card_granted) else stringResource(R.string.settings_sd_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.SdCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 2. App Lock & Device Privacy Group
            SettingsCategoryHeader(title = stringResource(R.string.settings_app_lock_group), icon = Icons.Rounded.Shield)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                var appLockEnabled by remember { mutableStateOf(com.hrshd1eux.imava.core.util.AppLockManager.isAppLockEnabled(context)) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_app_lock_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_app_lock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { enabled ->
                            com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                activity = context,
                                title = if (enabled) context.getString(R.string.settings_enable_app_lock) else context.getString(R.string.settings_disable_app_lock),
                                subtitle = if (enabled) context.getString(R.string.settings_verify_lock_app) else context.getString(R.string.settings_verify_unlock_app),
                                onSuccess = {
                                    com.hrshd1eux.imava.core.util.AppLockManager.setAppLockEnabled(context, enabled)
                                    appLockEnabled = enabled
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                },
                                onError = { err ->
                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                var trashLockEnabled by remember { mutableStateOf(com.hrshd1eux.imava.core.util.AppLockManager.isTrashLockEnabled(context)) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_trash_lock),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_trash_lock_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = trashLockEnabled,
                        onCheckedChange = { enabled ->
                            com.hrshd1eux.imava.core.util.BiometricAuthHelper.authenticate(
                                activity = context,
                                title = if (enabled) context.getString(R.string.settings_lock_trash) else context.getString(R.string.settings_unlock_trash),
                                subtitle = if (enabled) context.getString(R.string.settings_verify_lock_trash) else context.getString(R.string.settings_verify_unlock_trash),
                                onSuccess = {
                                    com.hrshd1eux.imava.core.util.AppLockManager.setTrashLockEnabled(context, enabled)
                                    trashLockEnabled = enabled
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                },
                                onError = { err ->
                                    android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                val vaultPrefs = remember(context) { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) }
                var recentsPrivacyShield by remember {
                    mutableStateOf(vaultPrefs.getBoolean("recents_privacy_shield_enabled", true))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_recents_shield),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_recents_shield_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = recentsPrivacyShield,
                        onCheckedChange = { enabled ->
                            recentsPrivacyShield = enabled
                            vaultPrefs.edit().putBoolean("recents_privacy_shield_enabled", enabled).apply()
                            if (enabled) {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_guest_pinning),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_guest_pinning_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. Storage Cleaners & Maintenance Group
            SettingsCategoryHeader(title = stringResource(R.string.settings_storage_cleaners), icon = Icons.Rounded.CleaningServices)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                val secureShredEnabled by viewModel.isSecureShredEnabled.collectAsState()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_file_shredder),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_file_shredder_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = secureShredEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setSecureShredEnabled(enabled)
                            if (enabled) {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                            }
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

                var isPurgingThumbnails by remember { mutableStateOf(false) }
                val purgeScope = rememberCoroutineScope()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_ghost_thumb_purger),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.settings_ghost_thumb_purger_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            if (!isPurgingThumbnails) {
                                isPurgingThumbnails = true
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                viewModel.purgeGhostThumbnails(context) { result ->
                                    val mbStr = String.format(java.util.Locale.getDefault(), "%.2f", result.bytesReclaimed / (1024.0 * 1024.0))
                                    val mbFreed = context.getString(R.string.settings_mb_fmt, mbStr)
                                    android.widget.Toast.makeText(
                                        context,
                                        context.getString(R.string.settings_shredded_previews_fmt, result.filesPurged, mbFreed),
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                    com.hrshd1eux.imava.core.util.HapticUtil.performSuccess(context)
                                    isPurgingThumbnails = false
                                }
                            }
                        },
                        enabled = !isPurgingThumbnails
                    ) {
                        if (isPurgingThumbnails) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(stringResource(R.string.action_shred_now))
                        }
                    }
                }
            }

            if (showManageExcludedDialog) {
                AlertDialog(
                    onDismissRequest = { showManageExcludedDialog = false },
                    title = { Text(stringResource(R.string.settings_excluded_folders_title)) },
                    text = {
                        if (excludedSet.isEmpty()) {
                            Text(stringResource(R.string.settings_excluded_folders_empty))
                        } else {
                            Column {
                                Text(stringResource(R.string.settings_excluded_folders_desc))
                                Spacer(modifier = Modifier.height(8.dp))
                                excludedSet.toList().forEach { bucketId ->
                                    val folderName = allBuckets.find { it.id.toString() == bucketId }?.name ?: stringResource(R.string.settings_folder_id_fmt, bucketId)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(folderName, style = MaterialTheme.typography.bodyMedium)
                                        TextButton(
                                            onClick = {
                                                viewModel.restoreExcludedBucket(bucketId)
                                            }
                                        ) {
                                            Text(stringResource(R.string.action_restore))
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showManageExcludedDialog = false }) {
                            Text(stringResource(R.string.action_done))
                        }
                    }
                )
            }

            if (showManageAutoScrubDialog) {
                AlertDialog(
                    onDismissRequest = { showManageAutoScrubDialog = false },
                    title = { Text(stringResource(R.string.settings_auto_scrub_title)) },
                    text = {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(
                                text = stringResource(R.string.settings_auto_scrub_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            if (allBuckets.isEmpty()) {
                                Text(stringResource(R.string.settings_no_albums_discovered))
                            } else {
                                allBuckets.forEach { bucket ->
                                    val isEnabled = autoScrubSet.contains(bucket.id.toString())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.toggleAutoScrubBucket(bucket.id) }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bucket.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(stringResource(R.string.items_count_fmt, bucket.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Checkbox(
                                            checked = isEnabled,
                                            onCheckedChange = { viewModel.toggleAutoScrubBucket(bucket.id) }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showManageAutoScrubDialog = false }) {
                            Text(stringResource(R.string.action_done))
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }



        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_deep_scan_title), icon = Icons.AutoMirrored.Rounded.ManageSearch)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val isScanning by viewModel.isDeepScanning.collectAsState()
                    val lastScanCount by viewModel.lastDeepScanCount.collectAsState()
                    val lastScanNewCount by viewModel.lastDeepScanNewCount.collectAsState()
                    val lastScanTimestamp by viewModel.lastDeepScanTimestamp.collectAsState()
                    val smartGatingEnabled by viewModel.isSmartFolderGatingState.collectAsState()

                    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
                    var hasAllFilesAccess by remember {
                        mutableStateOf(
                            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                                android.os.Environment.isExternalStorageManager()
                        )
                    }
                    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                hasAllFilesAccess =
                                    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                                        android.os.Environment.isExternalStorageManager()
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    Text(
                        text = stringResource(R.string.settings_deep_discovery),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_deep_discovery_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (!hasAllFilesAccess) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_all_files_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_all_files_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                        try {
                                            val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                                data = android.net.Uri.parse("package:${context.packageName}")
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {
                                            try {
                                                val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                android.widget.Toast.makeText(context, context.getString(R.string.settings_storage_open_error_fmt, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(stringResource(R.string.settings_grant_access))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = stringResource(R.string.settings_smart_gating_title),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = if (smartGatingEnabled) {
                                    stringResource(R.string.settings_smart_gating_on)
                                } else {
                                    stringResource(R.string.settings_smart_gating_off)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = smartGatingEnabled,
                            onCheckedChange = { enabled ->
                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                viewModel.isSmartFolderGatingEnabled = enabled
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if ((lastScanTimestamp > 0L || lastScanCount > 0) && !isScanning) {
                        val statusText = if (lastScanNewCount > 0) {
                            stringResource(R.string.settings_last_scan_new_fmt, lastScanNewCount, lastScanCount)
                        } else {
                            stringResource(R.string.settings_last_scan_uptodate_fmt, lastScanCount)
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (lastScanTimestamp > 0L) {
                            val relTime = remember(lastScanTimestamp) {
                                android.text.format.DateUtils.getRelativeTimeSpanString(
                                    lastScanTimestamp,
                                    System.currentTimeMillis(),
                                    android.text.format.DateUtils.MINUTE_IN_MILLIS
                                ).toString()
                            }
                            Text(
                                text = stringResource(R.string.settings_last_scan_time_fmt, relTime),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Button(
                        onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            viewModel.triggerDeepScan(forceFullScan = false)
                            android.widget.Toast.makeText(context, context.getString(R.string.settings_deep_scan_started), android.widget.Toast.LENGTH_SHORT).show()
                        },
                        enabled = !isScanning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.scanning_device),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.action_scan_now),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!isScanning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                                viewModel.triggerDeepScan(forceFullScan = true)
                                android.widget.Toast.makeText(context, context.getString(R.string.settings_deep_scan_started), android.widget.Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.action_force_full_rescan),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    var showRecoveryDialog by remember { mutableStateOf(false) }
                    val lostReport by viewModel.lostMediaReport.collectAsState()
                    val isRecovering by viewModel.isRunningMediaRecovery.collectAsState()
                    OutlinedButton(
                        onClick = {
                            com.hrshd1eux.imava.core.util.HapticUtil.performClick(context)
                            showRecoveryDialog = true
                            viewModel.runLostMediaRecovery()
                        },
                        enabled = !isRecovering,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_recover_lost_btn),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (showRecoveryDialog) {
                        com.hrshd1eux.imava.ui.common.LostMediaRecoveryDialog(
                            report = lostReport,
                            isRunning = isRecovering,
                            onRescan = { viewModel.runLostMediaRecovery() },
                            onSalvagePreviews = { viewModel.runLostMediaRecovery(salvageCachedPreviews = true) },
                            onDismiss = {
                                showRecoveryDialog = false
                                viewModel.clearLostMediaReport()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_backup_restore_title), icon = Icons.Rounded.Backup)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val isAutoBackup by viewModel.isAutoBackupEnabled.collectAsState()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_auto_backup_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.settings_auto_backup_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isAutoBackup,
                            onCheckedChange = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                viewModel.setAutoBackupEnabled(it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.settings_backup_info_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                viewModel.triggerManualBackup { success ->
                                    val msg = if (success) {
                                        context.getString(R.string.settings_backup_success)
                                    } else {
                                        context.getString(R.string.settings_backup_empty_or_fail)
                                    }
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.settings_backup_now))
                        }

                        Button(
                            onClick = {
                                com.hrshd1eux.imava.core.util.HapticUtil.performSelection(context)
                                viewModel.triggerManualRestore { result ->
                                    val msg = if (result.totalRestored > 0) {
                                        context.getString(R.string.restore_backup_success, result.restoredTagsCount, result.restoredFavoritesCount)
                                    } else {
                                        context.getString(R.string.restore_backup_none_found)
                                    }
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(R.string.settings_restore_backup))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            SettingsCategoryHeader(title = stringResource(R.string.settings_about_legal), icon = Icons.Rounded.Info)

            // What's New Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showWhatsNewDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_whats_new),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "v${com.hrshd1eux.imava.core.util.WhatsNewRepository.CURRENT_VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_whats_new_desc, com.hrshd1eux.imava.core.util.WhatsNewRepository.CURRENT_VERSION_NAME),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        viewModel.currentScreen = com.hrshd1eux.imava.ui.Screen.AboutLegal
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_about_legal),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.settings_about_legal_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showWebDavDialog) {
        WebDavSettingsDialog(
            allItems = allMediaItems,
            onDismiss = { showWebDavDialog = false }
        )
    }

    if (showWhatsNewDialog) {
        WhatsNewDialog(
            onDismissRequest = { showWhatsNewDialog = false }
        )
    }

    if (showDropHistoryDialog) {
        com.hrshd1eux.imava.ui.p2p.ImavaDropHistoryDialog(
            onDismissRequest = { showDropHistoryDialog = false }
        )
    }
}

@Composable
private fun SettingsCategoryHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun ThemeOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LanguageSelectionDialog(
    currentTag: String,
    onDismiss: () -> Unit,
    onSelectLanguage: (LocaleHelper.SupportedLanguage) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
            ) {
                items(LocaleHelper.SUPPORTED_LANGUAGES) { lang ->
                    val isSelected = if (lang.code.isBlank()) {
                        currentTag.isBlank()
                    } else {
                        currentTag.equals(lang.code, ignoreCase = true) ||
                        (lang.code.length == 2 && currentTag.startsWith(lang.code, ignoreCase = true))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(lang) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectLanguage(lang) }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = lang.nativeName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (lang.nativeName != lang.displayName && lang.code.isNotBlank()) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
