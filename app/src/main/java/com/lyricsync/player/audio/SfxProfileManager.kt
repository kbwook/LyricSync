package com.lyricsync.player.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.lyricsync.player.data.db.SfxProfileDao
import com.lyricsync.player.data.db.SfxProfileEntity
import com.lyricsync.player.data.model.AudioOutputDevice
import com.lyricsync.player.data.model.AudioOutputType
import com.lyricsync.player.data.model.DspSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * jetAudio+ 스타일 출력 기기별 음장 프로파일 자동 전환 매니저.
 * 스피커 / 유선 헤드폰 / USB 오디오 / 블루투스(기기별 개별 저장)를 감지하여
 * 기기 전환 시 Room DB에서 해당 음장 프로파일을 자동으로 로드·적용합니다.
 */
class SfxProfileManager(
    context: Context,
    private val sfxProfileDao: SfxProfileDao,
    private val gson: Gson = Gson()
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var deviceCallback: AudioDeviceCallback? = null

    @Volatile
    var separateBluetoothProfiles: Boolean = true

    fun detectCurrentOutputDevice(): AudioOutputDevice {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

        // 우선순위: 1) 블루투스 -> 2) USB 오디오 -> 3) 유선 헤드폰 -> 4) 내장 스피커
        val btDevice = outputs.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        }
        if (btDevice != null) {
            val productName = btDevice.productName?.toString()?.trim().orEmpty()
                .ifBlank { "Bluetooth Audio" }
            val key = if (separateBluetoothProfiles) {
                "bt:${productName.lowercase()}"
            } else {
                "bt:default"
            }
            return AudioOutputDevice(
                profileKey = key,
                displayName = "블루투스 · $productName",
                deviceType = AudioOutputType.BLUETOOTH
            )
        }

        val usbDevice = outputs.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_USB_HEADSET || info.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usbDevice != null) {
            val name = usbDevice.productName?.toString()?.trim().orEmpty().ifBlank { "USB DAC" }
            return AudioOutputDevice(
                profileKey = "usb:default",
                displayName = "USB 오디오 · $name",
                deviceType = AudioOutputType.USB_AUDIO
            )
        }

        val wiredDevice = outputs.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wiredDevice != null) {
            return AudioOutputDevice(
                profileKey = "wired:default",
                displayName = "유선 헤드폰",
                deviceType = AudioOutputType.WIRED_HEADPHONE
            )
        }

        return AudioOutputDevice(
            profileKey = "speaker:default",
            displayName = "내장 스피커",
            deviceType = AudioOutputType.SPEAKER
        )
    }

    fun startMonitoring(onOutputDeviceChanged: (AudioOutputDevice) -> Unit) {
        if (deviceCallback != null) return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                onOutputDeviceChanged(detectCurrentOutputDevice())
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                onOutputDeviceChanged(detectCurrentOutputDevice())
            }
        }
        deviceCallback = callback
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    }

    fun stopMonitoring() {
        deviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        deviceCallback = null
    }

    suspend fun loadProfile(device: AudioOutputDevice): DspSettings = withContext(Dispatchers.IO) {
        val entity = sfxProfileDao.getByKey(device.profileKey)
        if (entity != null) {
            runCatching { gson.fromJson(entity.settingsJson, DspSettings::class.java) }
                .getOrNull() ?: DspSettings()
        } else {
            DspSettings()
        }
    }

    suspend fun saveProfile(device: AudioOutputDevice, settings: DspSettings) = withContext(Dispatchers.IO) {
        // 트랙별 임시 ReplayGain 값은 프로파일에 저장하지 않음
        val clean = settings.copy(currentTrackReplayGainDb = null)
        sfxProfileDao.upsert(
            SfxProfileEntity(
                profileKey = device.profileKey,
                displayName = device.displayName,
                settingsJson = gson.toJson(clean)
            )
        )
    }
}
