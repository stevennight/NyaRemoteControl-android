package app.nya.remote

import android.content.SharedPreferences
import app.nya.remote.core.CoreEvent
import app.nya.remote.core.DiscoveryReport
import app.nya.remote.core.PairingLink
import app.nya.remote.core.RelayNodeConfig
import app.nya.remote.core.coreJson
import app.nya.remote.core.forLink
import app.nya.remote.data.ConfigStore
import app.nya.remote.data.ConnSettings
import app.nya.remote.data.ControlMode
import app.nya.remote.data.HostBook
import app.nya.remote.ui.ago
import app.nya.remote.ui.hue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Host names and per-host settings, as the Windows client's config.rs tests them; settings of 0.1.x. */
class HostsAndConfigTest {
    private fun HostBook.connect(address: String, name: String, fp: String, now: Long) = connected(address, name, fp, fp.take(4), now).first

    /** Pairing links as the core describes them (`NativeCore.parseInvite`), and the saved host they belong to. */
    @Test
    fun pairingLinks() {
        val json = """{"name":"书房","addresses":["192.168.1.9:47100","frp.example.com:7000"],"fingerprint":"AB12","link":"nyaremote://pair?v=1&a=192.168.1.9:47100&c=X"}"""
        val l = PairingLink.fromJson(json)!!
        assertEquals("书房", l.label)
        assertEquals(listOf("192.168.1.9:47100", "frp.example.com:7000"), l.addresses)
        assertEquals("192.168.1.9:47100", l.copy(name = "").label)
        assertNull(PairingLink.fromJson("""{"name":"x","addresses":[],"link":"nyaremote://pair"}"""))
        assertNull(PairingLink.fromJson("not json"))
        assertTrue(PairingLink.mayContain("看这个 NyaRemote://pair?v=1"))
        assertFalse(PairingLink.mayContain("100.64.0.2"))
        assertNull(PairingLink.find("100.64.0.2"))
        // The saved host with the link's certificate (any case).
        var b = HostBook(emptyList()).connect("100.64.0.2", "pc", "ab12", 1)
        b = b.connect("10.0.0.3", "other", "cd34", 1)
        assertEquals("100.64.0.2", b.forLink(l)!!.address)
        assertNull(b.forLink(l.copy(fingerprint = null)))
        assertNull(b.forLink(l.copy(fingerprint = "ef56")))
        // The address that answered comes back with the connected event.
        val c = CoreEvent.parse(
            """{"type":"connected","address":"frp.example.com:7000","serverName":"pc","serverVersion":"0.9","serverFingerprint":"ab","serverFingerprintShort":"AB","textInput":true,"fileTransfer":true,"gamepad":false}""",
        ) as CoreEvent.Connected
        assertEquals("frp.example.com:7000", c.address)
    }

    @Test
    fun namesFollowTheHostUnlessRenamed() {
        var b = HostBook(emptyList())
        b = b.connect("10.0.0.1", "pc", "aa", 1)
        assertEquals("pc", b.byAddress("10.0.0.1")!!.name)
        b = b.connect("10.0.0.2", "pc", "bb", 1)
        assertEquals("pc (2)", b.byAddress("10.0.0.2")!!.name)
        // The host renames itself: followed.
        b = b.connect("10.0.0.1", "office-pc", "aa", 2)
        assertEquals("office-pc", b.byAddress("10.0.0.1")!!.name)
        // Renamed here: kept across connections.
        val id = b.byAddress("10.0.0.1")!!.id
        b = b.rename(id, " 公司 ")
        b = b.connect("10.0.0.1", "other", "ab", 3)
        assertEquals("公司", b.byAddress("10.0.0.1")!!.name)
        assertEquals("ab", b.byAddress("10.0.0.1")!!.fingerprint)
        assertTrue(runCatching { b.rename(id, "pc (2)") }.isFailure)
        assertTrue(runCatching { b.rename(b.byAddress("10.0.0.2")!!.id, "10.0.0.1") }.isFailure)
        // An empty name goes back to the host's own.
        b = b.rename(id, "  ")
        assertEquals("other", b.byAddress("10.0.0.1")!!.name)
        assertFalse(b.byAddress("10.0.0.1")!!.customName)
        // Added by hand without a name: shows the address until connected.
        b = b.add("10.0.0.3", "")
        assertEquals("10.0.0.3", b.byAddress("10.0.0.3")!!.name)
        b = b.connect("10.0.0.3", "nas", "cc", 4)
        assertEquals("nas", b.byAddress("10.0.0.3")!!.name)
        b = b.add("10.0.0.4", "家里")
        b = b.connect("10.0.0.4", "nas", "dd", 4)
        assertEquals("家里", b.byAddress("10.0.0.4")!!.name)
        assertTrue("the same address twice", runCatching { b.add("10.0.0.4", "") }.isFailure)
        assertEquals(4L, b.byAddress("10.0.0.4")!!.lastConnected)
    }

    @Test
    fun perHostSettings() {
        val defaults = ConnSettings()
        var b = HostBook(emptyList()).connect("10.0.0.1", "pc", "aa", 1)
        assertFalse(b.settingsFor("10.0.0.1", defaults).mic)
        assertTrue("no own settings: the defaults", b.settingsFor("10.0.0.1", defaults.copy(mic = true)).mic)
        b = b.editSettings("10.0.0.1", defaults.copy(mic = true)) { it.copy(mode = "game") }
        val d = b.settingsFor("10.0.0.1", defaults)
        assertEquals("own settings start from the defaults", "game" to true, d.mode to d.mic)
        assertEquals("office", b.settingsFor("10.0.0.9", defaults).mode)
        assertEquals(b, b.editSettings("10.0.0.9", defaults) { it })
        b = b.setSettings(b.byAddress("10.0.0.1")!!.id, null)
        assertNull(b.byAddress("10.0.0.1")!!.settings)
    }

    @Test
    fun settingsOf01xAreTakenOver() {
        val old = MemPrefs(
            mapOf(
                "resolution" to "HOST", "gameMode" to true, "maxFps" to 90, "codec" to "hevc", "audio" to false,
                "physicalOff" to true, "controlMode" to "MOUSE", "syncClipboard" to false, "showStats" to true, "pcKeyboard" to true,
                "shares" to """[{"name":"DCIM","path":"/storage/emulated/0/DCIM","readOnly":true}]""",
            ),
        )
        val c = ConfigStore(old).load()
        val d = c.defaults
        assertEquals(0, d.vdCount)
        assertFalse("no virtual screen: physical displays stay on", d.physicalOff)
        assertEquals("game", d.mode)
        assertEquals(90, d.maxFps)
        assertEquals("hevc", d.codec)
        assertEquals(ControlMode.MOUSE, d.controlMode)
        assertFalse(d.audio || d.clipboard)
        assertTrue(c.showStats && d.pcKeyboard)
        assertEquals("DCIM", d.sharedFolders.single().name)
        // Saved in the new form and read back the same.
        val store = ConfigStore(old)
        store.save(c)
        assertEquals(c, store.load())
        assertEquals("screen1080", ConfigStore(MemPrefs(mapOf("resolution" to "SCREEN_1080"))).load().defaults.vdSize)
        assertEquals(ConnSettings(), ConfigStore(MemPrefs(emptyMap())).load().defaults)
    }

    @Test
    fun agoAndHue() {
        val now = 1_000_000_000L
        assertEquals("从未连接", ago(0, now))
        assertEquals("刚刚", ago(now - 5_000, now))
        assertEquals("3 分钟前", ago(now - 180_000, now))
        assertEquals("2 小时前", ago(now - 7_200_000, now))
        // The web page's hash: h = 7; h = (h * 31 + code) >>> 0 per character; h % 360.
        assertEquals(((7L * 31 + 'p'.code) * 31 + 'c'.code) % 360, hue("pc").toLong())
        assertTrue(hue("公司") in 0f..359f)
    }

    @Test
    fun singleCardIdAndDirectIpMerge() {
        val fp = "a".repeat(64)
        var (b, h) = HostBook(emptyList()).connected("fp:$fp", "Workstation", fp, "AAAA-BBBB", 10L)
        assertEquals(1, b.hosts.size)
        assertTrue(h.isFpOnly)
        assertEquals("fp:AAAA-BBBB", h.address)
        assertEquals("ID · AAAA-BBBB", h.addressDisplay)
        assertEquals(h.id, b.byAddress("fp:$fp")!!.id)

        // Adding optional direct IP(s) updates the same card instead of splitting.
        b = b.setAddress(h.id, "192.168.1.20, home.example.com:47100")
        assertEquals(1, b.hosts.size)
        assertFalse(b.byId(h.id)!!.isFpOnly)

        // Connecting later via ID or IP merges into the single record and caches lastDirectAddr.
        val res2 = b.connected("fp:$fp", "Workstation", fp, "AAAA-BBBB", 20L, "192.168.1.20:47100")
        b = res2.first
        assertEquals(1, b.hosts.size)
        assertEquals("192.168.1.20, home.example.com:47100", res2.second.address)
        assertEquals("192.168.1.20:47100", res2.second.lastDirectAddr)

        // Clearing direct IP on a paired device reverts to ID-only without losing pairing.
        b = b.setAddress(h.id, "  ")
        assertTrue(b.byId(h.id)!!.isFpOnly)
        assertEquals("fp:AAAA-BBBB", b.byId(h.id)!!.address)
        assertEquals("", b.byId(h.id)!!.lastDirectAddr)

        // Connected event carries pathLabel & directAddr; DiscoveryReport parses snake_case JSON.
        val ev = CoreEvent.parse(
            """{"type":"connected","address":"fp:AAAA-BBBB","serverName":"WS","serverVersion":"0.2.0","serverFingerprint":"$fp","serverFingerprintShort":"AAAA-BBBB","textInput":true,"fileTransfer":false,"gamepad":true,"pathLabel":"P2P 打洞","directAddr":"192.168.1.20:47100"}""",
        ) as CoreEvent.Connected
        assertEquals("P2P 打洞", ev.pathLabel)
        assertEquals("192.168.1.20:47100", ev.directAddr)

        val rep = coreJson.decodeFromString<DiscoveryReport>(
            """{"relays":[{"server":"r1:47110","state":"online","rtt_ms":14,"message":""}],"online_fingerprints":["$fp"],"discovered":[{"fingerprint":"$fp","fingerprint_short":"AAAA-BBBB","name":"WS","platform":"macos","lan_addrs":["192.168.1.20:47100"],"relay":"r1:47110"}]}""",
        )
        assertEquals(14, rep.relays.single().rttMs)
        assertEquals("AAAA-BBBB", rep.discovered.single().fingerprintShort)

        val store = ConfigStore(MemPrefs(emptyMap()))
        val cfg = store.update { it.copy(relays = listOf(RelayNodeConfig("r1:47110", "tok", true)), discoveryKey = "secret") }
        assertEquals("r1:47110", store.load().relays.single().server)
        assertEquals("secret", cfg.discoveryKey)
    }
}

/** SharedPreferences in memory. */
private class MemPrefs(initial: Map<String, Any?>) : SharedPreferences {
    private val m = initial.toMutableMap()
    override fun getAll(): MutableMap<String, *> = m
    override fun getString(key: String, defValue: String?) = m[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getInt(key: String, defValue: Int) = m[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = m[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = m[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = m[key] as? Boolean ?: defValue
    override fun contains(key: String) = key in m
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val pending = mutableMapOf<String, Any?>()
        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply { pending[key] = values }
        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply { pending[key] = value }
        override fun remove(key: String): SharedPreferences.Editor = apply { pending[key] = null }
        override fun clear(): SharedPreferences.Editor = apply { m.clear() }
        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            pending.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v }
        }
    }
}
