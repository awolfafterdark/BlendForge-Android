package com.blendforge.model

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

class UndoManager(private val maxHistory: Int = 25) {

    data class Snapshot(
        val project: ProjectState,
        val activeLayerId: String?,
        val compressedMask: ByteArray? = null
    )

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushState(project: ProjectState, activeLayerId: String?, rawMask: ByteArray? = null) {
        val compressed = rawMask?.let { compress(it) }
        undoStack.addLast(Snapshot(project, activeLayerId, compressed))
        if (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(currentProject: ProjectState, currentActiveId: String?, currentMask: ByteArray?): Pair<ProjectState, ByteArray?>? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(Snapshot(currentProject, currentActiveId, currentMask?.let { compress(it) }))
        return prev.project to prev.compressedMask?.let { decompress(it) }
    }

    fun redo(currentProject: ProjectState, currentActiveId: String?, currentMask: ByteArray?): Pair<ProjectState, ByteArray?>? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(Snapshot(currentProject, currentActiveId, currentMask?.let { compress(it) }))
        return next.project to next.compressedMask?.let { decompress(it) }
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    private fun compress(data: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        DeflaterOutputStream(baos).use { it.write(data) }
        return baos.toByteArray()
    }

    private fun decompress(data: ByteArray): ByteArray {
        val bais = ByteArrayInputStream(data)
        return InflaterInputStream(bais).use { it.readBytes() }
    }
}
