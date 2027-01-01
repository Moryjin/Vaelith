package com.moryjin.vaelith.desktop.app

import com.moryjin.vaelith.desktop.platform.DesktopPaths
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Single-instance coordinator and authenticated UTF-8 loopback IPC bridge for VÆLITH Desktop.
 *
 * Ensures only one desktop instance accesses the encrypted vault at a time and forwards
 * CLI arguments (including Arabic/Unicode `.mori` file paths with spaces) to the running instance.
 */
class SingleInstanceBridge(private val lockDir: Path) : AutoCloseable {

    @Serializable
    private data class PortDescriptor(
        val port: Int,
        val token: String,
    )

    @Serializable
    private data class ForwardArgsPayload(
        val token: String,
        val args: List<String>,
    )

    private val stateLock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var lockChannel: FileChannel? = null
    private var fileLock: FileLock? = null
    private var serverSocket: ServerSocket? = null
    private var listenerThread: Thread? = null
    private var authToken: String? = null
    private var isPrimary: Boolean = false
    @Volatile
    private var closed: Boolean = false

    private val lockFile: Path get() = lockDir.resolve(LOCK_FILE_NAME)
    private val portFile: Path get() = lockDir.resolve(PORT_FILE_NAME)

    fun tryAcquirePrimary(onIncomingArgs: (List<String>) -> Unit): Boolean = synchronized(stateLock) {
        if (closed) return false
        if (isPrimary) return true

        runCatching { Files.createDirectories(lockDir) }.onFailure { return false }

        val channel = try {
            FileChannel.open(
                lockFile,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
            )
        } catch (_: Throwable) {
            return false
        }

        val acquiredLock = try {
            channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        } catch (_: Throwable) {
            null
        }

        if (acquiredLock == null) {
            runCatching { channel.close() }
            return false
        }

        val server = try {
            ServerSocket(0, 16, InetAddress.getByName(LOOPBACK_HOST))
        } catch (_: Throwable) {
            runCatching { acquiredLock.release() }
            runCatching { channel.close() }
            return false
        }

        val token = generateAuthTokenHex()
        val written = runCatching {
            writePortDescriptorAtomically(PortDescriptor(port = server.localPort, token = token))
        }.isSuccess
        if (!written) {
            runCatching { server.close() }
            runCatching { acquiredLock.release() }
            runCatching { channel.close() }
            return false
        }

        lockChannel = channel
        fileLock = acquiredLock
        serverSocket = server
        authToken = token
        isPrimary = true

        val thread = Thread(
            { acceptLoop(server, token, onIncomingArgs) },
            "vaelith-single-instance-ipc",
        ).apply {
            isDaemon = true
            start()
        }
        listenerThread = thread
        true
    }

    fun forwardArgsToRunningInstance(args: List<String>): Boolean {
        val descriptor = readPortDescriptorWithRetry() ?: return false
        if (descriptor.port !in 1..65535 || descriptor.token.length != AUTH_TOKEN_HEX_LENGTH) {
            return false
        }

        return runCatching {
            Socket().use { socket ->
                socket.connect(
                    InetSocketAddress(InetAddress.getByName(LOOPBACK_HOST), descriptor.port),
                    CONNECT_TIMEOUT_MS,
                )
                socket.soTimeout = IO_TIMEOUT_MS

                val payloadLine = json.encodeToString(
                    ForwardArgsPayload(token = descriptor.token, args = args),
                )
                val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
                writer.write(payloadLine)
                writer.write('\n'.code)
                writer.flush()

                val response = readBoundedUtf8Line(socket, MAX_ACK_LINE_CHARS)
                response?.trim() == ACK_OK
            }
        }.getOrDefault(false)
    }

    override fun close() {
        val threadToJoin: Thread?
        val wasPrimary: Boolean
        synchronized(stateLock) {
            if (closed) return
            closed = true
            wasPrimary = isPrimary
            isPrimary = false

            runCatching { serverSocket?.close() }
            serverSocket = null
            threadToJoin = listenerThread
            listenerThread = null
            authToken = null
        }

        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            runCatching { threadToJoin.join(500L) }
        }

        if (wasPrimary) {
            runCatching { Files.deleteIfExists(portFile) }
        }

        synchronized(stateLock) {
            runCatching { fileLock?.release() }
            fileLock = null
            runCatching { lockChannel?.close() }
            lockChannel = null
        }
    }

    private fun acceptLoop(
        server: ServerSocket,
        expectedToken: String,
        onIncomingArgs: (List<String>) -> Unit,
    ) {
        while (!closed && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Throwable) {
                break
            }
            handleClient(client, expectedToken, onIncomingArgs)
        }
    }

    private fun handleClient(
        client: Socket,
        expectedToken: String,
        onIncomingArgs: (List<String>) -> Unit,
    ) {
        client.use { socket ->
            runCatching {
                socket.soTimeout = IO_TIMEOUT_MS
                val rawLine = readBoundedUtf8Line(socket, MAX_PAYLOAD_LINE_CHARS)
                val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
                if (rawLine.isNullOrBlank()) {
                    writer.write("$ACK_ERR\n")
                    writer.flush()
                    return
                }
                val payload = runCatching {
                    json.decodeFromString<ForwardArgsPayload>(rawLine)
                }.getOrNull()

                if (payload == null || !constantTimeEquals(payload.token, expectedToken)) {
                    writer.write("$ACK_ERR\n")
                    writer.flush()
                    return
                }

                runCatching { onIncomingArgs(payload.args) }
                writer.write("$ACK_OK\n")
                writer.flush()
            }
        }
    }

    private fun readPortDescriptorWithRetry(): PortDescriptor? {
        repeat(PORT_READ_RETRIES) { attempt ->
            val parsed = runCatching {
                if (!Files.isRegularFile(portFile)) return@runCatching null
                val raw = Files.readString(portFile, Charsets.UTF_8).trim()
                if (raw.isEmpty()) return@runCatching null
                json.decodeFromString<PortDescriptor>(raw)
            }.getOrNull()
            if (parsed != null) return parsed
            if (attempt < PORT_READ_RETRIES - 1) {
                runCatching { Thread.sleep(PORT_READ_RETRY_DELAY_MS) }
            }
        }
        return null
    }

    private fun writePortDescriptorAtomically(descriptor: PortDescriptor) {
        Files.createDirectories(lockDir)
        DesktopPaths.enforcePrivateDirectoryPermissions(lockDir)
        val content = json.encodeToString(descriptor)
        val tmpFile = lockDir.resolve("$PORT_FILE_NAME.tmp.${ProcessHandle.current().pid()}")
        Files.writeString(
            tmpFile,
            content,
            Charsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        )
        DesktopPaths.enforcePrivateFilePermissions(tmpFile)
        try {
            Files.move(
                tmpFile,
                portFile,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
            DesktopPaths.enforcePrivateFilePermissions(portFile)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmpFile, portFile, StandardCopyOption.REPLACE_EXISTING)
            DesktopPaths.enforcePrivateFilePermissions(portFile)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpFile) }
            throw t
        }
    }

    private fun readBoundedUtf8Line(socket: Socket, maxChars: Int): String? {
        val reader = InputStreamReader(socket.getInputStream(), Charsets.UTF_8)
        val sb = StringBuilder()
        while (true) {
            val ch = reader.read()
            if (ch == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (ch == '\n'.code) {
                return sb.toString()
            }
            if (ch == '\r'.code) {
                continue
            }
            if (sb.length >= maxChars) {
                return null
            }
            sb.append(ch.toChar())
        }
    }

    private fun generateAuthTokenHex(): String {
        val bytes = ByteArray(AUTH_TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(HEX_DIGITS[(b.toInt() ushr 4) and 0x0F])
            sb.append(HEX_DIGITS[b.toInt() and 0x0F])
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    companion object {
        private const val LOCK_FILE_NAME = "vaelith.instance.lock"
        private const val PORT_FILE_NAME = "vaelith.instance.port"
        private const val LOOPBACK_HOST = "127.0.0.1"
        private const val AUTH_TOKEN_BYTES = 16
        private const val AUTH_TOKEN_HEX_LENGTH = 32
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val IO_TIMEOUT_MS = 3_000
        private const val MAX_PAYLOAD_LINE_CHARS = 65_536
        private const val MAX_ACK_LINE_CHARS = 64
        private const val PORT_READ_RETRIES = 10
        private const val PORT_READ_RETRY_DELAY_MS = 30L
        private const val ACK_OK = "OK"
        private const val ACK_ERR = "ERR"
        private val HEX_DIGITS = "0123456789abcdef".toCharArray()
    }
}
