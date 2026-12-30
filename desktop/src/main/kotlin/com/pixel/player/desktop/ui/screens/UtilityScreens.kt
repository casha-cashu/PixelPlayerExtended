package com.pixel.player.desktop.ui.screens

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.EqualizerState
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.lyrics.DesktopExternalLyricsClient
import com.pixel.player.desktop.lyrics.DesktopGeminiLyricsClient
import java.awt.Desktop
import java.net.URI
import kotlin.math.roundToInt

@Composable
private fun utilityScrollbarStyle() = defaultScrollbarStyle().copy(
    unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
    hoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
    thickness = 6.dp
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    state: EqualizerState,
    mpvAvailable: Boolean,
    bottomInset: Dp = 24.dp,
    onChange: (EqualizerState) -> Unit
) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 20.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Эквалайзер (libmpv lavfi)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { onChange(state.copy(enabled = it)) }
                    )
                }
                if (!mpvAvailable) {
                    Spacer(Modifier.height(6.dp))
                    Text("libmpv недоступен — проверьте установку mpv.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqualizerState.PRESETS.forEach { (name, bands) ->
                        FilterChip(
                            selected = state.presetName == name,
                            onClick = { onChange(state.copy(enabled = true, presetName = name, bandsDb = bands)) },
                            label = { Text(name) },
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                        )
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Preamp", Modifier.width(64.dp), style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = state.preampDb,
                                onValueChange = { onChange(state.copy(preampDb = it)) },
                                valueRange = -12f..12f,
                                enabled = state.enabled,
                                modifier = Modifier.weight(1f)
                            )
                            Text(String.format("%+.1f dB", state.preampDb), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                        }
                        HorizontalDivider()
                        EqualizerState.LABELS.forEachIndexed { idx, label ->
                            val gain = state.bandsDb.getOrElse(idx) { 0f }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$label Hz", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = gain,
                                    onValueChange = { v ->
                                        val updated = state.bandsDb.toMutableList()
                                        while (updated.size < 10) updated.add(0f)
                                        updated[idx] = v
                                        onChange(state.copy(bandsDb = updated, presetName = "Custom"))
                                    },
                                    valueRange = -12f..12f,
                                    enabled = state.enabled,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(String.format("%+.1f dB", gain), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = utilityScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

@Composable
fun SyncScreen(
    deviceName: String,
    trackCount: Int,
    playlistCount: Int,
    allowRemoteDeletes: Boolean,
    bottomInset: Dp = 24.dp,
    onToggleAllowDeletes: (Boolean) -> Unit,
    onDeviceNameChange: (String) -> Unit
) {
    var nameDraft by remember(deviceName) { mutableStateOf(deviceName) }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 20.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sync, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Синхронизация по локальной сети (Этап 2)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Общий протокол :sync-protocol уже подключён. В следующем шаге добавим автообнаружение mDNS, PIN/QR-спаривание с Android, инкрементальный синк файлов/текстов/плейлистов/истории/настроек и продолжение воспроизведения.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Это устройство", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { nameDraft = it },
                                label = { Text("Имя устройства в Wi-Fi") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { onDeviceNameChange(nameDraft.trim().ifEmpty { "Linux PC" }) }, shape = CircleShape) {
                                Text("Сохранить")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Синхронизировать удаления файлов", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("По умолчанию выключено — удаления на одном устройстве не стирают библиотеку на другом.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = allowRemoteDeletes, onCheckedChange = onToggleAllowDeletes)
                        }
                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Готово к синку: $trackCount треков")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("$playlistCount плейлистов")
                            }
                        }
                    }
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = utilityScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

/**
 * Mobile-authentic Settings screen matching `alpha40_settings_root.png`:
 * colorful circular M3E category icon badges inside grouped rounded `24.dp` cards + `VerticalScrollbar`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: DesktopSettings,
    mpvAvailable: Boolean,
    mprisRegistered: Boolean,
    bottomInset: Dp = 24.dp,
    onAddFolder: (String) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onUpdateSettings: (DesktopSettings.() -> DesktopSettings) -> Unit
) {
    var folderDraft by remember { mutableStateOf("") }
    var showModelDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 20.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Настройки", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }

            // Folders
            item {
                SettingsCard(
                    title = "Папки медиатеки",
                    subtitle = "Локальные каталоги с аудиофайлами",
                    icon = Icons.Rounded.Folder,
                    badgeBg = Color(0xFF174E75),
                    badgeFg = Color(0xFFA6D8FF)
                ) {
                    settings.musicFolders.forEach { folder ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(folder, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveFolder(folder) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Удалить папку")
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = folderDraft,
                            onValueChange = { folderDraft = it },
                            placeholder = { Text("Добавить путь к папке с музыкой") },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onAddFolder(folderDraft); folderDraft = "" },
                            enabled = folderDraft.isNotBlank(),
                            shape = CircleShape,
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Добавить")
                        }
                    }
                }
            }

            // Theme
            item {
                SettingsCard(
                    title = "Оформление",
                    subtitle = "Тема, AMOLED и динамический HCT-цвет обложки",
                    icon = Icons.Rounded.Palette,
                    badgeBg = Color(0xFF5D3A4F),
                    badgeFg = Color(0xFFFFD8E7)
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            ExpressiveOptionPill(
                                label = when (mode) {
                                    ThemeMode.DARK -> "Тёмная"
                                    ThemeMode.LIGHT -> "Светлая"
                                    ThemeMode.AMOLED -> "AMOLED"
                                },
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateSettings { copy(themeMode = mode) } }
                            )
                        }
                    }
                    SwitchRow(
                        title = "Динамическая палитра обложки",
                        subtitle = "Цвета Material Color Utilities (HCT) подстраиваются под текущий трек",
                        checked = settings.dynamicPalette,
                        onCheckedChange = { onUpdateSettings { copy(dynamicPalette = it) } }
                    )
                }
            }

            // Lyrics display & 6 providers
            item {
                SettingsCard(
                    title = "Тексты песен",
                    subtitle = "Отображение, шрифт и 6 онлайн-источников",
                    icon = Icons.Rounded.Lyrics,
                    badgeBg = Color(0xFF563244),
                    badgeFg = Color(0xFFFFC5DE)
                ) {
                    SwitchRow("Показывать перевод", null, settings.showTranslation) {
                        onUpdateSettings { copy(showTranslation = it) }
                    }
                    SwitchRow("Локальная романизация (JP / ZH / KO)", null, settings.showRomanization) {
                        onUpdateSettings { copy(showRomanization = it) }
                    }
                    SwitchRow("Бэк-вокал", null, settings.showBackgroundVocals) {
                        onUpdateSettings { copy(showBackgroundVocals = it) }
                    }
                    SwitchRow("Размытие неактивных строк (Skia Blur)", null, settings.lyricsBlurEnabled) {
                        onUpdateSettings { copy(lyricsBlurEnabled = it) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Сила размытия: ${String.format("%.1f", settings.lyricsBlurStrength)}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(170.dp)
                        )
                        Slider(
                            value = settings.lyricsBlurStrength,
                            onValueChange = { onUpdateSettings { copy(lyricsBlurStrength = it) } },
                            valueRange = 1f..4f,
                            enabled = settings.lyricsBlurEnabled,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Выравнивание:", style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("left" to "Слева", "center" to "По центру", "right" to "Справа").forEach { (id, label) ->
                                ExpressiveOptionPill(
                                    label = label,
                                    selected = settings.lyricsAlignment == id,
                                    onClick = { onUpdateSettings { copy(lyricsAlignment = id) } }
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Размер текста: ${settings.lyricsFontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(170.dp))
                        Slider(
                            value = settings.lyricsFontSizeSp,
                            onValueChange = { onUpdateSettings { copy(lyricsFontSizeSp = it) } },
                            valueRange = 20f..38f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider()
                    Text("Источники онлайн-текстов (6)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val providers = listOf(
                        DesktopExternalLyricsClient.PROVIDER_LRCLIB to "LRCLIB — открытая база (обычный и построчный синк)",
                        DesktopExternalLyricsClient.PROVIDER_BETTER_LYRICS to "Better Lyrics — быстрый пословный TTML-синк",
                        DesktopExternalLyricsClient.PROVIDER_LYRICS_PLUS to "LyricsPlus — мультипровайдер с пословным синком",
                        DesktopExternalLyricsClient.PROVIDER_BINIMUM to "Binimum — зеркало синхронизированных текстов",
                        DesktopExternalLyricsClient.PROVIDER_LRCMUX to "LRCMUX — агрегатор Enhanced LRC",
                        DesktopExternalLyricsClient.PROVIDER_PAXSENIX to "Apple Music · Paxsenix — каталог TTML"
                    )
                    providers.forEach { (id, label) ->
                        SwitchRow(
                            title = label.substringBefore(" — "),
                            subtitle = label.substringAfter(" — "),
                            checked = id in settings.enabledLyricsProviders,
                            onCheckedChange = { enabled ->
                                onUpdateSettings {
                                    val next = if (enabled) enabledLyricsProviders + id else enabledLyricsProviders - id
                                    copy(enabledLyricsProviders = next)
                                }
                            }
                        )
                    }
                }
            }

            // Gemini AI translation
            item {
                SettingsCard(
                    title = "Перевод через Gemini AI",
                    subtitle = "Поющий перевод с учётом контекста трека",
                    icon = Icons.Rounded.AutoAwesome,
                    badgeBg = Color(0xFF473F77),
                    badgeFg = Color(0xFFE5DEFF)
                ) {
                    OutlinedTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { onUpdateSettings { copy(geminiApiKey = it) } },
                        placeholder = { Text("Gemini API Key") },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Модель Gemini", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(settings.geminiModel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedButton(onClick = { showModelDialog = true }, shape = CircleShape, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Выбрать")
                        }
                    }
                    OutlinedTextField(
                        value = settings.geminiTargetLanguage,
                        onValueChange = { onUpdateSettings { copy(geminiTargetLanguage = it) } },
                        placeholder = { Text("Язык перевода (например, Russian)") },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ризонинг:", style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DesktopGeminiLyricsClient.THINKING_LEVELS.forEach { lvl ->
                                ExpressiveOptionPill(
                                    label = lvl,
                                    selected = settings.geminiThinkingLevel.equals(lvl, ignoreCase = true),
                                    onClick = { onUpdateSettings { copy(geminiThinkingLevel = lvl) } }
                                )
                            }
                        }
                    }
                    SwitchRow("Веб-поиск Google для контекста трека", null, settings.geminiGoogleSearch) {
                        onUpdateSettings { copy(geminiGoogleSearch = it) }
                    }
                }
            }

            // System & About
            item {
                SettingsCard(
                    title = "Система и О приложении",
                    subtitle = "Состояние libmpv, MPRIS и версия",
                    icon = Icons.Rounded.Info,
                    badgeBg = Color(0xFF3E4A5C),
                    badgeFg = Color(0xFFCCE0FF)
                ) {
                    Text("Аудио движок: ${if (mpvAvailable) "libmpv (PipeWire) — готов" else "НЕ НАЙДЕН"}", style = MaterialTheme.typography.bodyMedium)
                    Text("Linux MPRIS (playerctl / Waybar): ${if (mprisRegistered) "активен" else "недоступен"}", style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider()
                    Text("PixelPlayer Extended Desktop v1.1.0", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Расширенный FOSS-форк PixelPlayer (@casha-cashu). Базовый FOSS-код: @lostf1sh. Оригинальная идея: @theovilardo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { runCatching { Desktop.getDesktop().browse(URI("https://github.com/casha-cashu/PixelPlayerExtended")) } },
                        shape = CircleShape,
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                    ) {
                        Text("GitHub: casha-cashu/PixelPlayerExtended")
                    }
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = utilityScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }

    if (showModelDialog) {
        val presets = DesktopGeminiLyricsClient.PRESET_MODELS
        var selected by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
        var custom by remember(settings.geminiModel) {
            mutableStateOf(if (presets.none { it.first == settings.geminiModel }) settings.geminiModel else "")
        }
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("Выбор модели Gemini") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    presets.forEach { (id, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                                selected = id
                                custom = ""
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected == id && custom.isEmpty(), onClick = { selected = id; custom = "" })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = custom,
                        onValueChange = { custom = it; if (it.isNotBlank()) selected = it.trim() },
                        label = { Text("Или введите название модели…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = custom.trim().ifEmpty { selected }
                    if (chosen.isNotBlank()) onUpdateSettings { copy(geminiModel = chosen) }
                    showModelDialog = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { showModelDialog = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun ExpressiveOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = if (selected) CircleShape else RoundedCornerShape(14.dp)
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = shape,
        color = bg,
        modifier = Modifier
            .clip(shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeFg: Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = badgeBg, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = badgeFg, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
