package com.voiceconnect.core

import com.voiceconnect.core.call.AgoraToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vectors from Agora's own AccessToken2 tests (AgoraIO/Tools). */
class AgoraTokenTest {
    private val appId = "970CA35de60c44645bbae8a215061b33"
    private val cert = "5CFd2fd1755d40ecb72977518be15d3b"
    private val channel = "7d72365eb983485397e3e3f9d460bdda"

    @Test fun rtcWithUid() = assertEquals(
        "007eJxTYBBbsMMnKq7p9Hf/HcIX5kce9b518kCiQgSr5Zrp4X1Tu6UUGCzNDZwdjU1TUs0Mkk1MzExMk5ISUy0SjQxNDcwMk4yN3b8IMEQwMTAwMoAwBIL4CgzmKeZGxmamqUmWFsYmFqbGluapxqnGaZYpJmYGSSkpiVwMRhYWRsYmhkbmxgDCaiTj",
        AgoraToken.rtcJoinOnly(appId, cert, channel, "2882341273", 600, 1111111, 1),
    )

    @Test fun rtcAnyUid() = assertEquals(
        "007eJxTYLhzZP08Lxa1Pg57+TcXb/3cZ3wi4V6kbpbOog0G2dOYk20UGCzNDZwdjU1TUs0Mkk1MzExMk5ISUy0SjQxNDcwMk4yN3b8IMEQwMTAwMoAwBIL4CgzmKeZGxmamqUmWFsYmFqbGluapxqnGaZYpJmYGSSkpiQwMADacImo=",
        AgoraToken.rtcJoinOnly(appId, cert, channel, "", 600, 1111111, 1),
    )

    @Test fun rtm() = assertEquals(
        "007eJxTYOCdJftjyTM2zxW6Xhm/5T0j5LdcUt/xYVt48fb5Mp3PX9coMFiaGzg7GpumpJoZJJuYmJmYJiUlplokGhmaGpgZJhkbu38RYIhgYmBgZABhJiBmBPM5GUpSi0viS4tTiwBZVh6A",
        AgoraToken.rtmLoginOnly(appId, cert, "test_user", 600, 1111111, 1),
    )

    @Test fun certificateCheck() {
        assertTrue(AgoraToken.isCertificate(cert))
        assertTrue(!AgoraToken.isCertificate("abc"))
    }
}
