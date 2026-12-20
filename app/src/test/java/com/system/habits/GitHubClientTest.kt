package com.system.habits

import com.system.habits.cloud.BackupCrypto
import com.system.habits.cloud.GitHubClient
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class GitHubClientTest {
    private lateinit var serverSocket: ServerSocket
    @Volatile private var running = true
    private var serverThread: Thread? = null
    private lateinit var client: GitHubClient
    private val files = ConcurrentHashMap<String, ByteArray>()
    private val putBodies = CopyOnWriteArrayList<String>()
    @Volatile private var lastAuth: String? = null
    @Volatile private var lastCreateBody: String? = null

    private fun fileJson(path: String, content: ByteArray): JSONObject {
        val name = path.substringAfterLast('/')
        return JSONObject()
            .put("name", name)
            .put("path", path)
            .put("type", "file")
            .put("size", content.size)
            .put("sha", BackupCrypto.gitBlobSha(content))
    }

    private fun handle(method: String, rawPath: String, body: String): Pair<Int, String> {
        val path = URLDecoder.decode(rawPath, "UTF-8")
        return when {
            method == "GET" && path == "/user" -> 200 to """{"login":"tester"}"""
            method == "POST" && path == "/user/repos" -> {
                lastCreateBody = body
                val name = JSONObject(body).optString("name", "system-backups")
                201 to JSONObject().put("full_name", "tester/$name").put("private", true).toString()
            }
            method == "GET" && path == "/repos/tester/private-repo/contents/app-backups" -> {
                val sb = StringBuilder("[")
                var first = true
                for ((p, bytes) in files) {
                    if (!first) sb.append(',')
                    first = false
                    sb.append(fileJson(p, bytes).toString())
                }
                if (!first) sb.append(',')
                sb.append("""{"name":"subdir","path":"app-backups/subdir","type":"dir","size":0,"sha":"dirsha"}]""")
                200 to sb.toString()
            }
            method == "GET" && path.startsWith("/repos/tester/private-repo/contents/app-backups/") -> {
                val filePath = path.removePrefix("/repos/tester/private-repo/contents/")
                val bytes = files[filePath]
                if (bytes == null) 404 to """{"message":"Not Found"}"""
                else 200 to fileJson(filePath, bytes).apply {
                    put("content", Base64.getEncoder().encodeToString(bytes))
                    put("encoding", "base64")
                }.toString()
            }
            method == "GET" && path == "/repos/tester/private-repo" ->
                200 to """{"full_name":"tester/private-repo","private":true}"""
            method == "GET" && path == "/repos/tester/public-repo" ->
                200 to """{"full_name":"tester/public-repo","private":false}"""
            method == "PUT" && path.startsWith("/repos/tester/private-repo/contents/") -> {
                putBodies.add(body)
                val filePath = path.removePrefix("/repos/tester/private-repo/contents/")
                val obj = JSONObject(body)
                val decoded = Base64.getDecoder().decode(obj.optString("content", ""))
                files[filePath] = decoded
                val commit = JSONObject().put("sha", "commit-${files.size}-$filePath")
                val contentObj = JSONObject()
                    .put("sha", BackupCrypto.gitBlobSha(decoded))
                    .put("path", filePath)
                    .put("size", decoded.size)
                201 to JSONObject().put("commit", commit).put("content", contentObj).toString()
            }
            else -> 404 to """{"message":"Not Found"}"""
        }
    }

    private fun serveLoop() {
        while (running) {
            try {
                val socket = serverSocket.accept()
                socket.use { sock ->
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                    val requestLine = reader.readLine() ?: return@use
                    val parts = requestLine.split(" ")
                    val method = parts.getOrElse(0) { "GET" }
                    val rawPath = parts.getOrElse(1) { "/" }
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) {
                            val name = line.substring(0, idx).trim().lowercase()
                            val value = line.substring(idx + 1).trim()
                            if (name == "authorization") lastAuth = value
                            if (name == "content-length") contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                    val bodyChars = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(bodyChars, read, contentLength - read)
                        if (n < 0) break
                        read += n
                    }
                    val body = String(bodyChars, 0, read)
                    val (status, response) = try { handle(method, rawPath, body) } catch (e: Exception) { 500 to """{"message":"${e.message}"}""" }
                    val bytes = response.toByteArray(Charsets.UTF_8)
                    val writer = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
                    writer.write("HTTP/1.1 $status OK\r\n")
                    writer.write("Content-Type: application/json\r\n")
                    writer.write("Content-Length: ${bytes.size}\r\n")
                    writer.write("Connection: close\r\n")
                    writer.write("\r\n")
                    writer.flush()
                    sock.getOutputStream().write(bytes)
                    sock.getOutputStream().flush()
                }
            } catch (e: Exception) {
                if (!running) break
            }
        }
    }

    @Before
    fun setUp() {
        files.clear(); putBodies.clear(); lastAuth = null; lastCreateBody = null
        running = true
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverThread = thread(isDaemon = true) { serveLoop() }
        client = GitHubClient("test-token-value", "http://127.0.0.1:${serverSocket.localPort}")
    }

    @After
    fun tearDown() {
        running = false
        try { serverSocket.close() } catch (_: Exception) {}
        serverThread?.join(1000)
    }

    @Test
    fun getUserReturnsLoginAndSendsBearerAuth() {
        val user = client.getUser()
        assertEquals("tester", user.login)
        assertEquals("Bearer test-token-value", lastAuth)
    }

    @Test
    fun getRepoDistinguishesPrivatePublicAndMissing() {
        val priv = client.getRepo("tester", "private-repo")!!
        assertTrue(priv.isPrivate)
        assertEquals("tester/private-repo", priv.fullName)
        val pub = client.getRepo("tester", "public-repo")!!
        assertFalse(pub.isPrivate)
        assertNull(client.getRepo("tester", "missing-repo"))
    }

    @Test
    fun createPrivateRepoSendsPrivateTrueAndReturnsFullName() {
        val repo = client.createPrivateRepo("system-backups")
        assertEquals("tester/system-backups", repo.fullName)
        assertTrue(repo.isPrivate)
        val sent = JSONObject(lastCreateBody!!)
        assertEquals("system-backups", sent.getString("name"))
        assertTrue(sent.getBoolean("private"))
        assertFalse(sent.optBoolean("auto_init", false))
    }

    @Test
    fun listDirectoryReturnsFilesOnly() {
        val content = "backup-one".toByteArray()
        files["app-backups/backup-20261220-050000.json"] = content
        val listed = client.listDirectory("tester", "private-repo", "app-backups")
        assertEquals(1, listed.size)
        assertEquals("backup-20261220-050000.json", listed[0].name)
        assertEquals(content.size.toLong(), listed[0].size)
        assertEquals(BackupCrypto.gitBlobSha(content), listed[0].sha)
        assertTrue(listed.none { it.name == "subdir" })
    }

    @Test
    fun uploadDownloadAndVerifyRoundTrip() {
        val bytes = """{"system-backup":"encrypted-payload"}""".toByteArray()
        val result = client.uploadFile("tester", "private-repo", "app-backups/backup-20261220-050000.json", bytes, "System backup 2026-12-20")
        assertEquals("app-backups/backup-20261220-050000.json", result.path)
        assertEquals(BackupCrypto.gitBlobSha(bytes), result.contentSha)
        assertTrue(result.commitSha.isNotEmpty())

        val downloaded = client.downloadFile("tester", "private-repo", "app-backups/backup-20261220-050000.json")
        assertArrayEquals(bytes, downloaded)

        assertTrue(client.verifyUploaded("tester", "private-repo", "app-backups/backup-20261220-050000.json", bytes))
        val wrongSameSize = bytes.copyOf()
        wrongSameSize[2] = (wrongSameSize[2].toInt() xor 1).toByte()
        assertFalse(client.verifyUploaded("tester", "private-repo", "app-backups/backup-20261220-050000.json", wrongSameSize))
        assertFalse(client.verifyUploaded("tester", "private-repo", "app-backups/missing.json", bytes))
    }

    @Test
    fun secondUploadToSamePathIncludesExistingBlobSha() {
        val path = "app-backups/backup-fixed.json"
        client.uploadFile("tester", "private-repo", path, "first".toByteArray(), "first")
        val firstPut = JSONObject(putBodies[0])
        assertFalse(firstPut.has("sha"))
        val secondBytes = "second-version".toByteArray()
        client.uploadFile("tester", "private-repo", path, secondBytes, "second")
        val secondPut = JSONObject(putBodies[1])
        assertEquals(BackupCrypto.gitBlobSha("first".toByteArray()), secondPut.getString("sha"))
        assertArrayEquals(secondBytes, client.downloadFile("tester", "private-repo", path))
    }

    @Test
    fun getFileReturnsNullForMissingFile() {
        assertNull(client.getFile("tester", "private-repo", "app-backups/nope.json"))
    }
}
