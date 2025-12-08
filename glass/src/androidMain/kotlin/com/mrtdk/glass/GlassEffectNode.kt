package com.mrtdk.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.unit.toSize

internal class GlassEffectNode(
    var state: GlassState,
    var zIndex: Float,
    var key: Any?
) : Modifier.Node(),
    GlobalPositionAwareModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var currentArea: GlassArea? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val position = coordinates.positionInRoot()
        val size = coordinates.size.toSize()

        val area = GlassArea(
            key = key ?: this,
            position = position,
            size = size,
            zIndex = zIndex
        )

        if (currentArea == null) {
            state.registerArea(area)
        } else {
            state.updateArea(area)
        }
        currentArea = area
    }

    override fun onDetach() {
        super.onDetach()
        currentArea?.let { state.unregisterArea(it) }
        currentArea = null
    }
}

