package com.mrtdk.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
fun rememberGlassState(): GlassState {
    return remember { GlassState() }
}

expect fun Modifier.glassBackground(
    state: GlassState
): Modifier

expect fun Modifier.glassEffect(
    state: GlassState,
    zIndex: Float = 0f,
    key: Any? = null
): Modifier

