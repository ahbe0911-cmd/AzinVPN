// SPDX-License-Identifier: GPL-3.0-only
package org.azin.vpn.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.azin.vpn.domain.SubscriptionParser
import org.azin.vpn.domain.SubscriptionContent
import org.azin.vpn.domain.SubscriptionUsage
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class SubscriptionFailure(val reason: String) : Exception(reason)
class Download(val content: SubscriptionContent, val usage: SubscriptionUsage)
@Singleton
class SubscriptionClient @Inject constructor() {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    fun validatedUrl(input: String): String {
        val url = input.trim().toHttpUrlOrNull() ?: throw SubscriptionFailure("invalid_url")
        if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null)
            throw SubscriptionFailure("https_required")
        return url.toString()
    }
    suspend fun download(input: String): Download = withContext(Dispatchers.IO) {
        val url = validatedUrl(input)
        try {
            http.newCall(Request.Builder().url(url).header("User-Agent", "AzinVPN/1.0").build()).execute().use { r ->
                if (!r.isSuccessful) throw SubscriptionFailure("http_${r.code}")
                val body = r.body ?: throw SubscriptionFailure("empty_body")
                val limit = SubscriptionParser.MAX_BYTES
                if (body.contentLength() > limit) throw SubscriptionFailure("body_too_large")
                val bytes = ByteArrayOutputStream()
                body.byteStream().use { stream ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = stream.read(buffer); if (count < 0) break
                        if (bytes.size() + count > limit) throw SubscriptionFailure("body_too_large")
                        bytes.write(buffer,0,count)
                    }
                }
                val parsed = try { SubscriptionParser.parse(bytes.toString("UTF-8")) }
                    catch (_: IllegalArgumentException) { throw SubscriptionFailure("invalid_subscription") }
                if (parsed.profiles.isEmpty()) throw SubscriptionFailure("no_valid_profiles")
                Download(parsed, SubscriptionUsage.parse(r.header("subscription-userinfo")))
            }
        } catch (e: SubscriptionFailure) { throw e }
          catch (e: java.io.IOException) { throw SubscriptionFailure("network_error") }
    }
}
