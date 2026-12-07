package com.blendforge.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class StockPhotoItem(
    val id: String,
    val title: String,
    val author: String,
    val thumbUrl: String,
    val fullUrl: String
)

/**
 * Zero-API-key stock photo search backed by Wikimedia Commons public media API.
 * Great for finding high-res animal heads, dogs, wolves, backgrounds, and textures right in-app.
 */
object StockPhotoRepository {

    suspend fun searchPhotos(query: String, limit: Int = 24): List<StockPhotoItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            runCatching {
                val encoded = URLEncoder.encode("$trimmed filetype:bitmap", "UTF-8")
                val apiUrl =
                    "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                    "&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=$limit" +
                    "&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=600&format=json"

                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "BlendForgeAndroid/1.0")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val root = JSONObject(body)
                val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return@runCatching emptyList()
                val results = ArrayList<StockPhotoItem>()
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val page = pages.optJSONObject(key) ?: continue
                    val infoArr = page.optJSONArray("imageinfo") ?: continue
                    if (infoArr.length() == 0) continue
                    val info = infoArr.getJSONObject(0)
                    val fullUrl = info.optString("url")
                    val thumbUrl = info.optString("thumburl").ifBlank { fullUrl }
                    if (!fullUrl.endsWith(".jpg", true) &&
                        !fullUrl.endsWith(".jpeg", true) &&
                        !fullUrl.endsWith(".png", true)
                    ) continue

                    val meta = info.optJSONObject("extmetadata")
                    val rawArtist = meta?.optJSONObject("Artist")?.optString("value") ?: "Wikimedia Commons"
                    val cleanArtist = rawArtist.replace(Regex("<[^>]*>"), "").trim().take(36)
                        .ifBlank { "Wikimedia Commons" }
                    val title = page.optString("title").removePrefix("File:").take(42)

                    results.add(
                        StockPhotoItem(
                            id = key,
                            title = title,
                            author = cleanArtist,
                            thumbUrl = thumbUrl,
                            fullUrl = fullUrl
                        )
                    )
                }
                results
            }.getOrDefault(emptyList())
        }

    suspend fun downloadBitmap(url: String, maxDim: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("User-Agent", "BlendForgeAndroid/1.0")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}
