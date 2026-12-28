package dev.dualsense.update.firmware

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Lança [IOException] quando a resposta não é 200 ou passa de `maxBytes`. */
fun interface HttpClient {
    fun get(url: String, maxBytes: Int): ByteArray
}

class UrlConnectionHttpClient(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 30_000,
) : HttpClient {
    override fun get(url: String, maxBytes: Int): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw HttpStatusException(status)
            return connection.inputStream.use { input ->
                // Um byte a mais denuncia arquivos maiores que o limite sem lê-los inteiros.
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (output.size() <= maxBytes) {
                    val read = input.read(buffer)
                    if (read < 0) return@use output.toByteArray()
                    output.write(buffer, 0, read)
                }
                throw IOException("Resposta maior que $maxBytes bytes")
            }
        } finally {
            connection.disconnect()
        }
    }
}

class HttpStatusException(val status: Int) : IOException("HTTP $status")
