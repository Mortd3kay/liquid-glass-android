package com.mrtdk.glass

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo

actual fun Modifier.glassBackground(
    state: GlassState
): Modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    this then GlassBackgroundElement(state = state)
} else {
    this
}

actual fun Modifier.glassEffect(
    state: GlassState,
    zIndex: Float,
    key: Any?
): Modifier = this then GlassEffectElement(
    state = state,
    zIndex = zIndex,
    key = key
)

private data class GlassBackgroundElement(
    val state: GlassState
) : ModifierNodeElement<GlassBackgroundNode>() {
    override fun create(): GlassBackgroundNode = GlassBackgroundNode(
        state = state
    )

    override fun update(node: GlassBackgroundNode) {
        node.state = state
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassBackground"
        properties["state"] = state
    }
}

private data class GlassEffectElement(
    val state: GlassState,
    val zIndex: Float,
    val key: Any?
) : ModifierNodeElement<GlassEffectNode>() {
    override fun create(): GlassEffectNode = GlassEffectNode(
        state = state,
        zIndex = zIndex,
        key = key
    )

    override fun update(node: GlassEffectNode) {
        node.state = state
        node.zIndex = zIndex
        node.key = key
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassEffect"
        properties["state"] = state
        properties["zIndex"] = zIndex
        properties["key"] = key
    }
}

