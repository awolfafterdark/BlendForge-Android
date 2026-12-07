package com.blendforge.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.blendforge.model.EditorToolMode
import com.blendforge.model.SaveCameraBehavior
import com.blendforge.model.UserSettings
import com.blendforge.model.WorkspaceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.blendForgeDataStore: DataStore<Preferences> by preferencesDataStore(name = "blendforge_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BRUSH_MONITOR = booleanPreferencesKey("brush_monitor")
        val BRUSH_TIP_VISIBLE = booleanPreferencesKey("brush_tip_visible")
        val SAVE_CAMERA_PHOTOS = stringPreferencesKey("save_camera_photos")
        val SHOW_MAGIC_CUTOUT = booleanPreferencesKey("show_magic_cutout")
        val FULL_SCREEN_ENABLED = booleanPreferencesKey("full_screen_enabled")
        val DOUBLE_TAP_MODE_SWITCH = booleanPreferencesKey("double_tap_mode_switch")
        val OUT_OF_BOUNDS_DIMMING = booleanPreferencesKey("out_of_bounds_dimming")
        val LEFT_HANDED_MODE = booleanPreferencesKey("left_handed_mode")
        val AUTO_ROTATE_IMAGE = booleanPreferencesKey("auto_rotate_image")
        val DEFAULT_WORKSPACE_MODE = stringPreferencesKey("default_workspace_mode")
        val REMEMBER_MODE_PER_PROJECT = booleanPreferencesKey("remember_mode_per_project")
        val PINNED_MEDIUM_TOOLS = stringPreferencesKey("pinned_medium_tools")
    }

    val settingsFlow: Flow<UserSettings> = context.blendForgeDataStore.data.map { prefs ->
        val pinned = prefs[Keys.PINNED_MEDIUM_TOOLS]
            ?.split(",")
            ?.mapNotNull { name -> runCatching { EditorToolMode.valueOf(name) }.getOrNull() }
            ?: emptyList()

        UserSettings(
            brushMonitor = prefs[Keys.BRUSH_MONITOR] ?: true,
            brushTipVisible = prefs[Keys.BRUSH_TIP_VISIBLE] ?: false,
            saveCameraPhotos = prefs[Keys.SAVE_CAMERA_PHOTOS]
                ?.let { runCatching { SaveCameraBehavior.valueOf(it) }.getOrNull() }
                ?: SaveCameraBehavior.ASK_ME,
            showMagicCutoutOnLoad = prefs[Keys.SHOW_MAGIC_CUTOUT] ?: true,
            fullScreenEnabled = prefs[Keys.FULL_SCREEN_ENABLED] ?: false,
            doubleTapModeSwitch = prefs[Keys.DOUBLE_TAP_MODE_SWITCH] ?: true,
            outOfBoundsDimming = prefs[Keys.OUT_OF_BOUNDS_DIMMING] ?: false,
            leftHandedMode = prefs[Keys.LEFT_HANDED_MODE] ?: false,
            autoRotateImage = prefs[Keys.AUTO_ROTATE_IMAGE] ?: false,
            defaultWorkspaceMode = prefs[Keys.DEFAULT_WORKSPACE_MODE]
                ?.let { runCatching { WorkspaceMode.valueOf(it) }.getOrNull() }
                ?: WorkspaceMode.CASUAL,
            rememberModePerProject = prefs[Keys.REMEMBER_MODE_PER_PROJECT] ?: true,
            pinnedMediumTools = pinned
        )
    }

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.blendForgeDataStore.edit { prefs ->
            val current = UserSettings(
                brushMonitor = prefs[Keys.BRUSH_MONITOR] ?: true,
                brushTipVisible = prefs[Keys.BRUSH_TIP_VISIBLE] ?: false,
                saveCameraPhotos = prefs[Keys.SAVE_CAMERA_PHOTOS]
                    ?.let { runCatching { SaveCameraBehavior.valueOf(it) }.getOrNull() }
                    ?: SaveCameraBehavior.ASK_ME,
                showMagicCutoutOnLoad = prefs[Keys.SHOW_MAGIC_CUTOUT] ?: true,
                fullScreenEnabled = prefs[Keys.FULL_SCREEN_ENABLED] ?: false,
                doubleTapModeSwitch = prefs[Keys.DOUBLE_TAP_MODE_SWITCH] ?: true,
                outOfBoundsDimming = prefs[Keys.OUT_OF_BOUNDS_DIMMING] ?: false,
                leftHandedMode = prefs[Keys.LEFT_HANDED_MODE] ?: false,
                autoRotateImage = prefs[Keys.AUTO_ROTATE_IMAGE] ?: false,
                defaultWorkspaceMode = prefs[Keys.DEFAULT_WORKSPACE_MODE]
                    ?.let { runCatching { WorkspaceMode.valueOf(it) }.getOrNull() }
                    ?: WorkspaceMode.CASUAL,
                rememberModePerProject = prefs[Keys.REMEMBER_MODE_PER_PROJECT] ?: true,
                pinnedMediumTools = prefs[Keys.PINNED_MEDIUM_TOOLS]
                    ?.split(",")
                    ?.mapNotNull { name -> runCatching { EditorToolMode.valueOf(name) }.getOrNull() }
                    ?: emptyList()
            )
            val next = transform(current)
            prefs[Keys.BRUSH_MONITOR] = next.brushMonitor
            prefs[Keys.BRUSH_TIP_VISIBLE] = next.brushTipVisible
            prefs[Keys.SAVE_CAMERA_PHOTOS] = next.saveCameraPhotos.name
            prefs[Keys.SHOW_MAGIC_CUTOUT] = next.showMagicCutoutOnLoad
            prefs[Keys.FULL_SCREEN_ENABLED] = next.fullScreenEnabled
            prefs[Keys.DOUBLE_TAP_MODE_SWITCH] = next.doubleTapModeSwitch
            prefs[Keys.OUT_OF_BOUNDS_DIMMING] = next.outOfBoundsDimming
            prefs[Keys.LEFT_HANDED_MODE] = next.leftHandedMode
            prefs[Keys.AUTO_ROTATE_IMAGE] = next.autoRotateImage
            prefs[Keys.DEFAULT_WORKSPACE_MODE] = next.defaultWorkspaceMode.name
            prefs[Keys.REMEMBER_MODE_PER_PROJECT] = next.rememberModePerProject
            prefs[Keys.PINNED_MEDIUM_TOOLS] = next.pinnedMediumTools.joinToString(",") { it.name }
        }
    }
}
