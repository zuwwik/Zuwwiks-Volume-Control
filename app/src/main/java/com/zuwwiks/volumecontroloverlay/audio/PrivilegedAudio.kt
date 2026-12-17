package com.zuwwiks.volumecontroloverlay.audio

import android.content.ComponentName
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.DeadObjectException
import android.os.IBinder
import java.lang.reflect.InvocationTargetException

internal class PrivilegedAudio {
    private val serviceClass = Class.forName("android.media.IAudioService")
    private val audio = service("audio", serviceClass)
    private val integer = Int::class.javaPrimitiveType!!
    private val deviceVolumes by lazy { DeviceVolumes() }
    private val getPlayers by lazy { serviceClass.getMethod("getActivePlaybackConfigurations") }
    private val playerApi = AudioPlaybackConfiguration::class.java
    private val getPlayerUid by lazy { playerApi.getMethod("getClientUid") }
    private val getPlayerId by lazy { playerApi.getMethod("getPlayerInterfaceId") }
    private val getPlayerState by lazy { playerApi.getMethod("getPlayerState") }
    private val playerStarted by lazy { playerApi.getField("PLAYER_STATE_STARTED").getInt(null) }
    private val playerPaused by lazy { playerApi.getField("PLAYER_STATE_PAUSED").getInt(null) }
    private val playerMute by lazy {
        try {
            playerApi.getMethod("getMutedBy") to playerApi.getField("MUTED_BY_CLIENT_VOLUME").getInt(null)
        } catch (_: NoSuchMethodException) {
            null
        } catch (_: NoSuchFieldException) {
            null
        }
    }
    private val mediaSessionApi by lazy { Class.forName("android.media.session.ISessionManager") }
    private val mediaSessions by lazy { service("media_session", mediaSessionApi) }
    private val controllerApi by lazy { Class.forName("android.media.session.ISessionController") }
    private val readStreamVolume by lazy { serviceClass.getMethod("getStreamVolume", integer) }
    private val writeStreamVolume by lazy {
        serviceClass.getMethod("setStreamVolume", integer, integer, integer, String::class.java)
    }
    private val ringerModeMethods by lazy {
        serviceClass.getMethod("getRingerModeInternal") to
            serviceClass.getMethod("setRingerModeInternal", integer, String::class.java)
    }
    private val readVolumePolicy by lazy {
        try {
            serviceClass.getMethod("getVolumePolicy")
        } catch (_: NoSuchMethodException) {
            null
        }
    }

    private fun service(name: String, api: Class<*>): Any {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, name)
        return Class.forName(api.name + "\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            ?: error("Android service is unavailable")
    }

    fun probe(feature: String): Boolean {
        when (feature) {
            "devices" -> deviceVolume(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "")
            "players" -> players()
            "silent" -> return supportsSilentMode()
            else -> error("Unknown feature")
        }
        return true
    }

    fun setRingerMode(mode: Int): Int {
        check(zenMode() == 0)
        if (mode == AudioManager.RINGER_MODE_SILENT) check(silentKeepsDnd())
        val (readMode, writeMode) = ringerModeMethods
        writeMode.invoke(audio, mode, "Zuwwiks Volume Control")
        return readMode.invoke(audio) as Int
    }

    private fun supportsSilentMode(): Boolean = try {
        ringerModeMethods.first.invoke(audio) is Int && zenMode() >= 0 && silentKeepsDnd()
    } catch (_: NoSuchMethodException) {
        false
    }

    private fun silentKeepsDnd(): Boolean {
        val getter = readVolumePolicy ?: return legacySilentKeepsDnd()
        val policy = getter.invoke(audio) ?: return false
        return !policy.javaClass.getField("doNotDisturbWhenSilent").getBoolean(policy)
    }

    private fun legacySilentKeepsDnd(): Boolean {
        val dump = ProcessBuilder("/system/bin/dumpsys", "-t", "2", "audio")
            .redirectErrorStream(true)
            .start()
        try {
            return dump.inputStream.bufferedReader().useLines { lines ->
                val policy = lines.firstOrNull { it.trimStart().startsWith("mVolumePolicy=") }
                policy != null && SILENT_POLICY.containsMatchIn(policy)
            }
        } finally {
            dump.destroy()
        }
    }

    private fun zenMode(): Int {
        val api = Class.forName("android.app.INotificationManager")
        return api.getMethod("getZenMode").invoke(service("notification", api)) as Int
    }

    fun deviceVolume(type: Int, address: String, value: Int? = null): Int = deviceVolumes.volume(type, address, value)

    fun setAssistantVolume(value: Int): Int = streamVolume(STREAM_ASSISTANT, value)

    private fun streamVolume(stream: Int, value: Int?): Int {
        if (value != null) writeStreamVolume.invoke(audio, stream, value, 0, "android")
        return readStreamVolume.invoke(audio, stream) as Int
    }

    private fun mediaPlayers(): List<AudioPlaybackConfiguration> =
        (getPlayers.invoke(audio) as List<*>).filterIsInstance<AudioPlaybackConfiguration>()
            .filter {
                val usage = it.audioAttributes.usage
                (usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME) &&
                    uid(it) >= FIRST_APP_UID
            }
            .filter {
                val state = getPlayerState.invoke(it) as Int
                state == playerStarted || state == playerPaused
            }

    fun players(): List<String> = mediaPlayers().groupBy(::uid).toSortedMap().map { (uid, players) ->
        val (started, paused) = players.partition { getPlayerState.invoke(it) == playerStarted }
        val muted = playerMute?.let { (getMutedBy, flag) ->
            started.ifEmpty { players }.all { (getMutedBy.invoke(it) as Int) and flag != 0 }
        } ?: false
        AppPlayback(uid, muted, started.map(::playerId), paused.map(::playerId)).encode()
    }

    fun nowPlaying(): String? {
        val sessions = try {
            mediaSessionApi.getMethod("getSessions", ComponentName::class.java, integer, String::class.java)
                .invoke(mediaSessions, null, -2, null)
        } catch (_: NoSuchMethodException) {
            mediaSessionApi.getMethod("getSessions", ComponentName::class.java, integer)
                .invoke(mediaSessions, null, -2)
        } as List<*>
        val getController = MediaSession.Token::class.java.getMethod("getBinder")
        val state = controllerApi.getMethod("getPlaybackState")
        val packageName = controllerApi.getMethod("getPackageName")
        return sessions.firstNotNullOfOrNull { token ->
            try {
                val controller = getController.invoke(token)
                val playback = state.invoke(controller) as? PlaybackState
                if (playback?.state == PlaybackState.STATE_PLAYING) {
                    packageName.invoke(controller) as? String
                } else {
                    null
                }
            } catch (error: InvocationTargetException) {
                if (error.targetException !is DeadObjectException) throw error
                null
            }
        }
    }

    private fun uid(player: AudioPlaybackConfiguration): Int = getPlayerUid.invoke(player) as Int
    private fun playerId(player: AudioPlaybackConfiguration): Int = getPlayerId.invoke(player) as Int

    fun setPlayerVolume(uid: Int, gain: Int): List<String> = buildList {
        for (player in mediaPlayers()) {
            if (uid(player) != uid) continue
            val proxy = playerApi.getMethod("getPlayerProxy").invoke(player) ?: continue
            try {
                proxy.javaClass.getMethod("setVolume", Float::class.javaPrimitiveType)
                    .invoke(proxy, gain / 100f)
                add(playerId(player).toString())
            } catch (error: InvocationTargetException) {
                if (error.targetException.cause !is DeadObjectException) throw error
            }
        }
    }

    private companion object {
        const val MAC_ADDRESS_LENGTH = 17
        const val MASKED_MAC_PREFIX = "XX:XX:XX:XX:"
        val SILENT_POLICY = Regex("""[\[,]\s*doNotDisturbWhenSilent\s*=\s*false\s*(?=[,\]])""")
    }

    private inner class DeviceVolumes {
        private val volumeInfo = Class.forName("android.media.VolumeInfo")
        private val volumeBuilder = Class.forName("android.media.VolumeInfo\$Builder")
        private val deviceAttributes = Class.forName("android.media.AudioDeviceAttributes")
        private val getDeviceVolume = serviceClass.getMethod(
            "getDeviceVolume",
            volumeInfo,
            deviceAttributes,
            String::class.java
        )
        private val setDeviceVolume = try {
            serviceClass.getMethod("setVolumeForDevice", volumeInfo, deviceAttributes, String::class.java)
        } catch (_: NoSuchMethodException) {
            serviceClass.getMethod("setDeviceVolume", volumeInfo, deviceAttributes, String::class.java)
        }
        private val mediaAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        private val mediaRoutes by lazy {
            serviceClass.methods.firstOrNull {
                it.name == "getDevicesForAttributes" &&
                    it.parameterTypes.contentEquals(arrayOf(AudioAttributes::class.java))
            }
        }
        private val routeType = deviceAttributes.getMethod("getType")
        private val routeAddress = deviceAttributes.getMethod("getAddress")
        private val outputRole by lazy { deviceAttributes.getField("ROLE_OUTPUT").getInt(null) }
        private val createDevice by lazy { deviceAttributes.getConstructor(integer, integer, String::class.java) }
        private val createVolume by lazy { volumeBuilder.getConstructor(integer) }
        private val setIndex by lazy { volumeBuilder.getMethod("setVolumeIndex", integer) }
        private val setMuted by lazy { volumeBuilder.getMethod("setMuted", Boolean::class.javaPrimitiveType) }
        private val buildVolume by lazy { volumeBuilder.getMethod("build") }
        private val getIndex by lazy { volumeInfo.getMethod("getVolumeIndex") }

        fun volume(type: Int, address: String, value: Int? = null): Int {
            val routes = (mediaRoutes?.invoke(audio, mediaAttributes) as? List<*>).orEmpty()
            val output = routes.singleOrNull { route ->
                route != null &&
                    routeType.invoke(route) == type &&
                    matchesDeviceAddress(address, routeAddress.invoke(route) as String)
            }
            val media = AudioManager.STREAM_MUSIC
            if (output != null && routes.size == 1) {
                return streamVolume(media, value)
            }
            val attributes = output ?: createDevice.newInstance(outputRole, type, address)
            val indexBuilder = createVolume.newInstance(media)
            if (value != null) {
                setIndex.invoke(indexBuilder, value)
                if (output != null) setMuted.invoke(indexBuilder, value == 0)
            }
            val info = buildVolume.invoke(indexBuilder)
            if (value != null) setDeviceVolume.invoke(audio, info, attributes, "android")
            val result = getDeviceVolume.invoke(audio, info, attributes, "android")
            return getIndex.invoke(result) as Int
        }

        private fun matchesDeviceAddress(visible: String, actual: String): Boolean =
            visible.equals(actual, ignoreCase = true) ||
                (
                    visible.length == MAC_ADDRESS_LENGTH &&
                        actual.length == MAC_ADDRESS_LENGTH &&
                        visible.startsWith(MASKED_MAC_PREFIX, ignoreCase = true) &&
                        visible.substring(MASKED_MAC_PREFIX.length).equals(
                            actual.substring(MASKED_MAC_PREFIX.length),
                            ignoreCase = true
                        )
                    )
    }
}
