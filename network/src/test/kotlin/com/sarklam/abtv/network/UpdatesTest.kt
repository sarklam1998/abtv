package com.sarklam.abtv.network

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class UpdatesTest {
    private val bytes = "fake apk".toByteArray()
    private val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private val sums = "$hash  abtv-0.1.0-armeabi-v7a.apk\n$hash  abtv-0.1.0-arm64-v8a.apk\n"

    @Test fun selectionAndDowngradeProtection() {
        val apk = parseChecksums(sums, listOf("arm64-v8a","armeabi-v7a"))
        assertEquals("arm64-v8a", apk.abi)
        assertEquals("armeabi-v7a", parseChecksums(sums, listOf("armeabi-v7a")).abi)
        val r = AppRelease(apk, 20)
        assertTrue(r.newerThan("0.0.9", 19))
        assertTrue(r.newerThan("0.1.0", 19))
        assertFalse(r.newerThan("0.1.0", 20))
        assertFalse(r.newerThan("0.2.0", 19))
        assertEquals(UpdateRoute.Direct, UpdateRoute.saved("bad"))
        for (bad in listOf("<html>", sums + sums, sums.replaceFirst("0.1.0","0.2.0"), sums.replace("abtv-", "../"))) {
            assertThrows(IllegalArgumentException::class.java) { parseChecksums(bad, listOf("arm64-v8a")) }
        }
    }

    @Test fun routesAndIntegrity() = runBlocking {
        for (route in UpdateRoute.entries) {
            val urls = mutableListOf<String>()
            val client = UpdateClient(OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                urls.add(req.url.toString())
                val body = when (req.url.pathSegments.last()) {
                    "SHA256SUMS" -> sums.toByteArray()
                    "build.number" -> "20\n".toByteArray()
                    else -> bytes
                }
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(body.toResponseBody()).build()
            }.build())
            val version = client.check(route, listOf("arm64-v8a"))
            assertEquals(20L, version.code)
            val file = File.createTempFile("update", ".apk")
            try {
                client.download(route, version.apk, file) { _, _ -> }
                assertArrayEquals(bytes, file.readBytes())
                val base = (if (route.host.isEmpty()) "" else "https://${route.host}/") +
                    "https://github.com/sarklam1998/abtv/releases/"
                assertEquals(listOf("latest/download/SHA256SUMS", "download/v0.1.0/build.number",
                    "download/v0.1.0/abtv-0.1.0-arm64-v8a.apk").map { base + it }, urls)
                val corrupt = version.apk.copy(digest = "0".repeat(64))
                assertTrue(runCatching { client.download(route, corrupt, file) { _, _ -> } }.isFailure)
            } finally { file.delete() }
        }
    }
}
