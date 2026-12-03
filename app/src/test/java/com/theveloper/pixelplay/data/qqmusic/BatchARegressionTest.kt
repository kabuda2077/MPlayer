package com.theveloper.pixelplay.data.qqmusic

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.plugin.PluginAudioResolveResult
import com.theveloper.pixelplay.data.plugin.PluginAudioSourceValidator
import com.theveloper.pixelplay.data.stream.CloudStreamSecurity
import java.util.Base64
import org.junit.jupiter.api.Test

class BatchARegressionTest {

    @Test
    fun `qq base64 decoder preserves plain ASCII song and artist names`() {
        assertThat(decodeQqFieldBase64IfNeeded("Love")).isEqualTo("Love")
        assertThat(decodeQqFieldBase64IfNeeded("Coldplay")).isEqualTo("Coldplay")
        assertThat(decodeQqFieldBase64IfNeeded("1989")).isEqualTo("1989")
        assertThat(decodeQqFieldBase64IfNeeded("HOME")).isEqualTo("HOME")
        assertThat(decodeQqFieldBase64IfNeeded("Linkin")).isEqualTo("Linkin")
        assertThat(decodeQqFieldBase64IfNeeded("Taylor Swift")).isEqualTo("Taylor Swift")
    }

    @Test
    fun `qq base64 decoder still decodes genuine base64 UTF-8 titles`() {
        val encodedChinese = Base64.getEncoder().encodeToString("周杰伦 - 晴天".toByteArray(Charsets.UTF_8))
        assertThat(decodeQqFieldBase64IfNeeded(encodedChinese)).isEqualTo("周杰伦 - 晴天")
    }

    @Test
    fun `plugin validator accepts future unix-second expireAt timestamps`() {
        val nowMs = 1_800_000_000_000L
        val futureUnixSeconds = (nowMs / 1000L) + 3600L
        val result = PluginAudioResolveResult(
            url = "https://cdn.example.com/song.flac",
            expireAt = futureUnixSeconds
        )
        assertThat(PluginAudioSourceValidator.validate(result, now = nowMs)).isEqualTo(result)
    }

    @Test
    fun `cloud stream security rejects IPv6 private and CGNAT redirect targets`() {
        assertThat(CloudStreamSecurity.isSafeRemoteStreamUrl("http://[::1]/a.mp3", allowHttpWithoutHostAllowlist = true)).isFalse()
        assertThat(CloudStreamSecurity.isSafeRemoteStreamUrl("http://[fc00::1]/a.mp3", allowHttpWithoutHostAllowlist = true)).isFalse()
        assertThat(CloudStreamSecurity.isSafeRemoteStreamUrl("http://[fe80::1]/a.mp3", allowHttpWithoutHostAllowlist = true)).isFalse()
        assertThat(CloudStreamSecurity.isSafeRemoteStreamUrl("http://100.64.0.1/a.mp3", allowHttpWithoutHostAllowlist = true)).isFalse()
        assertThat(CloudStreamSecurity.isSafeRemoteStreamUrl("https://cdn.example.com/a.mp3")).isTrue()
    }
}
