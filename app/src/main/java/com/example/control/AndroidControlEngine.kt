package com.example.control

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val storageFreeGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val ramUsedPercent: Int = 0,
    val ramFreeMb: Long = 0,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors(),
    val torchOn: Boolean = false,
    val hasFlash: Boolean = false,
    val mediaVolumePercent: Int = 50
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class ContactMatch(
    val name: String,
    val phone: String
)

class AndroidControlEngine(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val _torchState = MutableStateFlow(false)
    val torchState: StateFlow<Boolean> = _torchState.asStateFlow()

    private val flashCameraId: String? by lazy {
        try {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    init {
        try {
            cameraManager?.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == flashCameraId) {
                        _torchState.value = enabled
                    }
                }
            }, null)
        } catch (_: Exception) {
        }
    }

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.totalBytes.toDouble()
        val availBytes = stat.availableBytes.toDouble()
        val gb = 1024.0 * 1024.0 * 1024.0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val ramUsedPct = if (memInfo.totalMem > 0) {
            (((memInfo.totalMem - memInfo.availMem).toDouble() / memInfo.totalMem) * 100).toInt()
        } else 0

        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15

        return DeviceTelemetry(
            batteryPercent = pct,
            isCharging = charging,
            storageFreeGb = (availBytes / gb).toFloat(),
            storageTotalGb = (totalBytes / gb).toFloat(),
            ramUsedPercent = ramUsedPct,
            ramFreeMb = memInfo.availMem / (1024L * 1024L),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            torchOn = _torchState.value,
            hasFlash = flashCameraId != null,
            mediaVolumePercent = (curVol * 100) / maxVol
        )
    }

    fun setTorch(enable: Boolean): Result<Boolean> {
        val id = flashCameraId ?: return Result.failure(IllegalStateException("No camera flash hardware detected on this device."))
        return try {
            cameraManager?.setTorchMode(id, enable)
            _torchState.value = enable
            Result.success(enable)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun adjustVolume(deltaSteps: Int): Int {
        val am = audioManager ?: return 0
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current + deltaSteps).coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
        return (next * 100) / max
    }

    fun muteMedia(): Int {
        val am = audioManager ?: return 0
        am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
        return 0
    }

    fun setVolumePercent(percent: Int): Int {
        val am = audioManager ?: return 0
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        return (target * 100) / max
    }

    fun listInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolveInfos
            .map {
                InstalledAppInfo(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launchAppByName(query: String): Result<String> {
        val q = query.trim().lowercase()
        val apps = listInstalledApps()
        val match = apps.firstOrNull { it.label.lowercase() == q }
            ?: apps.firstOrNull { it.label.lowercase().contains(q) }
            ?: apps.firstOrNull { it.packageName.lowercase().contains(q) }
            ?: return Result.failure(IllegalArgumentException("App '$query' was not found on this device."))

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return Result.failure(IllegalStateException("Cannot launch ${match.label}."))

        context.startActivity(launchIntent)
        return Result.success(match.label)
    }

    fun openSettingsScreen(action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openNotificationListenerSettings() {
        openSettingsScreen(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun openDisplaySettings() {
        openSettingsScreen(Settings.ACTION_DISPLAY_SETTINGS)
    }

    fun openBatteryOptimizationSettings() {
        openSettingsScreen(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun createAlarm(message: String, hour: Int = 7, minute: Int = 0): Boolean {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "JANI Alarm" })
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun searchContacts(query: String): List<ContactMatch> {
        val granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val results = mutableListOf<ContactMatch>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = if (query.isNotBlank()) "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?" else null
        val args = if (query.isNotBlank()) arrayOf("%$query%") else null

        context.contentResolver.query(uri, projection, selection, args, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC")?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && results.size < 25) {
                val name = cursor.getString(nameIdx) ?: continue
                val num = cursor.getString(numIdx) ?: continue
                results.add(ContactMatch(name, num))
            }
        }
        return results
    }

    fun openDialer(phoneOrQuery: String) {
        val resolvedNumber = if (phoneOrQuery.any { it.isDigit() }) {
            phoneOrQuery.filter { it.isDigit() || it == '+' }
        } else {
            searchContacts(phoneOrQuery).firstOrNull()?.phone ?: ""
        }
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$resolvedNumber")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openSmsComposer(phoneOrQuery: String, body: String) {
        val resolvedNumber = if (phoneOrQuery.any { it.isDigit() }) {
            phoneOrQuery.filter { it.isDigit() || it == '+' }
        } else {
            searchContacts(phoneOrQuery).firstOrNull()?.phone ?: ""
        }
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$resolvedNumber")
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getLocalProjectsDir(): File {
        val dir = File(context.filesDir, "JaniProjects")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun saveProjectFileLocally(fileName: String, content: String): File {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(getLocalProjectsDir(), safeName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun deleteLocalProjectFile(filePath: String): Boolean {
        return try {
            val file = File(filePath)
            if (file.exists()) file.delete() else true
        } catch (_: Exception) {
            false
        }
    }
}
