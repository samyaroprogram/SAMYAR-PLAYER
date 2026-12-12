package com.samyar.player

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.util.Base64
import java.util.Locale
import kotlin.concurrent.thread

/**
 * One-peer LAN transport. Pairing authenticates ephemeral ECDH keys through a
 * six-digit SAS; command frames are bounded, HMAC-authenticated and replay-checked.
 */
class LanConnectTransport {
    companion object {
        const val PORT = 38471
        private const val ROLE_HOST = 1
        private const val ROLE_CLIENT = 2
        private const val TYPE_CONFIRM = 1
        private const val TYPE_COMMAND = 2
        private const val TYPE_TRACK_START = 3
        private const val TYPE_TRACK_CHUNK = 4
        private const val TYPE_TRACK_END = 5
        private const val MAX_FRAME = 32_768
        private const val MAX_TRACK_BYTES = 512
        private const val MAX_SHARED_AUDIO_BYTES = 50 * 1024 * 1024
        private const val TRACK_CHUNK_BYTES = 30_000
        private const val MAX_POSITION_MS = 86_400_000L
        private const val READ_TIMEOUT_MS = 30_000
        private val MAGIC = byteArrayOf(0x53, 0x59, 0x43, 0x32)
        private val ALLOWED = setOf("PLAY", "PAUSE", "SEEK", "NEXT", "PREVIOUS", "SYNC")
    }

    private data class LanBinding(val address: Inet4Address, val prefix: Int)
    private data class Frame(val type: Int, val sequence: Long, val payload: ByteArray)
    private data class IncomingTrack(
        val id: String, val title: String, val artist: String, val album: String,
        val durationMs: Long, val format: String, val positionMs: Long,
        val playing: Boolean, val expectedBytes: Int, val bytes: ByteArrayOutputStream = ByteArrayOutputStream(),
        var nextChunkIndex: Int = 0
    )

    private val stateLock = Any()
    private val outputLock = Any()
    @Volatile private var stopped = true
    @Volatile private var generation = 0
    @Volatile private var paired = false
    @Volatile private var localConfirmed = false
    @Volatile private var remoteConfirmed = false
    @Volatile private var sendMacKey: ByteArray? = null
    @Volatile private var receiveMacKey: ByteArray? = null
    @Volatile private var sendEncryptionKey: ByteArray? = null
    @Volatile private var receiveEncryptionKey: ByteArray? = null
    @Volatile private var connection: Socket? = null
    @Volatile private var listener: ServerSocket? = null
    @Volatile private var input: DataInputStream? = null
    @Volatile private var output: DataOutputStream? = null
    @Volatile private var onStatusCallback: ((String) -> Unit)? = null
    @Volatile private var onCommandCallback: ((String, String?, Long) -> Unit)? = null
    @Volatile private var onSharedTrackCallback: ((SharedAudioPayload) -> Unit)? = null
    private var outgoingSequence = 0L

    fun startHost(onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (SharedAudioPayload) -> Unit = {}) {
        val id = begin(onStatus, onCommand, onSharedTrack)
        thread(name = "SamyarConnectHost", isDaemon = true) {
            try {
                val binding = findLanBinding() ?: error("No active private IPv4 network interface")
                val server = ServerSocket()
                server.reuseAddress = true
                server.bind(InetSocketAddress(binding.address, PORT), 1)
                if (!active(id)) { server.close(); return@thread }
                synchronized(stateLock) {
                    if (!active(id)) { server.close(); return@thread }
                    listener = server
                }
                status("Hosting on ${binding.address.hostAddress}:$PORT", id)
                val peer = server.accept()
                server.close()
                listener = null
                if (!active(id)) { peer.close(); return@thread }
                val remote = peer.inetAddress as? Inet4Address
                    ?: error("Only private IPv4 peers are supported")
                if (!isPrivate(remote) || !sameSubnet(binding.address, remote, binding.prefix)) {
                    peer.close()
                    error("Peer is outside the host's local subnet")
                }
                establish(peer, ROLE_HOST, id)
            } catch (failure: Throwable) {
                if (active(id)) fail(failure, id)
            }
        }
    }

    fun connect(host: String, onStatus: (String) -> Unit, onCommand: (String, String?, Long) -> Unit, onSharedTrack: (SharedAudioPayload) -> Unit = {}) {
        val id = begin(onStatus, onCommand, onSharedTrack)
        thread(name = "SamyarConnectClient", isDaemon = true) {
            try {
                require(host.isNotBlank() && host.length <= 253) { "Invalid host address" }
                val target = InetAddress.getAllByName(host).firstOrNull { it is Inet4Address && isPrivate(it) }
                    ?: error("Host must resolve to a private IPv4 address")
                status("Connecting to ${target.hostAddress}:$PORT", id)
                val socket = Socket()
                socket.connect(InetSocketAddress(target, PORT), 8_000)
                if (!active(id)) { socket.close(); return@thread }
                establish(socket, ROLE_CLIENT, id)
            } catch (failure: Throwable) {
                if (active(id)) fail(failure, id)
            }
        }
    }

    /** Local user confirmation. Commands remain disabled until the peer also confirms. */
    fun confirmPairing(confirmed: Boolean) {
        val id = generation
        if (!active(id) || sendMacKey == null || connection == null) return
        if (!confirmed) {
            fail(IllegalStateException("Pairing declined"), id)
            return
        }
        synchronized(stateLock) {
            if (localConfirmed || stopped) return
            localConfirmed = true
            try {
                writeFrame(TYPE_CONFIRM, 0L, byteArrayOf(1), id)
                if (remoteConfirmed) {
                    paired = true
                    connection?.soTimeout = 0
                    status("Connected and authenticated", id)
                } else {
                    status("Confirmation sent; waiting for the other device", id)
                }
            } catch (failure: Throwable) {
                fail(failure, id)
            }
        }
    }

    /** Sends supported playback commands over an authenticated session. */
    fun sendCommand(command: String, trackId: String? = null, positionMs: Long = 0L) {
        val id = generation
        if (!active(id) || !paired) return
        require(command in ALLOWED) { "Unsupported command" }
        require(positionMs in 0L..MAX_POSITION_MS) { "Invalid playback position" }
        val trackBytes = trackId?.toByteArray(StandardCharsets.UTF_8)
        require(trackBytes == null || (trackBytes.isNotEmpty() && trackBytes.size <= MAX_TRACK_BYTES)) {
            "Invalid track ID"
        }
        val encodedTrack = trackBytes?.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val payloadBytes = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { data ->
                val commandBytes = command.toByteArray(StandardCharsets.US_ASCII)
                data.writeByte(commandBytes.size)
                data.write(commandBytes)
                if (encodedTrack == null) {
                    data.writeShort(-1)
                } else {
                    val encoded = encodedTrack.toByteArray(StandardCharsets.US_ASCII)
                    data.writeShort(encoded.size)
                    data.write(encoded)
                }
                data.writeLong(positionMs)
            }
        }.toByteArray()
        synchronized(outputLock) {
            if (!active(id) || !paired) return
            try {
                sendSequencedFrame(TYPE_COMMAND, payloadBytes, id)
            } catch (failure: Throwable) {
                fail(failure, id)
            }
        }
    }

    /** Sends a user-selected audio file over the already authenticated and encrypted LAN session. */
    fun sendSharedTrack(track: SharedAudioPayload) {
        val id = generation
        check(active(id) && paired) { "Connect is not paired" }
        require(track.id.matches(Regex("[0-9a-f]{64}"))) { "Invalid shared track fingerprint" }
        require(track.bytes.isNotEmpty() && track.bytes.size <= MAX_SHARED_AUDIO_BYTES) { "Audio file must be between 1 byte and 50 MB" }
        val actualFingerprint = MessageDigest.getInstance("SHA-256").digest(track.bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        require(actualFingerprint == track.id) { "Shared audio fingerprint does not match file content" }
        require(track.durationMs in 0L..MAX_POSITION_MS && track.positionMs in 0L..MAX_POSITION_MS) { "Invalid playback position" }
        require(track.format.length in 1..12 && track.format.all { it.isLetterOrDigit() }) { "Invalid audio format" }
        val metadata = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { data ->
                data.writeUTF(track.id)
                data.writeUTF(track.title.take(180))
                data.writeUTF(track.artist.take(180))
                data.writeUTF(track.album.take(180))
                data.writeLong(track.durationMs)
                data.writeUTF(track.format.uppercase(Locale.ROOT))
                data.writeLong(track.positionMs)
                data.writeBoolean(track.playing)
                data.writeInt(track.bytes.size)
            }
        }.toByteArray()
        try {
            synchronized(outputLock) {
                check(active(id) && paired) { "Connect is not paired" }
                sendSequencedFrame(TYPE_TRACK_START, metadata, id)
                var offset = 0
                var chunkIndex = 0
                while (offset < track.bytes.size) {
                    val count = minOf(TRACK_CHUNK_BYTES, track.bytes.size - offset)
                    val chunk = ByteArrayOutputStream(count + 4).also { bytes ->
                        DataOutputStream(bytes).use { data ->
                            data.writeInt(chunkIndex)
                            data.write(track.bytes, offset, count)
                        }
                    }.toByteArray()
                    sendSequencedFrame(TYPE_TRACK_CHUNK, chunk, id)
                    offset += count
                    chunkIndex += 1
                }
                sendSequencedFrame(TYPE_TRACK_END, ByteArray(0), id)
            }
        } catch (failure: Throwable) {
            fail(failure, id)
            throw failure
        }
        status("Shared ${track.title.take(80)} with the paired device", id)
    }

    private fun sendSequencedFrame(type: Int, payload: ByteArray, id: Int) {
        check(outgoingSequence < Long.MAX_VALUE) { "Sequence exhausted" }
        outgoingSequence += 1
        writeFrame(type, outgoingSequence, payload, id)
    }

    fun stop() {
        synchronized(stateLock) {
            stopped = true
            generation += 1
            paired = false
            localConfirmed = false
            remoteConfirmed = false
            sendMacKey?.fill(0)
            receiveMacKey?.fill(0)
            sendEncryptionKey?.fill(0)
            receiveEncryptionKey?.fill(0)
            sendMacKey = null
            receiveMacKey = null
            sendEncryptionKey = null
            receiveEncryptionKey = null
            runCatching { listener?.close() }
            runCatching { connection?.close() }
            listener = null
            connection = null
            input = null
            output = null
            onStatusCallback = null
            onCommandCallback = null
            onSharedTrackCallback = null
            outgoingSequence = 0L
        }
    }

    fun isPaired(): Boolean = paired && !stopped

    private fun begin(
        onStatus: (String) -> Unit,
        onCommand: (String, String?, Long) -> Unit,
        onSharedTrack: (SharedAudioPayload) -> Unit
    ): Int {
        stop()
        synchronized(stateLock) {
            generation += 1
            stopped = false
            onStatusCallback = onStatus
            onCommandCallback = onCommand
            onSharedTrackCallback = onSharedTrack
            return generation
        }
    }

    private fun establish(socket: Socket, role: Int, id: Int) {
        synchronized(stateLock) {
            if (!active(id)) { socket.close(); return }
            connection = socket
        }
        socket.tcpNoDelay = true
        socket.soTimeout = 15_000
        val inputStream = DataInputStream(socket.getInputStream())
        val outputStream = DataOutputStream(socket.getOutputStream())
        input = inputStream
        output = outputStream

        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val localPair = generator.generateKeyPair()
        val localNonce = ByteArray(32).also(SecureRandom()::nextBytes)
        val localPublic = localPair.public.encoded
        writeHello(outputStream, role, localPublic, localNonce)
        val peerHello = readHello(inputStream, if (role == ROLE_HOST) ROLE_CLIENT else ROLE_HOST)

        val serverPublic = if (role == ROLE_HOST) localPublic else peerHello.publicKey
        val clientPublic = if (role == ROLE_CLIENT) localPublic else peerHello.publicKey
        val serverNonce = if (role == ROLE_HOST) localNonce else peerHello.nonce
        val clientNonce = if (role == ROLE_CLIENT) localNonce else peerHello.nonce
        val transcript = MAGIC + serverPublic + clientPublic + serverNonce + clientNonce

        val peerKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerHello.publicKey))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(localPair.private)
        agreement.doPhase(peerKey, true)
        val shared = agreement.generateSecret()
        val keyMaterial = hkdfSha256(shared, serverNonce + clientNonce, "SAMYAR-CONNECT-v2".toByteArray() + transcript, 160)
        shared.fill(0)
        val sasKey = keyMaterial.copyOfRange(0, 32)
        val hostToClientKey = keyMaterial.copyOfRange(32, 64)
        val clientToHostKey = keyMaterial.copyOfRange(64, 96)
        val hostToClientEncryptionKey = keyMaterial.copyOfRange(96, 128)
        val clientToHostEncryptionKey = keyMaterial.copyOfRange(128, 160)
        keyMaterial.fill(0)
        sendMacKey = if (role == ROLE_HOST) hostToClientKey else clientToHostKey
        receiveMacKey = if (role == ROLE_HOST) clientToHostKey else hostToClientKey
        sendEncryptionKey = if (role == ROLE_HOST) hostToClientEncryptionKey else clientToHostEncryptionKey
        receiveEncryptionKey = if (role == ROLE_HOST) clientToHostEncryptionKey else hostToClientEncryptionKey
        val sasDigest = hmacSha256(sasKey, "SAMYAR-SAS-v1".toByteArray() + transcript)
        sasKey.fill(0)
        val number = Integer.toUnsignedLong(ByteBuffer.wrap(sasDigest, 0, 4).int) % 1_000_000L
        status("Pairing code: ${String.format(Locale.ROOT, "%06d", number)}. Compare both devices, then confirm.", id)

        socket.soTimeout = READ_TIMEOUT_MS
        if (!active(id)) { socket.close(); return }
        readerLoop(id)
    }

    private data class PeerHello(val publicKey: ByteArray, val nonce: ByteArray)

    private fun writeHello(out: DataOutputStream, role: Int, publicKey: ByteArray, nonce: ByteArray) {
        require(publicKey.size in 64..512)
        out.write(MAGIC)
        out.writeByte(role)
        out.writeShort(publicKey.size)
        out.write(publicKey)
        out.write(nonce)
        out.flush()
    }

    private fun readHello(input: DataInputStream, expectedRole: Int): PeerHello {
        val magic = ByteArray(MAGIC.size)
        input.readFully(magic)
        require(MessageDigest.isEqual(magic, MAGIC)) { "Invalid protocol header" }
        require(input.readUnsignedByte() == expectedRole) { "Unexpected peer role" }
        val keyLength = input.readUnsignedShort()
        require(keyLength in 64..512) { "Invalid public key size" }
        val publicKey = ByteArray(keyLength)
        input.readFully(publicKey)
        val nonce = ByteArray(32)
        input.readFully(nonce)
        return PeerHello(publicKey, nonce)
    }

    private fun readerLoop(id: Int) {
        var incomingSequence = 0L
        var incomingTrack: IncomingTrack? = null
        while (active(id)) {
            val frame = readFrame(id)
            if (!paired) {
                require(frame.type == TYPE_CONFIRM && frame.sequence == 0L && frame.payload.size == 1) {
                    "Unexpected frame before pairing confirmation"
                }
                require(!remoteConfirmed) { "Duplicate pairing confirmation" }
                require(frame.payload[0].toInt() == 1) { "Peer declined pairing" }
                synchronized(stateLock) {
                    remoteConfirmed = true
                    if (localConfirmed) {
                        paired = true
                        connection?.soTimeout = 0
                        status("Connected and authenticated", id)
                    } else {
                        status("Peer confirmed; waiting for your confirmation", id)
                    }
                }
            } else {
                require(frame.sequence == incomingSequence + 1L && frame.sequence > 0L) {
                    "Invalid or replayed frame sequence"
                }
                incomingSequence = frame.sequence
                when (frame.type) {
                    TYPE_COMMAND -> {
                        require(incomingTrack == null) { "Command received during audio transfer" }
                        val command = decodeCommand(frame.payload)
                        onCommandCallback?.invoke(command.first, command.second, command.third)
                    }
                    TYPE_TRACK_START -> {
                        require(incomingTrack == null) { "Overlapping audio transfers are not allowed" }
                        val data = DataInputStream(ByteArrayInputStream(frame.payload))
                        val idText = data.readUTF()
                        val title = data.readUTF()
                        val artist = data.readUTF()
                        val album = data.readUTF()
                        val duration = data.readLong()
                        val format = data.readUTF()
                        val position = data.readLong()
                        val playing = data.readBoolean()
                        val size = data.readInt()
                        require(data.available() == 0 && idText.matches(Regex("[0-9a-f]{64}"))) { "Invalid shared track metadata" }
                        require(duration in 0L..MAX_POSITION_MS && position in 0L..MAX_POSITION_MS && (duration == 0L || position <= duration)) { "Invalid shared track timing" }
                        require(format.length in 1..12 && format.all { it.isLetterOrDigit() }) { "Invalid shared track format" }
                        require(size in 1..MAX_SHARED_AUDIO_BYTES) { "Shared audio file exceeds 50 MB" }
                        incomingTrack = IncomingTrack(idText, title.take(180), artist.take(180), album.take(180), duration, format, position, playing, size)
                    }
                    TYPE_TRACK_CHUNK -> {
                        val transfer = incomingTrack ?: error("Audio chunk without transfer header")
                        val data = DataInputStream(ByteArrayInputStream(frame.payload))
                        val chunkIndex = data.readInt()
                        require(chunkIndex == transfer.nextChunkIndex) { "Audio chunk sequence mismatch" }
                        val chunk = ByteArray(data.available())
                        data.readFully(chunk)
                        require(chunk.isNotEmpty() && chunk.size <= TRACK_CHUNK_BYTES &&
                            transfer.bytes.size().toLong() + chunk.size <= transfer.expectedBytes.toLong()) { "Invalid audio chunk size" }
                        transfer.bytes.write(chunk)
                        transfer.nextChunkIndex += 1
                    }
                    TYPE_TRACK_END -> {
                        val transfer = incomingTrack ?: error("Audio transfer end without header")
                        require(frame.payload.isEmpty() && transfer.bytes.size() == transfer.expectedBytes) { "Incomplete audio transfer" }
                        val audio = transfer.bytes.toByteArray()
                        val actualId = MessageDigest.getInstance("SHA-256").digest(audio).joinToString("") { "%02x".format(it.toInt() and 0xff) }
                        require(actualId == transfer.id) { "Shared audio checksum mismatch" }
                        incomingTrack = null
                        onSharedTrackCallback?.invoke(SharedAudioPayload(
                            transfer.id, transfer.title, transfer.artist, transfer.album,
                            transfer.durationMs, transfer.format, transfer.positionMs,
                            transfer.playing, audio
                        ))
                    }
                    else -> error("Unexpected frame type")
                }
            }
        }
    }

    private fun decodeCommand(payload: ByteArray): Triple<String, String?, Long> {
        require(payload.size in 12..MAX_FRAME - 41) { "Invalid command payload size" }
        val data = DataInputStream(ByteArrayInputStream(payload))
        val commandLength = data.readUnsignedByte()
        require(commandLength in 1..16) { "Invalid command name size" }
        val commandBytes = ByteArray(commandLength)
        data.readFully(commandBytes)
        require(commandBytes.all { it.toInt() in 0x20..0x7e }) { "Invalid command encoding" }
        val command = String(commandBytes, StandardCharsets.US_ASCII)
        require(command in ALLOWED) { "Unsupported command" }
        val trackLength = data.readShort().toInt()
        val trackId = when {
            trackLength == -1 -> null
            trackLength in 1..683 -> {
                val encoded = ByteArray(trackLength)
                data.readFully(encoded)
                require(encoded.all {
                    val c = it.toInt().toChar()
                    c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_'
                }) { "Invalid Base64URL track ID" }
                val decoded = Base64.getUrlDecoder().decode(encoded)
                require(decoded.isNotEmpty() && decoded.size <= MAX_TRACK_BYTES) { "Invalid track ID size" }
                val text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(decoded)).toString()
                require(text.isNotBlank()) { "Empty track ID" }
                text
            }
            else -> error("Invalid track ID length")
        }
        val position = data.readLong()
        require(data.available() == 0 && position in 0L..MAX_POSITION_MS) { "Invalid command fields" }
        return Triple(command, trackId, position)
    }

    private fun readFrame(id: Int): Frame {
        val stream = input ?: error("Connection input is unavailable")
        val length = stream.readInt()
        require(length in 57..MAX_FRAME) { "Invalid frame length" }
        val body = ByteArray(length)
        stream.readFully(body)
        val type = body[0].toInt() and 0xff
        val sequence = ByteBuffer.wrap(body, 1, 8).long
        val payloadLength = length - 41
        val encryptedPayload = body.copyOfRange(9, 9 + payloadLength)
        val suppliedMac = body.copyOfRange(length - 32, length)
        val authenticated = body.copyOfRange(0, length - 32)
        val key = receiveMacKey ?: error("Receive authentication key unavailable")
        require(MessageDigest.isEqual(hmacSha256(key, authenticated), suppliedMac)) {
            "Frame authentication failed"
        }
        if (!active(id)) error("Connection stopped")
        val header = body.copyOfRange(0, 9)
        val encryptionKey = receiveEncryptionKey ?: error("Receive encryption key unavailable")
        val payload = crypt(Cipher.DECRYPT_MODE, encryptionKey, sequence, header, encryptedPayload)
        return Frame(type, sequence, payload)
    }

    private fun writeFrame(type: Int, sequence: Long, payload: ByteArray, id: Int) {
        val header = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { data ->
                data.writeByte(type)
                data.writeLong(sequence)
            }
        }.toByteArray()
        val encryptionKey = sendEncryptionKey ?: error("Send encryption key unavailable")
        val encryptedPayload = crypt(Cipher.ENCRYPT_MODE, encryptionKey, sequence, header, payload)
        require(encryptedPayload.size <= MAX_FRAME - 41) { "Frame payload too large" }
        val authenticated = header + encryptedPayload
        val key = sendMacKey ?: error("Send authentication key unavailable")
        val mac = hmacSha256(key, authenticated)
        val body = authenticated + mac
        synchronized(outputLock) {
            if (!active(id)) error("Connection stopped")
            val stream = output ?: error("Connection output is unavailable")
            stream.writeInt(body.size)
            stream.write(body)
            stream.flush()
        }
    }

    private fun fail(failure: Throwable, id: Int) {
        if (!active(id)) return
        val message = when (failure) {
            is SocketTimeoutException -> "Connection timed out"
            else -> "Connection closed: ${failure.message ?: failure.javaClass.simpleName}"
        }
        status(message, id)
        stopIfCurrent(id)
    }

    private fun stopIfCurrent(id: Int) {
        synchronized(stateLock) {
            if (generation != id) return
            stopped = true
            paired = false
            localConfirmed = false
            remoteConfirmed = false
            sendMacKey?.fill(0)
            receiveMacKey?.fill(0)
            sendEncryptionKey?.fill(0)
            receiveEncryptionKey?.fill(0)
            sendMacKey = null
            receiveMacKey = null
            sendEncryptionKey = null
            receiveEncryptionKey = null
            runCatching { listener?.close() }
            runCatching { connection?.close() }
            listener = null
            connection = null
            input = null
            output = null
            onStatusCallback = null
            onCommandCallback = null
            onSharedTrackCallback = null
            outgoingSequence = 0L
        }
    }

    private fun active(id: Int): Boolean = !stopped && generation == id

    private fun status(message: String, id: Int) {
        if (active(id)) runCatching { onStatusCallback?.invoke(message) }
    }

    private fun findLanBinding(): LanBinding? {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().sortedBy { network ->
            val name = (network.name + " " + network.displayName).lowercase(Locale.ROOT)
            when {
                listOf("vpn", "tun", "tap", "wireguard", "wintun", "tailscale", "zerotier").any { name.contains(it) } -> 100
                listOf("wifi", "wi-fi", "wlan", "ethernet", "eth").any { name.contains(it) } -> 0
                else -> 10
            }
        }
        for (network in interfaces) {
            if (!runCatching { network.isUp && !network.isLoopback && !network.isVirtual }.getOrDefault(false)) continue
            for (entry in network.interfaceAddresses) {
                val address = entry.address as? Inet4Address ?: continue
                if (isPrivate(address) && entry.networkPrefixLength.toInt() in 1..30) {
                    return LanBinding(address, entry.networkPrefixLength.toInt())
                }
            }
        }
        return null
    }

    private fun isPrivate(address: InetAddress): Boolean {
        val bytes = address.address
        if (bytes.size != 4) return false
        val a = bytes[0].toInt() and 0xff
        val b = bytes[1].toInt() and 0xff
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    private fun sameSubnet(first: Inet4Address, second: Inet4Address, prefix: Int): Boolean {
        val a = first.address
        val b = second.address
        for (bit in 0 until prefix) {
            val mask = 1 shl (7 - bit % 8)
            if ((a[bit / 8].toInt() and mask) != (b[bit / 8].toInt() and mask)) return false
        }
        return true
    }

    private fun hkdfSha256(inputKey: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val pseudoRandomKey = hmacSha256(salt, inputKey)
        val result = ByteArrayOutputStream()
        var previous = ByteArray(0)
        var counter = 1
        while (result.size() < length) {
            previous = hmacSha256(pseudoRandomKey, previous + info + byteArrayOf(counter.toByte()))
            result.write(previous)
            counter++
        }
        pseudoRandomKey.fill(0)
        previous.fill(0)
        return result.toByteArray().copyOf(length)
    }

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message)
    }

    private fun crypt(mode: Int, key: ByteArray, sequence: Long, header: ByteArray, payload: ByteArray): ByteArray {
        val nonce = ByteBuffer.allocate(12).putInt(0x53594331).putLong(sequence).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(header)
        return cipher.doFinal(payload)
    }
}

