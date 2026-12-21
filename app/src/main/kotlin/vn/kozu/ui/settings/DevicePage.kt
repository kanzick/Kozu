package vn.kozu.ui.settings

import android.os.Environment
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import kotlin.math.roundToInt
import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import vn.kozu.ui.components.Surface
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.os.StatFs
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.kozu.R
import vn.kozu.data.update.UpdateChecker
import vn.kozu.util.AppStrings

internal data class DeviceEntry(
    val icon: ImageVector,
    val title: String,
    val value: String,
    val description: String? = null,
)

internal data class FormatSupport(
    val label: String,
    val supported: Boolean,
    val hardware: Boolean,
)

internal data class DeviceReport(
    val playback: List<DeviceEntry>,
    val decoders: List<DeviceEntry>,
    val memory: List<DeviceEntry>,
    val storage: List<DeviceEntry>,
    val app: List<DeviceEntry>,
    val formats: List<FormatSupport>,
    val hardwareDecoders: Int,
    val softwareDecoders: Int,
    val deviceUsed: Float,
    val appFootprint: Float,
    val offload: List<String>,
    val outputs: List<String>,
)

@Composable
fun DevicePage(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<DeviceReport?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { report = withContext(Dispatchers.Default) { readDeviceReport(context) } }

    SettingsScaffold(
        title = stringResource(R.string.device_capabilities),
        onBack = onBack,
        onRefresh = { report = withContext(Dispatchers.Default) { readDeviceReport(context) } },
    ) {
        report?.let { data ->
            DeviceHero(data)
            DeviceCard(Icons.Rounded.Storage, stringResource(R.string.storage)) {
                TileGrid(data.storage)
                Spacer(Modifier.height(8.dp))
                ProgressReadout(
                    stringResource(R.string.device_app_footprint),
                    data.appFootprint,
                    MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                ProgressReadout(
                    stringResource(R.string.device_used),
                    data.deviceUsed,
                    MaterialTheme.colorScheme.secondary,
                )
            }
            DeviceCard(Icons.Rounded.Speaker, stringResource(R.string.settings_playback_path)) {
                TileGrid(data.playback)
                Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.device_offload_formats))
                ChipRow(data.offload, stringResource(R.string.device_none_detected))
                Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.device_outputs))
                ChipRow(data.outputs, stringResource(R.string.device_none_detected))
            }
            DeviceCard(
                Icons.Rounded.GraphicEq,
                stringResource(R.string.device_format_compatibility),
            ) {
                data.formats.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { FormatTile(it, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            DeviceCard(Icons.Rounded.Memory, stringResource(R.string.settings_memory)) {
                TileGrid(data.memory)
            }
            DeviceCard(Icons.Rounded.Info, stringResource(R.string.settings_app_device)) {
                TileGrid(data.app)
            }
        }
        SettingsSection(title = null) {
            action(
                Setting.RESET_SETTINGS,
                label = AppStrings.get(R.string.reset),
                destructive = true,
            ) {
                confirmReset = true
            }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = AppStrings.get(R.string.reset_all_settings_text),
            text = AppStrings.get(R.string.every_preference_returns_to_its_default_value_your_o),
            action = AppStrings.get(R.string.reset),
            onConfirm = {
                confirmReset = false
                viewModel.save { resetAll() }
            },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun DeviceHero(data: DeviceReport) {
    val colors = MaterialTheme.colorScheme
    val supported = data.formats.count { it.supported }
    val ready = data.formats.take(3).all { it.supported }
    val container = if (ready) colors.primaryContainer else colors.errorContainer
    val content = if (ready) colors.onPrimaryContainer else colors.onErrorContainer
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(32.dp),
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = content.copy(alpha = 0.14f),
                    contentColor = content,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    stringResource(
                        if (ready) R.string.device_ready else R.string.device_limited,
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat("$supported", stringResource(R.string.device_formats), content, Modifier.weight(1f))
                HeroStat(
                    "${data.hardwareDecoders}",
                    stringResource(R.string.device_hw_decoders),
                    content,
                    Modifier.weight(1f),
                )
                HeroStat(
                    "${data.softwareDecoders}",
                    stringResource(R.string.device_sw_decoders),
                    content,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String, content: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = content.copy(alpha = 0.12f),
        contentColor = content,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DeviceCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun TileGrid(entries: List<DeviceEntry>) {
    entries.chunked(2).forEach { pair ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pair.forEach { InfoTile(it, Modifier.weight(1f).fillMaxHeight()) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun InfoTile(entry: DeviceEntry, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                entry.value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            entry.description?.let {
                Spacer(Modifier.height(2.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FormatTile(support: FormatSupport, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    support.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(
                        when {
                            !support.supported -> R.string.device_decoder_none
                            support.hardware -> R.string.device_decoder_hardware
                            else -> R.string.device_decoder_software
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = if (support.supported) colors.primaryContainer else colors.errorContainer,
                contentColor =
                    if (support.supported) colors.onPrimaryContainer else colors.onErrorContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (support.supported) Icons.Rounded.Check else Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private fun yesNo(value: Boolean) =
    if (value) AppStrings.get(R.string.s_yes) else AppStrings.get(R.string.s_no)

internal fun readDeviceReport(context: Context): DeviceReport {
    val appContext = context.applicationContext
    val decoderInfos = audioDecoders()
    val hardware = decoderInfos.count { isHardware(it) }
    return DeviceReport(
        playback = playbackEntries(appContext),
        decoders = decoderEntries(),
        memory = memoryEntries(appContext),
        storage = storageEntries(appContext),
        app = appEntries(appContext),
        formats = formatSupport(decoderInfos),
        hardwareDecoders = hardware,
        softwareDecoders = decoderInfos.size - hardware,
        deviceUsed = deviceUsedFraction(),
        appFootprint = appFootprintFraction(appContext),
        offload = offloadFormats(),
        outputs = outputNames(appContext),
    )
}

private fun deviceUsedFraction(): Float =
    try {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes.toFloat()
        if (total > 0f) (1f - stat.availableBytes / total).coerceIn(0f, 1f) else 0f
    } catch (_: Exception) {
        0f
    }

private fun appFootprintFraction(context: Context): Float =
    try {
        val total = StatFs(Environment.getDataDirectory().path).totalBytes.toFloat()
        val used =
            listOfNotNull(context.filesDir, context.cacheDir, context.externalCacheDir).sumOf { dir ->
                dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
        if (total > 0f) (used / total).coerceIn(0f, 1f) else 0f
    } catch (_: Exception) {
        0f
    }

private fun offloadFormats(): List<String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
    val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    val candidates = buildList {
        add("MP3" to AudioFormat.ENCODING_MP3)
        add("AAC" to AudioFormat.ENCODING_AAC_LC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add("Opus" to AudioFormat.ENCODING_OPUS)
    }
    return candidates
        .filter { (_, encoding) ->
            try {
                val format =
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(44100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                AudioManager.isOffloadedPlaybackSupported(format, attributes)
            } catch (_: Exception) {
                false
            }
        }
        .map { it.first }
}

private fun outputNames(context: Context): List<String> =
    try {
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        manager
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .map { device ->
                val name = device.productName?.toString().orEmpty().ifBlank { Build.MODEL }
                name
            }
            .distinct()
            .take(5)
    } catch (_: Exception) {
        emptyList()
    }

private fun audioDecoders(): List<MediaCodecInfo> =
    try {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
            !it.isEncoder &&
                it.supportedTypes.any { type -> type.startsWith("audio/", ignoreCase = true) }
        }
    } catch (_: Exception) {
        emptyList()
    }

private fun formatSupport(decoders: List<MediaCodecInfo>): List<FormatSupport> =
    listOf(
            "MP3" to "audio/mpeg",
            "AAC" to "audio/mp4a-latm",
            "Opus" to "audio/opus",
            "Vorbis" to "audio/vorbis",
            "FLAC" to "audio/flac",
            "WAV" to "audio/raw",
            "ALAC" to "audio/alac",
            "AC3" to "audio/ac3",
            "E-AC3" to "audio/eac3",
            "AMR-NB" to "audio/3gpp",
            "AMR-WB" to "audio/amr-wb",
            "DTS" to "audio/vnd.dts",
        )
        .map { (label, mime) ->
            val matching =
                decoders.filter { info ->
                    info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
            FormatSupport(label, matching.isNotEmpty(), matching.any { isHardware(it) })
        }

private fun playbackEntries(context: Context): List<DeviceEntry> {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val packages = context.packageManager
    val sampleRate = audio.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
    val frames = audio.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
    val latencyMs =
        if (sampleRate != null && frames != null) {
            val rate = sampleRate.toIntOrNull()
            val count = frames.toIntOrNull()
            if (rate != null && rate > 0 && count != null)
                AppStrings.get(R.string.ms_per_buffer, "%.1f".format(count * 1000f / rate))
            else null
        } else {
            null
        }
    val floatSupported =
        try {
            AudioTrack.getMinBufferSize(
                48_000,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT,
            ) > 0
        } catch (_: Exception) {
            false
        }
    val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val current = devices.minByOrNull { devicePriority(it.type) }
    return listOf(
        DeviceEntry(
            Icons.Rounded.Speed,
            AppStrings.get(R.string.s_output_sample_rate),
            sampleRate?.let { "$it Hz" } ?: AppStrings.get(R.string.unknown),
        ),
        DeviceEntry(
            Icons.Rounded.Tune,
            AppStrings.get(R.string.s_frames_per_buffer),
            frames ?: AppStrings.get(R.string.unknown),
            latencyMs,
        ),
        DeviceEntry(
            Icons.Rounded.Bolt,
            AppStrings.get(R.string.s_low_latency_audio),
            yesNo(packages.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY)),
        ),
        DeviceEntry(
            Icons.Rounded.Bolt,
            AppStrings.get(R.string.s_pro_audio),
            yesNo(packages.hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO)),
        ),
        DeviceEntry(
            Icons.Rounded.Memory,
            AppStrings.get(R.string.s_hardware_offload),
            offloadSupport(audio),
            AppStrings.get(R.string.s_offloaded_decoding_of_compressed_audio),
        ),
        DeviceEntry(
            Icons.Rounded.HighQuality,
            AppStrings.get(R.string.s_float_pcm_output),
            yesNo(floatSupported),
            AppStrings.get(R.string.s_needed_for_hi_fi_mode),
        ),
        DeviceEntry(
            Icons.Rounded.Headphones,
            AppStrings.get(R.string.s_current_output),
            current?.let { deviceName(it) } ?: AppStrings.get(R.string.s_none),
            devices.takeIf { it.size > 1 }?.joinToString(", ") { deviceName(it) },
        ),
    )
}

private fun offloadSupport(audio: AudioManager): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return AppStrings.get(R.string.unknown)
    val attributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    val supported =
        listOf(AudioFormat.ENCODING_MP3, AudioFormat.ENCODING_AAC_LC).filter { encoding ->
            try {
                val format =
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(44_100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                AudioManager.isOffloadedPlaybackSupported(format, attributes)
            } catch (_: Exception) {
                false
            }
        }
    return if (supported.isEmpty()) AppStrings.get(R.string.s_no)
    else AppStrings.get(R.string.s_yes)
}

private fun devicePriority(type: Int): Int =
    when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 0
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> 1
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> 2
        AudioDeviceInfo.TYPE_HDMI -> 3
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 4
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> 5
        else -> 6
    }

private fun deviceName(device: AudioDeviceInfo): String {
    val type =
        when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AppStrings.get(R.string.s_bluetooth_call)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AppStrings.get(R.string.s_wired_headphones)
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> AppStrings.get(R.string.s_wired_headset)
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> AppStrings.get(R.string.s_usb_audio)
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AppStrings.get(R.string.s_speaker)
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AppStrings.get(R.string.s_earpiece)
            else -> AppStrings.get(R.string.s_audio_output)
        }
    val product = device.productName?.toString().orEmpty()
    return if (product.isBlank() || product == Build.MODEL) type else "$type ($product)"
}

private fun decoderEntries(): List<DeviceEntry> {
    val decoders =
        try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
                !it.isEncoder &&
                    it.supportedTypes.any { type -> type.startsWith("audio/", ignoreCase = true) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    val hardware = decoders.count { isHardware(it) }
    val software = decoders.size - hardware
    val formats =
        listOf(
            "MP3" to "audio/mpeg",
            "AAC" to "audio/mp4a-latm",
            "Opus" to "audio/opus",
            "Vorbis" to "audio/vorbis",
            "FLAC" to "audio/flac",
        )
    return buildList {
        add(
            DeviceEntry(
                Icons.Rounded.GraphicEq,
                AppStrings.get(R.string.settings_audio_decoders),
                "${decoders.size}",
                AppStrings.get(R.string.s_hardware_software, hardware, software),
            ),
        )
        formats.forEach { (label, mime) ->
            val matching = decoders.filter { info ->
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
            val value =
                when {
                    matching.isEmpty() -> AppStrings.get(R.string.s_no)
                    matching.any { isHardware(it) } -> AppStrings.get(R.string.s_hardware)
                    else -> AppStrings.get(R.string.s_software)
                }
            add(
                DeviceEntry(
                    Icons.Rounded.MusicNote,
                    AppStrings.get(R.string.s_decoding, label),
                    value,
                    matching.firstOrNull()?.name,
                ),
            )
        }
    }
}

private fun isHardware(info: MediaCodecInfo): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        info.isHardwareAccelerated && !info.isSoftwareOnly
    } else {
        val name = info.name.lowercase()
        !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains(".sw.")
    }

private fun memoryEntries(context: Context): List<DeviceEntry> {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    val runtime = Runtime.getRuntime()
    return listOf(
        DeviceEntry(
            Icons.Rounded.Memory,
            AppStrings.get(R.string.s_total_ram),
            formatBytes(info.totalMem),
        ),
        DeviceEntry(
            Icons.Rounded.Memory,
            AppStrings.get(R.string.s_available_ram),
            formatBytes(info.availMem),
            if (info.lowMemory) AppStrings.get(R.string.s_the_system_reports_low_memory)
            else AppStrings.get(R.string.s_low_memory_threshold, formatBytes(info.threshold)),
        ),
        DeviceEntry(
            Icons.Rounded.Memory,
            AppStrings.get(R.string.s_app_heap),
            AppStrings.get(
                R.string.s_used,
                formatBytes(runtime.totalMemory() - runtime.freeMemory()),
            ),
            AppStrings.get(
                R.string.s_limit_mb_up_to_mb_with_large_heap,
                manager.memoryClass,
                manager.largeMemoryClass,
            ),
        ),
    )
}

private fun storageEntries(context: Context): List<DeviceEntry> {
    val stats =
        try {
            StatFs(context.filesDir.absolutePath)
        } catch (_: Exception) {
            null
        }
    val total = stats?.totalBytes ?: 0L
    val free = stats?.availableBytes ?: 0L
    val cache = directorySize(context.cacheDir)
    val files = directorySize(context.filesDir)
    return listOf(
        DeviceEntry(
            Icons.Rounded.Storage,
            AppStrings.get(R.string.s_free_storage),
            formatBytes(free),
            AppStrings.get(R.string.s_of_total, formatBytes(total)),
        ),
        DeviceEntry(
            Icons.Rounded.Storage,
            AppStrings.get(R.string.s_app_data),
            formatBytes(files),
            AppStrings.get(R.string.s_downloaded_songs_and_saved_files),
        ),
        DeviceEntry(
            Icons.Rounded.Storage,
            AppStrings.get(R.string.s_app_cache),
            formatBytes(cache),
            AppStrings.get(R.string.s_streams_artwork_and_temporary_files),
        ),
    )
}

private fun directorySize(directory: File): Long =
    try {
        directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    } catch (_: Exception) {
        0L
    }

private fun appEntries(context: Context): List<DeviceEntry> {
    val code =
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.longVersionCode.toString()
        } catch (_: Exception) {
            "?"
        }
    return listOf(
        DeviceEntry(
            Icons.Rounded.Info,
            "Kozu",
            UpdateChecker.installedVersion(context),
            AppStrings.get(R.string.s_build, code),
        ),
        DeviceEntry(
            Icons.Rounded.Android,
            "Android",
            Build.VERSION.RELEASE,
            AppStrings.get(R.string.s_api, Build.VERSION.SDK_INT),
        ),
        DeviceEntry(
            Icons.Rounded.DeveloperBoard,
            AppStrings.get(R.string.device),
            Build.MODEL,
            Build.MANUFACTURER,
        ),
        DeviceEntry(
            Icons.Rounded.DeveloperBoard,
            AppStrings.get(R.string.s_cpu_architecture),
            Build.SUPPORTED_ABIS.firstOrNull() ?: AppStrings.get(R.string.unknown),
            Build.SUPPORTED_ABIS.joinToString(", "),
        ),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
private fun ChipRow(items: List<String>, emptyText: String) {
    if (items.isEmpty()) {
        Text(
            emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        return
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    item,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ProgressReadout(label: String, fraction: Float, color: Color) {
    val shown = fraction.coerceIn(0f, 1f)
    val percent =
        if (shown > 0f && shown < 0.01f) "<1%" else "${(shown * 100f).roundToInt()}%"
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(percent, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier.fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier.fillMaxWidth(shown.coerceAtLeast(0.03f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
