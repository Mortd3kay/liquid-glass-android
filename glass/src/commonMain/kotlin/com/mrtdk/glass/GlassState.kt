package com.mrtdk.glass

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

@Stable
class GlassState {
    internal var areas by mutableStateOf<List<GlassArea>>(emptyList())
        private set

    internal fun registerArea(area: GlassArea) {
        areas = areas + area
    }

    internal fun unregisterArea(area: GlassArea) {
        areas = areas - area
    }

    internal fun updateArea(area: GlassArea) {
        areas = areas.map { if (it.key == area.key) area else it }
    }
}

@Stable
data class GlassArea(
    val key: Any?,
    val position: Offset,
    val size: Size,
    val zIndex: Float
)

