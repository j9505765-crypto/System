package com.system.habits.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

data class GhUser(val login: String)
data class GhRepo(val fullName: String, val isPrivate: Boolean)
data class GhFile(val name: String, val path: String, val size: Long, val sha: String)
data class GhUploadResult(val commitSha: String, val contentSha: String, val path: String)

class GitHubException(val status: Int, message: String) : IOException("GitHub HTTP $status: $message")

class GitHubClient(
    private val token: String,
    private val baseUrl: String = "https://api.github.com"
) {
    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun encodePath(path: String): String = path.split("/").joinToString("/") { encodeSegment(it) }

    private data class HttpResult(val status: Int, val body: String)

    private fun request(method: String, path: String, body: JSONObject? = null): HttpResult {
        val url = URL(baseUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "LevelUp-Android")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.run { bufferedReader(Charsets.UTF_8).readText() } ?: ""
            return HttpResult(status, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun errorMessage(body: String): String = try {
        JSONObject(body).optString("message", body.take(200))
    } catch (e: Exception) {
        body.take(200)
    }

    fun getUser(): GhUser {
        val r = request("GET", "/user")
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        return GhUser(JSONObject(r.body).optString("login"))
    }

    fun getRepo(owner: String, repo: String): GhRepo? {
        val r = request("GET", "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}")
        if (r.status == 404) return null
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val o = JSONObject(r.body)
        return GhRepo(o.optString("full_name"), o.optBoolean("private", false))
    }

    fun createPrivateRepo(name: String): GhRepo {
        val body = JSONObject().apply {
            put("name", name)
            put("private", true)
            put("auto_init", false)
            put("description", "Encrypted LevelUp app backups (private)")
        }
        val r = request("POST", "/user/repos", body)
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val o = JSONObject(r.body)
        return GhRepo(o.optString("full_name"), o.optBoolean("private", true))
    }

    fun listDirectory(owner: String, repo: String, dir: String): List<GhFile> {
        val r = request("GET", "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(dir)}")
        if (r.status == 404) return emptyList()
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val arr = JSONArray(r.body)
        val out = mutableListOf<GhFile>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("type") != "file") continue
            out.add(
                GhFile(
                    name = o.optString("name"),
                    path = o.optString("path"),
                    size = o.optLong("size", 0),
                    sha = o.optString("sha")
                )
            )
        }
        return out
    }

    fun getFile(owner: String, repo: String, path: String): GhFile? {
        val r = request("GET", "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}")
        if (r.status == 404) return null
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val o = JSONObject(r.body)
        return GhFile(o.optString("name"), o.optString("path"), o.optLong("size", 0), o.optString("sha"))
    }

    fun uploadFile(owner: String, repo: String, path: String, content: ByteArray, message: String): GhUploadResult {
        val body = JSONObject().apply {
            put("message", message)
            put("content", Base64.getEncoder().encodeToString(content))
        }
        // If a file with this exact unique name already exists, GitHub requires its blob sha to update.
        getFile(owner, repo, path)?.let { existing -> body.put("sha", existing.sha) }
        val r = request("PUT", "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}", body)
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val o = JSONObject(r.body)
        val commitSha = o.optJSONObject("commit")?.optString("sha", "") ?: ""
        val contentSha = o.optJSONObject("content")?.optString("sha", "") ?: ""
        return GhUploadResult(commitSha, contentSha, path)
    }

    fun downloadFile(owner: String, repo: String, path: String): ByteArray {
        val r = request("GET", "/repos/${encodeSegment(owner)}/${encodeSegment(repo)}/contents/${encodePath(path)}")
        if (r.status !in 200..299) throw GitHubException(r.status, errorMessage(r.body))
        val o = JSONObject(r.body)
        val encoded = o.optString("content", "").replace("\\s".toRegex(), "")
        return Base64.getDecoder().decode(encoded)
    }

    fun verifyUploaded(owner: String, repo: String, path: String, expected: ByteArray): Boolean {
        val file = getFile(owner, repo, path) ?: return false
        return file.size == expected.size.toLong() && file.sha == BackupCrypto.gitBlobSha(expected)
    }
}
