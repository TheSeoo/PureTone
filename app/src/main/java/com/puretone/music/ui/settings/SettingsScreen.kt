package com.puretone.music.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.puretone.music.R
import com.puretone.music.audio.AudioProbeReport
import com.puretone.music.data.prefs.AppFontMode
import com.puretone.music.data.prefs.AppSettings
import com.puretone.music.data.prefs.AudioOutputBackend
import com.puretone.music.data.prefs.BackgroundStyle
import com.puretone.music.data.prefs.CoverArtStyle
import com.puretone.music.data.prefs.CoverAspectMode
import com.puretone.music.data.prefs.DEFAULT_PLAYER_BOTTOM_ACTIONS
import com.puretone.music.data.prefs.FrameRateMode
import com.puretone.music.data.prefs.LyricsAlignMode
import com.puretone.music.data.prefs.LyricsSourceMode
import com.puretone.music.data.prefs.MAX_PLAYER_BOTTOM_ACTIONS
import com.puretone.music.data.prefs.MonochromeCoverMode
import com.puretone.music.data.prefs.OutputRoutingMode
import com.puretone.music.data.prefs.PlayerBottomAction
import com.puretone.music.lyrics.SuperLyricBridge
import com.puretone.music.ui.LocalPureToneHaptics
import com.puretone.music.ui.MainViewModel
import kotlin.math.roundToInt

enum class SettingsCategory(
    @StringRes val titleRes: Int,
    val icon: ImageVector,
) {
    AUDIO(R.string.settings_cat_audio_title, Icons.Rounded.GraphicEq),
    APPEARANCE(R.string.settings_cat_appearance_title, Icons.Rounded.Palette),
    LYRICS(R.string.settings_cat_lyrics_title, Icons.Rounded.Lyrics),
    LIBRARY(R.string.settings_cat_library_title, Icons.Rounded.Folder),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenExcludedFolders: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    val settings by viewModel.settings.collectAsState()
    val effectiveBackend by viewModel.effectiveBackend.collectAsState()

    var selectedCategory by remember { mutableStateOf(SettingsCategory.AUDIO) }
    var phoneSubPage by remember { mutableStateOf<SettingsCategory?>(null) }
    var showUsbLog by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTabletTwoPane = maxWidth >= 840.dp

        BackHandler(enabled = !isTabletTwoPane && phoneSubPage != null) {
            phoneSubPage = null
        }

        val currentTitle = if (!isTabletTwoPane && phoneSubPage != null) {
            stringResource(phoneSubPage!!.titleRes)
        } else {
            stringResource(R.string.action_settings)
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(currentTitle, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = {
                            haptics.tap()
                            if (!isTabletTwoPane && phoneSubPage != null) {
                                phoneSubPage = null
                            } else {
                                onBack()
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
                        }
                    },
                )
            },
        ) { innerPadding ->
            if (isTabletTwoPane) {
                // Master-Detail 2-Pane Layout on Tablets
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(SettingsCategory.entries) { category ->
                            CategoryRow(
                                category = category,
                                summary = categorySummary(category, settings, effectiveBackend),
                                selected = selectedCategory == category,
                                showChevron = false,
                                onClick = { selectedCategory = category },
                            )
                        }
                    }
                    VerticalDivider()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                            SettingsDetailPane(
                                category = selectedCategory,
                                viewModel = viewModel,
                                onOpenExcludedFolders = onOpenExcludedFolders,
                                onOpenUsbLog = { showUsbLog = true },
                            )
                        }
                    }
                }
            } else {
                // Phone: Clean Hub -> Sub-page drill-down
                val activePage = phoneSubPage
                if (activePage == null) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(SettingsCategory.entries) { category ->
                            CategoryRow(
                                category = category,
                                summary = categorySummary(category, settings, effectiveBackend),
                                selected = false,
                                showChevron = true,
                                onClick = { phoneSubPage = category },
                            )
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize().padding(innerPadding)) {
                        SettingsDetailPane(
                            category = activePage,
                            viewModel = viewModel,
                            onOpenExcludedFolders = onOpenExcludedFolders,
                            onOpenUsbLog = { showUsbLog = true },
                        )
                    }
                }
            }
        }
    }

    if (showUsbLog) {
        val logs by viewModel.usbAudioManager.diagnosticLog.collectAsState()
        AlertDialog(
            onDismissRequest = { showUsbLog = false },
            title = { Text(stringResource(R.string.setting_usb_log_title)) },
            text = {
                if (logs.isEmpty()) {
                    Text(stringResource(R.string.usb_log_empty))
                } else {
                    LazyColumn(Modifier.height(280.dp)) {
                        items(logs) { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { haptics.tap(); showUsbLog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun categorySummary(
    category: SettingsCategory,
    settings: AppSettings,
    effectiveBackend: AudioOutputBackend,
): String = when (category) {
    SettingsCategory.AUDIO -> stringResource(
        R.string.settings_cat_audio_summary,
        stringResource(settings.outputRoutingMode.labelRes),
        stringResource(effectiveBackend.shortLabelRes),
        stringResource(if (settings.useFfmpegDecoder) R.string.state_on else R.string.state_off),
    )
    SettingsCategory.APPEARANCE -> stringResource(
        R.string.settings_cat_appearance_summary,
        stringResource(settings.backgroundStyle.labelRes),
        stringResource(settings.monochromeCoverMode.labelRes),
        stringResource(settings.coverArtStyle.labelRes),
    )
    SettingsCategory.LYRICS -> stringResource(
        R.string.settings_cat_lyrics_summary,
        settings.lyricsFontSizeSp.toInt(),
        stringResource(settings.lyricsAlignment.labelRes),
        stringResource(if (settings.enableLrcLibFallback) R.string.state_on else R.string.state_off),
    )
    SettingsCategory.LIBRARY -> stringResource(
        R.string.settings_cat_library_summary,
        settings.excludedFolders.size,
        settings.minTrackDurationSec,
    )
}

@Composable
private fun CategoryRow(
    category: SettingsCategory,
    summary: String,
    selected: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            category.icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(category.titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsDetailPane(
    category: SettingsCategory,
    viewModel: MainViewModel,
    onOpenExcludedFolders: () -> Unit,
    onOpenUsbLog: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    val settings by viewModel.settings.collectAsState()
    val probeReport by viewModel.probeReport.collectAsState()
    val activeRoute by viewModel.activeRoute.collectAsState()
    val effectiveBackend by viewModel.effectiveBackend.collectAsState()

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        when (category) {
            SettingsCategory.AUDIO -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.probe_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(
                                    R.string.probe_card_status,
                                    stringResource(activeRoute.type.labelRes),
                                    activeRoute.deviceName,
                                    stringResource(effectiveBackend.shortLabelRes),
                                ) + "\n" + stringResource(R.string.probe_card_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { haptics.click(); viewModel.runAudioProbe(autoApply = true) }) {
                                    Text(stringResource(R.string.probe_btn_apply))
                                }
                                OutlinedButton(onClick = { haptics.tap(); viewModel.runAudioProbe(autoApply = false) }) {
                                    Text(stringResource(R.string.probe_btn_only))
                                }
                            }
                            probeReport?.let { report ->
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(10.dp))
                                ProbeReportSummary(report)
                            }
                        }
                    }
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_routing_mode),
                        subtitle = stringResource(settings.outputRoutingMode.descriptionRes),
                        selected = settings.outputRoutingMode,
                        options = OutputRoutingMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { mode -> viewModel.updateSettings { it.copy(outputRoutingMode = mode) } },
                    )
                }
                if (settings.outputRoutingMode == OutputRoutingMode.AUTO) {
                    item {
                        EnumPickerRow(
                            title = stringResource(R.string.setting_usb_backend),
                            subtitle = stringResource(settings.usbDacPreferredBackend.descriptionRes),
                            selected = settings.usbDacPreferredBackend,
                            options = listOf(
                                AudioOutputBackend.BIT_PERFECT_API34,
                                AudioOutputBackend.USB_EXCLUSIVE,
                                AudioOutputBackend.FLOAT_PCM,
                            ),
                            labelOf = { stringResource(it.labelRes) },
                            descOf = { stringResource(it.descriptionRes) },
                            onSelect = { b -> viewModel.updateSettings { it.copy(usbDacPreferredBackend = b) } },
                        )
                    }
                    item {
                        EnumPickerRow(
                            title = stringResource(R.string.setting_bt_backend),
                            subtitle = stringResource(settings.bluetoothPreferredBackend.descriptionRes),
                            selected = settings.bluetoothPreferredBackend,
                            options = listOf(
                                AudioOutputBackend.FLOAT_PCM,
                                AudioOutputBackend.DIRECT_PCM,
                                AudioOutputBackend.OFFLOAD,
                            ),
                            labelOf = { stringResource(it.labelRes) },
                            descOf = { stringResource(it.descriptionRes) },
                            onSelect = { b -> viewModel.updateSettings { it.copy(bluetoothPreferredBackend = b) } },
                        )
                    }
                    item {
                        EnumPickerRow(
                            title = stringResource(R.string.setting_wired_backend),
                            subtitle = stringResource(settings.wiredSpeakerPreferredBackend.descriptionRes),
                            selected = settings.wiredSpeakerPreferredBackend,
                            options = listOf(
                                AudioOutputBackend.FLOAT_PCM,
                                AudioOutputBackend.DIRECT_PCM,
                                AudioOutputBackend.OFFLOAD,
                            ),
                            labelOf = { stringResource(it.labelRes) },
                            descOf = { stringResource(it.descriptionRes) },
                            onSelect = { b -> viewModel.updateSettings { it.copy(wiredSpeakerPreferredBackend = b) } },
                        )
                    }
                } else {
                    item {
                        EnumPickerRow(
                            title = stringResource(R.string.setting_manual_backend),
                            subtitle = stringResource(settings.manualOutputBackend.descriptionRes),
                            selected = settings.manualOutputBackend,
                            options = AudioOutputBackend.entries,
                            labelOf = { stringResource(it.labelRes) },
                            descOf = { stringResource(it.descriptionRes) },
                            onSelect = { b -> viewModel.updateSettings { it.copy(manualOutputBackend = b) } },
                        )
                    }
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_bypass_oem_title),
                        description = stringResource(R.string.setting_bypass_oem_desc),
                        checked = settings.bypassOemEffects,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(bypassOemEffects = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_ffmpeg_title),
                        description = stringResource(R.string.setting_ffmpeg_desc),
                        checked = settings.useFfmpegDecoder,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(useFfmpegDecoder = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_float_title),
                        description = stringResource(R.string.setting_float_desc),
                        checked = settings.enable32BitFloat,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enable32BitFloat = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_gapless_title),
                        description = stringResource(R.string.setting_gapless_desc),
                        checked = settings.enableGapless,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enableGapless = c) } },
                    )
                }
                item {
                    NavSettingRow(
                        title = stringResource(R.string.setting_usb_log_title),
                        description = stringResource(R.string.setting_usb_log_desc),
                        onClick = onOpenUsbLog,
                    )
                }
            }

            SettingsCategory.APPEARANCE -> {
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_app_font),
                        subtitle = stringResource(settings.appFontMode.descriptionRes),
                        selected = settings.appFontMode,
                        options = AppFontMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { f -> viewModel.updateSettings { it.copy(appFontMode = f) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_haptics_title),
                        description = stringResource(R.string.setting_haptics_desc),
                        checked = settings.enableHapticFeedback,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enableHapticFeedback = c) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_bg_style),
                        subtitle = stringResource(settings.backgroundStyle.descriptionRes),
                        selected = settings.backgroundStyle,
                        options = BackgroundStyle.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { st -> viewModel.updateSettings { it.copy(backgroundStyle = st) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_mono_mode),
                        subtitle = stringResource(settings.monochromeCoverMode.descriptionRes),
                        selected = settings.monochromeCoverMode,
                        options = MonochromeCoverMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { m -> viewModel.updateSettings { it.copy(monochromeCoverMode = m) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_cover_style),
                        subtitle = stringResource(settings.coverArtStyle.descriptionRes),
                        selected = settings.coverArtStyle,
                        options = CoverArtStyle.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { c -> viewModel.updateSettings { it.copy(coverArtStyle = c) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_cover_aspect),
                        subtitle = stringResource(settings.coverAspectMode.descriptionRes),
                        selected = settings.coverAspectMode,
                        options = CoverAspectMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { m -> viewModel.updateSettings { it.copy(coverAspectMode = m) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_frame_rate),
                        subtitle = stringResource(settings.frameRateMode.descriptionRes),
                        selected = settings.frameRateMode,
                        options = FrameRateMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { f -> viewModel.updateSettings { it.copy(frameRateMode = f) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_expressive_seekbar_title),
                        description = stringResource(R.string.setting_expressive_seekbar_desc),
                        checked = settings.useExpressiveSeekbar,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(useExpressiveSeekbar = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_seekbar_lyrics_title),
                        description = stringResource(R.string.setting_seekbar_lyrics_desc),
                        checked = settings.showSeekbarLyricsBubble,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(showSeekbarLyricsBubble = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_song_sections_title),
                        description = stringResource(R.string.setting_song_sections_desc),
                        checked = settings.showSongSections,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(showSongSections = c) } },
                    )
                }
                item {
                    SteppedPreferenceSlider(
                        title = stringResource(R.string.setting_bg_speed_title),
                        description = stringResource(R.string.setting_bg_speed_desc),
                        value = (settings.backgroundAnimationSpeed * 10f).roundToInt().coerceIn(0, 20),
                        minValue = 0,
                        maxValue = 20,
                        defaultValue = 10,
                        unit = "",
                        onChange = { step -> viewModel.updateSettings { it.copy(backgroundAnimationSpeed = step / 10f) } },
                    )
                }
                item {
                    SteppedPreferenceSlider(
                        title = stringResource(R.string.setting_bg_scrim_title),
                        description = stringResource(R.string.setting_bg_scrim_desc),
                        value = (settings.backgroundScrimAlpha * 100f).roundToInt().coerceIn(0, 75),
                        minValue = 0,
                        maxValue = 75,
                        defaultValue = 16,
                        unit = "%",
                        onChange = { step -> viewModel.updateSettings { it.copy(backgroundScrimAlpha = step / 100f) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_spec_badge_title),
                        description = stringResource(R.string.setting_spec_badge_desc),
                        checked = settings.showAudioSpecBadge,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(showAudioSpecBadge = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_inline_lyrics_title),
                        description = stringResource(R.string.setting_inline_lyrics_desc),
                        checked = settings.showInlineLyricsOnCover,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(showInlineLyricsOnCover = c) } },
                    )
                }
                item {
                    BottomActionsSettingRow(
                        selectedActions = settings.playerBottomActions,
                        onUpdate = { next -> viewModel.updateSettings { it.copy(playerBottomActions = next) } },
                    )
                }
            }

            SettingsCategory.LYRICS -> {
                item {
                    val currentTrack by viewModel.currentTrack.collectAsState()
                    val currentLyrics by viewModel.lyrics.collectAsState()
                    val offsetText = String.format("%+.1fs", currentLyrics.offsetMs / 1000.0)
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.setting_lyrics_offset_title, offsetText),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (currentTrack != null) {
                                    stringResource(
                                        R.string.setting_lyrics_offset_desc,
                                        stringResource(currentLyrics.source.labelRes),
                                    )
                                } else {
                                    stringResource(R.string.setting_lyrics_offset_none)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (currentTrack != null) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { haptics.tap(); viewModel.adjustLyricsOffset(-500L) }) {
                                        Text("-0.5s")
                                    }
                                    OutlinedButton(onClick = { haptics.click(); viewModel.resetLyricsOffset() }) {
                                        Text(stringResource(R.string.action_reset))
                                    }
                                    OutlinedButton(onClick = { haptics.tap(); viewModel.adjustLyricsOffset(500L) }) {
                                        Text("+0.5s")
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.setting_embed_lyrics_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                                Button(onClick = { haptics.click(); viewModel.embedCurrentLyrics() }) {
                                    Text(stringResource(R.string.action_embed_lyrics))
                                }
                            }
                        }
                    }
                }
                item {
                    SteppedPreferenceSlider(
                        title = stringResource(R.string.setting_lyrics_size_title),
                        description = stringResource(R.string.setting_lyrics_size_desc),
                        value = settings.lyricsFontSizeSp.roundToInt().coerceIn(20, 38),
                        minValue = 20,
                        maxValue = 38,
                        defaultValue = 28,
                        unit = "pt",
                        onChange = { step -> viewModel.updateSettings { it.copy(lyricsFontSizeSp = step.toFloat()) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_lyrics_align),
                        subtitle = stringResource(settings.lyricsAlignment.descriptionRes),
                        selected = settings.lyricsAlignment,
                        options = LyricsAlignMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { a -> viewModel.updateSettings { it.copy(lyricsAlignment = a) } },
                    )
                }
                item {
                    SteppedPreferenceSlider(
                        title = stringResource(R.string.setting_lyrics_blur_title),
                        description = stringResource(R.string.setting_lyrics_blur_desc),
                        value = (settings.lyricsBlurStrength * 10f).roundToInt().coerceIn(0, 20),
                        minValue = 0,
                        maxValue = 20,
                        defaultValue = 10,
                        unit = "",
                        onChange = { step -> viewModel.updateSettings { it.copy(lyricsBlurStrength = step / 10f) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_word_sync_title),
                        description = stringResource(R.string.setting_word_sync_desc),
                        checked = settings.enableWordByWordHighlight,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enableWordByWordHighlight = c) } },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_duet_right_title),
                        description = stringResource(R.string.setting_duet_right_desc),
                        checked = settings.rightAlignDuetVocals,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(rightAlignDuetVocals = c) } },
                    )
                }
                item {
                    EnumPickerRow(
                        title = stringResource(R.string.setting_lyrics_source_mode),
                        subtitle = stringResource(settings.lyricsSourceMode.descriptionRes),
                        selected = settings.lyricsSourceMode,
                        options = LyricsSourceMode.entries,
                        labelOf = { stringResource(it.labelRes) },
                        descOf = { stringResource(it.descriptionRes) },
                        onSelect = { m -> viewModel.setLyricsSourceMode(m) },
                    )
                }
                item {
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_lrclib_title),
                        description = stringResource(R.string.setting_lrclib_desc),
                        checked = settings.enableLrcLibFallback,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enableLrcLibFallback = c) } },
                    )
                }
                item {
                    LaunchedEffect(Unit) { SuperLyricBridge.refreshAvailability() }
                    val superStatus by viewModel.superLyricStatus.collectAsState()
                    val statusText = when {
                        !settings.enableSuperLyric -> stringResource(R.string.superlyric_status_disabled)
                        !superStatus.available -> stringResource(R.string.superlyric_status_unavailable)
                        superStatus.serverApiVersion > 0 -> stringResource(
                            R.string.superlyric_status_connected,
                            superStatus.serverApiVersion,
                            superStatus.lastResult,
                        )
                        else -> stringResource(R.string.superlyric_status_legacy, superStatus.lastResult)
                    }
                    ToggleSettingRow(
                        title = stringResource(R.string.setting_superlyric_title),
                        description = stringResource(R.string.setting_superlyric_desc, statusText),
                        checked = settings.enableSuperLyric,
                        onCheckedChange = { c -> viewModel.updateSettings { it.copy(enableSuperLyric = c) } },
                    )
                }
                item {
                    NavSettingRow(
                        title = stringResource(R.string.setting_clear_cache_title),
                        description = stringResource(R.string.setting_clear_cache_desc),
                        onClick = { viewModel.clearLyricsCache() },
                    )
                }
            }

            SettingsCategory.LIBRARY -> {
                item {
                    NavSettingRow(
                        title = stringResource(R.string.setting_excluded_folders_title),
                        description = stringResource(R.string.setting_excluded_folders_desc, settings.excludedFolders.size),
                        onClick = onOpenExcludedFolders,
                    )
                }
                item {
                    val options = listOf(0, 15, 30, 60)
                    DurationPickerRow(
                        title = stringResource(R.string.setting_min_duration_title, settings.minTrackDurationSec),
                        description = stringResource(R.string.setting_min_duration_desc),
                        options = options,
                        selected = settings.minTrackDurationSec,
                        onSelect = { sec -> viewModel.updateSettings { it.copy(minTrackDurationSec = sec) } },
                    )
                }
                item {
                    val rescanMsg = stringResource(R.string.banner_rescan_started)
                    NavSettingRow(
                        title = stringResource(R.string.setting_rescan_title),
                        description = stringResource(R.string.setting_rescan_desc),
                        onClick = { viewModel.scanLibrary(); viewModel.showBanner(rescanMsg) },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun ProbeReportSummary(report: AudioProbeReport) {
    val sup = stringResource(R.string.state_supported)
    val unsup = stringResource(R.string.state_unsupported)
    val ready = stringResource(R.string.state_ready)
    val missing = stringResource(R.string.state_not_found)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.probe_result_header, report.deviceModel, report.androidVersionLabel),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.probe_result_hal, report.halSampleRateHz, report.halFramesPerBuffer), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.probe_result_bp, report.api34BitPerfectStatus), style = MaterialTheme.typography.bodySmall)
        Text(
            stringResource(
                R.string.probe_result_direct,
                if (report.supportsDirectPcm24) sup else unsup,
                if (report.supportsDirectFloat) sup else unsup,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(stringResource(R.string.probe_result_offload, if (report.supportsOffload) sup else unsup), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.probe_result_oem_bypass, report.oemBypassStatus), style = MaterialTheme.typography.bodySmall)
        Text(
            stringResource(
                R.string.probe_result_uac,
                if (report.usbExclusiveDriverReady) ready else unsup,
                report.attachedUacDevicesCount,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(stringResource(R.string.probe_result_ffmpeg, if (report.ffmpegDecoderReady) ready else missing), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.probe_result_reasons_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        report.recommended.reasons.forEach { reason ->
            Text("· $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { haptics.tap(); onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = { haptics.tap(); onCheckedChange(it) })
    }
}

@Composable
private fun NavSettingRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Clean Infinity X / AOSP-style stepped capsule slider:
 * - Snaps strictly in 1-unit increments with crisp haptic feedback
 * - Shows "Value: X <unit> (Default)" at default, or "Value: X <unit>" + compact reset button when modified
 * - Minimalist - / + icons flanking an inset rounded capsule bar (no bulky knob or comb lines)
 */
@Composable
private fun SteppedPreferenceSlider(
    title: String,
    description: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    defaultValue: Int,
    unit: String,
    onChange: (Int) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    val totalSteps = (maxValue - minValue).coerceAtLeast(1)
    val clampedValue = value.coerceIn(minValue, maxValue)
    val currentValState by rememberUpdatedState(clampedValue)
    val onChangeState by rememberUpdatedState(onChange)

    val outerTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
    val tabularStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val insetDp = 4.dp
    val insetPx = with(androidx.compose.ui.platform.LocalDensity.current) { insetDp.toPx() }
    val innerHeightDp = 8.dp
    val innerHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { innerHeightDp.toPx() }

    val formattedVal = if (unit.isBlank()) "$clampedValue" else "$clampedValue $unit"
    val isDefault = clampedValue == defaultValue
    val valueLabel = if (isDefault) {
        stringResource(R.string.slider_value_default_fmt, formattedVal)
    } else {
        stringResource(R.string.slider_value_fmt, formattedVal)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = valueLabel,
                style = tabularStyle.merge(MaterialTheme.typography.bodyMedium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isDefault) {
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.click()
                            onChange(defaultValue)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.action_reset),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (description.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
        }
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val canDecrement = clampedValue > minValue
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canDecrement) {
                        val next = (clampedValue - 1).coerceAtLeast(minValue)
                        if (next != clampedValue) {
                            haptics.tick()
                            onChange(next)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "-1",
                    tint = if (canDecrement) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .height(28.dp)
                    .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1).toFloat() }
                    .pointerInput(minValue, maxValue) {
                        fun snapAndEmit(x: Float, prev: Int): Int {
                            val pad = insetPx + innerHeightPx / 2f
                            val usable = (trackWidthPx - pad * 2f).coerceAtLeast(1f)
                            val frac = ((x - pad) / usable).coerceIn(0f, 1f)
                            val snapped = (minValue + (frac * totalSteps).roundToInt()).coerceIn(minValue, maxValue)
                            if (snapped != prev) {
                                haptics.tick()
                                onChangeState(snapped)
                            }
                            return snapped
                        }
                        detectTapGestures { offset ->
                            snapAndEmit(offset.x, currentValState)
                        }
                    }
                    .pointerInput(minValue, maxValue) {
                        var lastStep by mutableIntStateOf(currentValState)
                        fun snapAndEmit(x: Float) {
                            val pad = insetPx + innerHeightPx / 2f
                            val usable = (trackWidthPx - pad * 2f).coerceAtLeast(1f)
                            val frac = ((x - pad) / usable).coerceIn(0f, 1f)
                            val snapped = (minValue + (frac * totalSteps).roundToInt()).coerceIn(minValue, maxValue)
                            if (snapped != lastStep) {
                                lastStep = snapped
                                haptics.tick()
                                onChangeState(snapped)
                            }
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                lastStep = currentValState
                                snapAndEmit(offset.x)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                snapAndEmit(change.position.x)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    val outerH = size.height
                    val outerR = outerH / 2f

                    // Outer dark rounded capsule track
                    drawRoundRect(
                        color = outerTrackColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width, outerH),
                        cornerRadius = CornerRadius(outerR, outerR),
                    )

                    // Inset active rounded capsule fill
                    val innerH = (outerH - insetPx * 2f).coerceAtLeast(4f)
                    val innerR = innerH / 2f
                    val maxInnerW = (size.width - insetPx * 2f).coerceAtLeast(innerH)
                    val frac = (clampedValue - minValue).toFloat() / totalSteps.toFloat()
                    val activeW = (innerH + (maxInnerW - innerH) * frac).coerceIn(innerH, maxInnerW)

                    drawRoundRect(
                        color = activeFillColor,
                        topLeft = Offset(insetPx, (outerH - innerH) / 2f),
                        size = Size(activeW, innerH),
                        cornerRadius = CornerRadius(innerR, innerR),
                    )
                }
            }

            val canIncrement = clampedValue < maxValue
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canIncrement) {
                        val next = (clampedValue + 1).coerceAtMost(maxValue)
                        if (next != clampedValue) {
                            haptics.tick()
                            onChange(next)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "+1",
                    tint = if (canIncrement) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DurationPickerRow(
    title: String,
    description: String,
    options: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { opt ->
                val label = if (opt == 0) stringResource(R.string.duration_off) else stringResource(R.string.duration_sec, opt)
                if (opt == selected) {
                    Button(onClick = { haptics.tap(); onSelect(opt) }) { Text(label) }
                } else {
                    OutlinedButton(onClick = { haptics.tap(); onSelect(opt) }) { Text(label) }
                }
            }
        }
    }
}

@Composable
private fun <T> EnumPickerRow(
    title: String,
    subtitle: String,
    selected: T,
    options: List<T>,
    labelOf: @Composable (T) -> String,
    descOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { haptics.tap(); open = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(labelOf(selected), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { haptics.tap(); onSelect(opt); open = false }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            RadioButton(selected = opt == selected, onClick = { haptics.tap(); onSelect(opt); open = false })
                            Column(Modifier.padding(start = 6.dp)) {
                                Text(labelOf(opt), fontWeight = FontWeight.SemiBold)
                                Text(descOf(opt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { haptics.tap(); open = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

private fun bottomActionPreviewIcon(action: PlayerBottomAction): ImageVector = when (action) {
    PlayerBottomAction.REPEAT_SHUFFLE -> Icons.Rounded.Repeat
    PlayerBottomAction.SLEEP_TIMER -> Icons.Rounded.Timer
    PlayerBottomAction.AUDIO_PATH -> Icons.Rounded.GraphicEq
    PlayerBottomAction.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    PlayerBottomAction.MORE -> Icons.Rounded.MoreHoriz
    PlayerBottomAction.LYRICS -> Icons.Rounded.Lyrics
    PlayerBottomAction.LYRICS_SOURCE -> Icons.Rounded.Subtitles
    PlayerBottomAction.SEARCH_LYRICS -> Icons.Rounded.Search
    PlayerBottomAction.AUDIO_OUTPUT -> Icons.Rounded.Headphones
    PlayerBottomAction.SETTINGS -> Icons.Rounded.Tune
}

@Composable
private fun BottomActionsSettingRow(
    selectedActions: List<PlayerBottomAction>,
    onUpdate: (List<PlayerBottomAction>) -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    var open by remember { mutableStateOf(false) }

    NavSettingRow(
        title = stringResource(R.string.setting_bottom_actions_title),
        description = stringResource(
            R.string.setting_bottom_actions_desc,
            selectedActions.size,
            MAX_PLAYER_BOTTOM_ACTIONS,
        ),
        onClick = { open = true },
    )

    if (open) {
        val inactiveActions = PlayerBottomAction.entries.filter { it !in selectedActions }
        val isDefault = selectedActions == DEFAULT_PLAYER_BOTTOM_ACTIONS

        AlertDialog(
            onDismissRequest = { open = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.bottom_actions_dialog_title),
                        modifier = Modifier.weight(1f),
                    )
                    if (!isDefault) {
                        IconButton(
                            onClick = {
                                haptics.click()
                                onUpdate(DEFAULT_PLAYER_BOTTOM_ACTIONS)
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = stringResource(R.string.action_reset),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.bottom_actions_dialog_hint, MAX_PLAYER_BOTTOM_ACTIONS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))

                    // Live bottom-bar spacing preview
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = if (selectedActions.size <= 3) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        selectedActions.forEach { act ->
                            Icon(
                                imageVector = bottomActionPreviewIcon(act),
                                contentDescription = stringResource(act.labelRes),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                    ) {
                        item {
                            Text(
                                stringResource(
                                    R.string.bottom_actions_section_active,
                                    selectedActions.size,
                                    MAX_PLAYER_BOTTOM_ACTIONS,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                        items(selectedActions.size) { idx ->
                            val act = selectedActions[idx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = bottomActionPreviewIcon(act),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(act.labelRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            haptics.tick()
                                            val next = selectedActions.toMutableList()
                                            val item = next.removeAt(idx)
                                            next.add(idx - 1, item)
                                            onUpdate(next)
                                        }
                                    },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        stringResource(R.string.bottom_actions_move_up),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < selectedActions.lastIndex) {
                                            haptics.tick()
                                            val next = selectedActions.toMutableList()
                                            val item = next.removeAt(idx)
                                            next.add(idx + 1, item)
                                            onUpdate(next)
                                        }
                                    },
                                    enabled = idx < selectedActions.lastIndex,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        stringResource(R.string.bottom_actions_move_down),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (selectedActions.size > 1) {
                                            haptics.tap()
                                            onUpdate(selectedActions.filterNot { it == act })
                                        }
                                    },
                                    enabled = selectedActions.size > 1,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        stringResource(R.string.bottom_actions_remove),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        if (inactiveActions.isNotEmpty()) {
                            item {
                                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                Text(
                                    stringResource(R.string.bottom_actions_section_available),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            items(inactiveActions) { act ->
                                val canAdd = selectedActions.size < MAX_PLAYER_BOTTOM_ACTIONS
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canAdd) {
                                            haptics.tap()
                                            onUpdate(selectedActions + act)
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = bottomActionPreviewIcon(act),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (canAdd) 0.9f else 0.38f
                                        ),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(act.labelRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(
                                            alpha = if (canAdd) 1f else 0.42f
                                        ),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(
                                        onClick = {
                                            haptics.tap()
                                            onUpdate(selectedActions + act)
                                        },
                                        enabled = canAdd,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            stringResource(R.string.bottom_actions_add),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { haptics.tap(); open = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}
