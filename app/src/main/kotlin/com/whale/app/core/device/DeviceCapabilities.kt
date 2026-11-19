package com.whale.app.core.device

import android.media.MediaCodecList
import javax.inject.Inject
import javax.inject.Singleton

interface DeviceCapabilities {
    /** True when the device has a hardware AV1 video decoder. */
    val av1HardwareDecoding: Boolean
}

@Singleton
class AndroidDeviceCapabilities @Inject constructor() : DeviceCapabilities {
    override val av1HardwareDecoding: Boolean by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
                !codec.isEncoder && codec.isHardwareAccelerated &&
                    codec.supportedTypes.any { it.equals("video/av01", ignoreCase = true) }
            }
        }.getOrDefault(false)
    }
}
