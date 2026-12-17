package io.pureg.cleanyourtv.cleanyourtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteDeviceVitalsTest {

    @Test
    fun `parses df, meminfo, uptime and global settings cleanly`() {
        val df = """
            Filesystem     1K-blocks    Used Available Use% Mounted on
            /dev/block/dm-5  11543552 3845120   7698432  34% /data
        """.trimIndent()
        assertEquals(11543552L to 7698432L, RemoteDeviceVitalsParser.parseDfDataOutput(df))

        val mem = """
            MemTotal:        2048000 kB
            MemFree:          200000 kB
            MemAvailable:     912000 kB
        """.trimIndent()
        assertEquals(2048000L to 912000L, RemoteDeviceVitalsParser.parseMemInfoOutput(mem))

        assertEquals(12345L, RemoteDeviceVitalsParser.parseUptimeSeconds("12345.67 45678.90"))
        assertEquals("0.5", RemoteDeviceVitalsParser.normalizeAnimationScale("0.5"))
        assertEquals("0", RemoteDeviceVitalsParser.normalizeAnimationScale("0.0"))
        assertEquals("1", RemoteDeviceVitalsParser.normalizeAnimationScale("null"))
    }

    @Test
    fun `parses shared storage volume and used fractions`() {
        val shared = """
            Filesystem     1K-blocks    Used Available Use% Mounted on
            /dev/block/dm-6  23068672 12345678  10722994  54% /storage/emulated/0
        """.trimIndent()
        assertEquals(23068672L to 10722994L, RemoteDeviceVitalsParser.parseDfDataOutput(shared))

        val vitals = DeviceVitals(
            storageTotalKb = 100L,
            storageAvailableKb = 25L,
            sharedStorageTotalKb = 200L,
            sharedStorageAvailableKb = 50L,
        )
        assertEquals(0.75f, vitals.storageUsedFraction, 0.001f)
        assertEquals(0.75f, vitals.sharedStorageUsedFraction, 0.001f)
    }

    @Test
    fun `parses proc stat and net dev defensively`() {
        val stat = """
            cpu  100 20 30 800 50 0 10 0 0 0
            cpu0 50 10 15 400 25 0 5 0 0 0
        """.trimIndent()
        val cpu = RemoteDeviceVitalsParser.parseProcStatOutput(stat)
        assertEquals(1010L, cpu.totalTicks)
        assertEquals(850L, cpu.idleTicks)
        assertEquals(15.84f, cpu.usagePercent!!, 0.01f)
        assertEquals(CpuLoadSnapshot(), RemoteDeviceVitalsParser.parseProcStatOutput(""))
        assertEquals(
            CpuLoadSnapshot(),
            RemoteDeviceVitalsParser.parseProcStatOutput("cpu  1 2"),
        )

        val net = """
            Inter-|   Receive                                                |  Transmit
             face |bytes    packets errs drop fifo frame compressed multicast|bytes    packets errs drop fifo colls carrier compressed
                lo: 1000 10 0 0 0 0 0 0 2000 20 0 0 0 0 0 0
              wlan0: 5000 50 0 0 0 0 0 0 6000 60 0 0 0 0 0 0
              broken line without colon
        """.trimIndent()
        val interfaces = RemoteDeviceVitalsParser.parseProcNetDevOutput(net)
        assertEquals(2, interfaces.size)
        assertEquals("lo", interfaces[0].name)
        assertEquals(1000L, interfaces[0].rxBytes)
        assertEquals(2000L, interfaces[0].txBytes)
        assertEquals("wlan0", interfaces[1].name)
        assertTrue(RemoteDeviceVitalsParser.parseProcNetDevOutput("").isEmpty())
    }

    @Test
    fun `parses dumpsys audio hdmi and bluetooth`() {
        val audio = """
            AudioManager:
              mode: MODE_NORMAL
              isMusicActive: true
              STREAM_MUSIC:
                streamVolume=12
                muted=false
        """.trimIndent()
        val audioState = RemoteDeviceVitalsParser.parseDumpsysAudioOutput(audio)
        assertEquals(true, audioState.musicActive)
        assertEquals(12, audioState.streamVolume)
        assertEquals(false, audioState.muted)
        assertEquals(AudioStateSnapshot(), RemoteDeviceVitalsParser.parseDumpsysAudioOutput(""))

        val hdmi = """
            HDMI Control:
              mHdmiConnectionState=CONNECTED
              mActivePortId=1
              mResolution=1920x1080
        """.trimIndent()
        val hdmiState = RemoteDeviceVitalsParser.parseDumpsysHdmiOutput(hdmi)
        assertEquals(true, hdmiState.connected)
        assertEquals("1", hdmiState.activePort)
        assertEquals("1920x1080", hdmiState.resolution)

        val bluetooth = """
            BluetoothManagerService:
              enabled: true
              Bonded devices:
                AA:BB:CC:DD:EE:FF TV Remote
                11:22:33:44:55:66 Soundbar
        """.trimIndent()
        val btState = RemoteDeviceVitalsParser.parseDumpsysBluetoothOutput(bluetooth)
        assertEquals(true, btState.enabled)
        assertEquals(2, btState.bondedDevices.size)
        assertEquals("AA:BB:CC:DD:EE:FF", btState.bondedDevices[0].macAddress)
        assertEquals("AA:BB:··:··:EE:FF", btState.bondedDevices[0].maskedMacAddress)
        assertEquals("—", BluetoothDeviceInfo("X", "invalid").maskedMacAddress)
    }

    @Test
    fun `parses display power window connectivity and wifi`() {
        val display = """
            Display Devices: size=1
              mBaseDisplayInfo=DisplayInfo{"Built-in Screen", app 1920 x 1080, density 320, 60.0 fps}
              real 1920 x 1080
        """.trimIndent()
        val displayState = RemoteDeviceVitalsParser.parseDumpsysDisplayOutput(display)
        assertEquals(1920, displayState.widthPx)
        assertEquals(1080, displayState.heightPx)
        assertEquals(320, displayState.densityDpi)
        assertEquals(60f, displayState.refreshRateHz!!, 0.01f)

        val power = """
            Power Manager State:
              mWakefulness=Awake
              mScreenOn=true
              mPlugType=PLUGGED_AC
              battery level: 87
        """.trimIndent()
        val powerState = RemoteDeviceVitalsParser.parseDumpsysPowerOutput(power)
        assertEquals("Awake", powerState.wakefulness)
        assertEquals(true, powerState.screenOn)
        assertEquals("PLUGGED_AC", powerState.plugType)
        assertEquals(87, powerState.batteryLevel)

        val window = """
              mCurrentFocus=Window{abc u0 com.netflix.ninja/com.netflix.ninja.MainActivity}
        """.trimIndent()
        val focus = RemoteDeviceVitalsParser.parseDumpsysWindowOutput(window)
        assertEquals("com.netflix.ninja", focus.focusPackage)
        assertEquals("com.netflix.ninja.MainActivity", focus.focusActivity)
        assertEquals(WindowFocusSnapshot(), RemoteDeviceVitalsParser.parseDumpsysWindowOutput(""))
        assertEquals(
            WindowFocusSnapshot(),
            RemoteDeviceVitalsParser.parseDumpsysWindowOutput("  mCurrentFocus=null"),
        )

        val connectivity = """
            NetworkAgentInfo{network{100} lp{{LinkAddresses: [192.168.1.50/24]}}}
              SSID="Casa"
              RSSI=-55
        """.trimIndent()
        val conn = RemoteDeviceVitalsParser.parseDumpsysConnectivityOutput(connectivity)
        assertEquals("192.168.1.50", conn.ipAddress)
        assertEquals("Casa", conn.wifiSsid)
        assertEquals(-55, conn.wifiRssi)

        val wifi = "mWifiInfo SSID=\"Casa\", BSSID=aa:bb, RSSI: -60, IP: /192.168.1.50"
        val wifiState = RemoteDeviceVitalsParser.parseDumpsysWifiOutput(wifi)
        assertEquals("Casa", wifiState.wifiSsid)
        assertEquals(-60, wifiState.wifiRssi)
        assertEquals("192.168.1.50", wifiState.ipAddress)
    }

    @Test
    fun `parses wm size density and accessibility settings`() {
        assertEquals(
            DisplaySize(1920, 1080),
            RemoteDeviceVitalsParser.parseWmSizeOutput(
                "Physical size: 1920x1080\nOverride size: 1280x720",
            ),
        )
        assertNull(RemoteDeviceVitalsParser.parseWmSizeOutput("error: no display"))
        assertEquals(
            320,
            RemoteDeviceVitalsParser.parseWmDensityOutput(
                "Physical density: 320\nOverride density: 240",
            ),
        )
        assertNull(RemoteDeviceVitalsParser.parseWmDensityOutput("unknown"))

        assertEquals(true, RemoteDeviceVitalsParser.parseAccessibilityEnabled("1"))
        assertEquals(false, RemoteDeviceVitalsParser.parseAccessibilityEnabled("0"))
        assertNull(RemoteDeviceVitalsParser.parseAccessibilityEnabled("null"))

        assertEquals(
            listOf("com.a/.ServiceA", "com.b/.ServiceB"),
            RemoteDeviceVitalsParser.parseAccessibilityServices(
                "com.a/.ServiceA:com.b/.ServiceB",
            ),
        )
        assertTrue(RemoteDeviceVitalsParser.parseAccessibilityServices("null").isEmpty())

        val dumpsys = """
            Package [com.google.android.marvin.talkback] (abc):
              Service Resolver Table:
                com.android.accessibilityservice.AccessibilityService:
                  ServiceInfo{77f com.google.android.marvin.talkback/.TalkBackService}
        """.trimIndent()
        assertEquals(
            listOf("com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService"),
            RemoteDeviceVitalsParser.parseAccessibilityCandidates(dumpsys),
        )
        assertTrue(RemoteDeviceVitalsParser.parseAccessibilityCandidates("").isEmpty())
    }
}
