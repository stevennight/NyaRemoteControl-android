package app.nya.remote.core

import app.nya.remote.data.Host
import app.nya.remote.data.HostBook
import kotlinx.serialization.Serializable

/**
 * A pairing link (`nyaremote://pair?v=1&n=…&a=…&fp=…&c=…`), shown by a host
 * as a QR code and as a link to copy. Read by the Rust core (common
 * nya-transport `invite.rs`); the pairing code stays inside [link].
 */
@Serializable
data class PairingLink(
    /** The host's name (may be empty). */
    val name: String = "",
    /** Addresses to try, all at once (`host:port`). */
    val addresses: List<String>,
    /** The host's certificate (hex), when the link has it. */
    val fingerprint: String? = null,
    /** The link, normalised; handed to the core to connect. */
    val link: String,
) {
    val label: String get() = name.ifBlank { addresses.first() }

    companion object {
        const val SCHEME = "nyaremote"

        /** Cheap check before asking the core: could [text] hold a pairing link? */
        fun mayContain(text: String?): Boolean = text?.contains("$SCHEME:", ignoreCase = true) == true

        fun fromJson(json: String): PairingLink? =
            runCatching { coreJson.decodeFromString(serializer(), json) }.getOrNull()?.takeIf { it.addresses.isNotEmpty() && it.link.isNotBlank() }

        /** A pairing link somewhere in [text] (pasted, scanned, opened); null if none or incomplete. */
        fun find(text: String?): PairingLink? {
            if (text == null || !mayContain(text)) return null
            val json = try {
                NativeCore.parseInvite(text)
            } catch (_: LinkageError) {
                null // no native library (JVM unit tests)
            } ?: return null
            return fromJson(json)
        }
    }
}

/** The saved host with the link's certificate: its address is tried first. */
fun HostBook.forLink(l: PairingLink): Host? =
    l.fingerprint?.takeIf { it.isNotBlank() }?.let { fp -> hosts.find { it.fingerprint.equals(fp, ignoreCase = true) } }
