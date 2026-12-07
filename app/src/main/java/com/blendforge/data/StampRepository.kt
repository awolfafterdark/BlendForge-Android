package com.blendforge.data

import android.content.Context
import android.graphics.Bitmap
import com.blendforge.model.FacingAngle
import com.blendforge.model.StampItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class StampRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val stampsRoot: File
        get() = File(context.filesDir, "stamps").apply { mkdirs() }

    private val indexFile: File
        get() = File(stampsRoot, "stamps.json")

    suspend fun listStamps(): List<StampItem> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            json.decodeFromString<List<StampItem>>(indexFile.readText())
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    suspend fun saveStamp(
        name: String,
        cutoutBitmap: Bitmap,
        facingAngle: FacingAngle = FacingAngle.FRONT
    ): StampItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val fileName = "stamp_$id.png"
        BitmapUtils.saveBitmapPng(cutoutBitmap, File(stampsRoot, fileName))

        val item = StampItem(
            id = id,
            name = name,
            imageFileName = fileName,
            facingAngle = facingAngle
        )
        val updated = listStamps() + item
        indexFile.writeText(json.encodeToString(updated))
        item
    }

    suspend fun loadStampBitmap(item: StampItem): Bitmap? = withContext(Dispatchers.IO) {
        BitmapUtils.loadBitmapFromFile(File(stampsRoot, item.imageFileName))
    }

    fun stampFile(item: StampItem): File = File(stampsRoot, item.imageFileName)

    suspend fun deleteStamp(stampId: String) = withContext(Dispatchers.IO) {
        val all = listStamps()
        val target = all.firstOrNull { it.id == stampId }
        if (target != null) {
            File(stampsRoot, target.imageFileName).delete()
        }
        val remaining = all.filterNot { it.id == stampId }
        indexFile.writeText(json.encodeToString(remaining))
    }
}
