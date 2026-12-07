package com.blendforge.data

import android.content.Context
import android.graphics.Bitmap
import com.blendforge.engine.LayerRuntimeBuffers
import com.blendforge.engine.OffscreenExporter
import com.blendforge.model.ProjectState
import com.blendforge.model.ProjectSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    fun projectDir(projectId: String): File = File(projectsRoot, projectId).apply { mkdirs() }

    suspend fun listProjects(): List<ProjectSummary> = withContext(Dispatchers.IO) {
        projectsRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val metaFile = File(dir, "project.json")
                if (!metaFile.exists()) return@mapNotNull null
                runCatching {
                    val state = json.decodeFromString<ProjectState>(metaFile.readText())
                    val thumb = File(dir, "thumb.jpg").takeIf { it.exists() }?.absolutePath
                    ProjectSummary(
                        id = state.id,
                        title = state.title,
                        updatedAtMillis = state.updatedAtMillis,
                        thumbnailPath = thumb,
                        workspaceMode = state.workspaceMode
                    )
                }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAtMillis }
            ?: emptyList()
    }

    suspend fun saveProject(
        state: ProjectState,
        buffers: Map<String, LayerRuntimeBuffers>
    ) = withContext(Dispatchers.IO) {
        val dir = projectDir(state.id)
        val updated = state.copy(updatedAtMillis = System.currentTimeMillis())

        for (layer in updated.layers) {
            val buf = buffers[layer.id] ?: continue
            val imgFile = File(dir, layer.imageFileName)
            if (!imgFile.exists() || buf.sourceDirty) {
                BitmapUtils.saveBitmapPng(buf.sourceBitmap, imgFile)
            }
            val maskName = layer.maskFileName
            val maskBytes = buf.maskBytes
            if (maskName != null && maskBytes != null) {
                File(dir, maskName).writeBytes(maskBytes)
            }
            val shadeName = layer.shadeFileName
            val shadeBmp = buf.shadeBitmap
            if (shadeName != null && shadeBmp != null && !shadeBmp.isRecycled) {
                BitmapUtils.saveBitmapPng(shadeBmp, File(dir, shadeName))
            }
        }

        runCatching {
            val thumb = OffscreenExporter.renderComposite(updated, buffers, maxDimension = 540)
            BitmapUtils.saveBitmapJpeg(thumb, File(dir, "thumb.jpg"), 86)
            thumb.recycle()
        }

        File(dir, "project.json").writeText(json.encodeToString(updated))
    }

    suspend fun loadProject(projectId: String): Pair<ProjectState, Map<String, LayerRuntimeBuffers>>? =
        withContext(Dispatchers.IO) {
            val dir = File(projectsRoot, projectId)
            val metaFile = File(dir, "project.json")
            if (!metaFile.exists()) return@withContext null

            val state = runCatching {
                json.decodeFromString<ProjectState>(metaFile.readText())
            }.getOrNull() ?: return@withContext null

            val buffers = HashMap<String, LayerRuntimeBuffers>()
            for (layer in state.layers) {
                val bmp = BitmapUtils.loadBitmapFromFile(File(dir, layer.imageFileName)) ?: continue
                val maskBytes = layer.maskFileName?.let { name ->
                    val f = File(dir, name)
                    if (f.exists()) f.readBytes() else BitmapUtils.createSolidMask(bmp.width, bmp.height)
                }
                val shadeBmp = layer.shadeFileName?.let { name ->
                    BitmapUtils.loadBitmapFromFile(File(dir, name))
                        ?: BitmapUtils.createNeutralShadeBitmap(bmp.width, bmp.height)
                }
                buffers[layer.id] = LayerRuntimeBuffers(
                    layerId = layer.id,
                    sourceBitmap = bmp,
                    maskBytes = maskBytes,
                    shadeBitmap = shadeBmp
                )
            }
            state to buffers
        }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        File(projectsRoot, projectId).deleteRecursively()
    }

    suspend fun saveLayerAsset(projectId: String, fileName: String, bitmap: Bitmap) =
        withContext(Dispatchers.IO) {
            BitmapUtils.saveBitmapPng(bitmap, File(projectDir(projectId), fileName))
        }
}
