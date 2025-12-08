package com.mrtdk.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import org.intellij.lang.annotations.Language

internal class GlassBackgroundNode(
    var state: GlassState
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var shader: RuntimeShader? = null

    override val shouldAutoInvalidate: Boolean = false

    override fun onAttach() {
        super.onAttach()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shader = RuntimeShader(GLASS_DISPLACEMENT_SHADER)
        }
    }

    override fun onRemeasured(size: IntSize) {
        super.onRemeasured(size)
        updateShaderUniforms(size.toSize())
    }

    override fun onDetach() {
        super.onDetach()
        shader = null
    }

    fun updateShaderUniforms(size: androidx.compose.ui.geometry.Size) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || shader == null) return

        val currentShader = shader!!

        currentShader.setFloatUniform("resolution", size.width, size.height)

        val maxAreas = 10
        val positions = FloatArray(maxAreas * 2)
        val sizes = FloatArray(maxAreas * 2)
        val scales = FloatArray(maxAreas)
        val radii = FloatArray(maxAreas)
        val elevations = FloatArray(maxAreas)
        val centerDistortions = FloatArray(maxAreas)
        val tints = FloatArray(maxAreas * 4)
        val darkness = FloatArray(maxAreas)
        val warpEdges = FloatArray(maxAreas)
        val blurs = FloatArray(maxAreas)

        val areasCount = minOf(state.areas.size, maxAreas)
        currentShader.setIntUniform("elementsCount", areasCount)

        for (i in 0 until areasCount) {
            val area = state.areas[i]
            positions[i * 2] = area.position.x
            positions[i * 2 + 1] = area.position.y
            sizes[i * 2] = area.size.width
            sizes[i * 2 + 1] = area.size.height

            scales[i] = 0.3f
            radii[i] = 16f
            elevations[i] = 8f
            centerDistortions[i] = 0.0f

            tints[i * 4] = 1f
            tints[i * 4 + 1] = 1f
            tints[i * 4 + 2] = 1f
            tints[i * 4 + 3] = 0.2f

            darkness[i] = 0.0f
            warpEdges[i] = 0.8f
            blurs[i] = 0.1f
        }

        currentShader.setFloatUniform("glassPositions", positions)
        currentShader.setFloatUniform("glassSizes", sizes)
        currentShader.setFloatUniform("glassScales", scales)
        currentShader.setFloatUniform("cornerRadii", radii)
        currentShader.setFloatUniform("elevations", elevations)
        currentShader.setFloatUniform("centerDistortions", centerDistortions)
        currentShader.setFloatUniform("glassTints", tints)
        currentShader.setFloatUniform("glassDarkness", darkness)
        currentShader.setFloatUniform("glassWarpEdges", warpEdges)
        currentShader.setFloatUniform("glassBlurs", blurs)
    }


    fun getRenderEffect(): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || shader == null) return null
        return RenderEffect.createRuntimeShaderEffect(shader!!, "contents")
    }

    override fun ContentDrawScope.draw() {
        drawContent()
    }

    companion object {
        @Language("AGSL")
        private val GLASS_DISPLACEMENT_SHADER = """
            uniform float2 resolution;
            uniform shader contents;
            uniform int elementsCount;
            uniform float2 glassPositions[10];
            uniform float2 glassSizes[10];
            uniform float glassScales[10];
            uniform float cornerRadii[10];
            uniform float elevations[10];
            uniform float centerDistortions[10];
            uniform float glassTints[40];
            uniform float glassDarkness[10];
            uniform float glassWarpEdges[10];
            uniform float glassBlurs[10];

            float sdfRoundedRect(float2 p, float2 halfSize, float radius) {
                float2 d = abs(p) - halfSize + radius;
                return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
            }

            float getWarpRegion(float2 localCoord, float2 halfSize, float cornerRadius, float warpEdges) {
                if (warpEdges <= 0.0) return 0.0;
                
                float outerSdf = sdfRoundedRect(localCoord, halfSize, cornerRadius);
                if (outerSdf >= 0.0) return 0.0;
                
                float inset = warpEdges * min(halfSize.x, halfSize.y) * 0.5;
                float2 innerSize = max(halfSize - inset, 0.1);
                float innerRadius = max(cornerRadius * min(innerSize.x / halfSize.x, innerSize.y / halfSize.y), 0.0);
                
                float innerSdf = sdfRoundedRect(localCoord, innerSize, innerRadius);
                return step(0.0, innerSdf);
            }

            float2 applyWarpDistortion(float2 localCoord, float2 halfSize, float cornerRadius, float warpEdges) {
                if (warpEdges <= 0.0) return localCoord;
                
                float inset = warpEdges * min(halfSize.x, halfSize.y) * 0.5;
                float2 innerSize = max(halfSize - inset, 0.1);
                float innerRadius = max(cornerRadius * min(innerSize.x / halfSize.x, innerSize.y / halfSize.y), 0.0);
                
                float innerSdf = sdfRoundedRect(localCoord, innerSize, innerRadius);
                if (innerSdf <= 0.0) return localCoord;
                
                float normalizedDist = clamp(innerSdf / inset, 0.0, 1.0);
                float warpIntensity = normalizedDist * normalizedDist * warpEdges;
                
                float pullStrength = warpIntensity * 0.8;
                float targetScale = max(0.1, 1.0 - pullStrength);
                float2 pulledCoord = localCoord * targetScale;
                
                float2 centerDir = normalize(localCoord);
                float2 radialOffset = centerDir * (warpIntensity * 0.03 * length(localCoord));
                
                if (warpEdges > 0.7 && normalizedDist > 0.8) {
                    float angle = atan(localCoord.y, localCoord.x) + normalizedDist * warpEdges * 0.5;
                    float r = length(pulledCoord);
                    pulledCoord = float2(cos(angle), sin(angle)) * r;
                }
                
                return pulledCoord + radialOffset;
            }

            float2 applyLensEffect(float2 fragCoord, float2 center, float2 size, float cornerRadius, float scale, float centerDistortion) {
                if (scale <= 0.0) return fragCoord;
                
                float2 localCoord = fragCoord - center;
                float2 halfSize = size * 0.5;
                
                float sdf = sdfRoundedRect(localCoord, halfSize, cornerRadius);
                if (sdf >= 0.0) return fragCoord;
                
                float2 rel = localCoord / halfSize;
                float normalizedDist = length(rel) / 1.414;
                
                float baseScale = 1.0 + scale;
                float distortionFactor = 1.0;
                
                if (centerDistortion > 0.0) {
                    float profile = 1.0 - smoothstep(0.0, 1.0, normalizedDist);
                    distortionFactor = 1.0 + centerDistortion * profile;
                }
                
                float finalScale = baseScale * distortionFactor;
                return center + (fragCoord - center) / finalScale;
            }

            float getShadowIntensity(float2 localCoord, float2 halfSize, float cornerRadius, float elevation) {
                if (elevation <= 0.0) return 0.0;
                
                float shadowOffset = elevation * 0.5;
                float shadowBlur = elevation * 2.0;
                
                float2 shadowCoord = localCoord - float2(0.0, shadowOffset);
                float shadowSdf = sdfRoundedRect(shadowCoord, halfSize, cornerRadius);
                float originalSdf = sdfRoundedRect(localCoord, halfSize, cornerRadius);
                
                if (originalSdf <= 0.0 || shadowSdf > shadowBlur) return 0.0;
                
                return (1.0 - shadowSdf / shadowBlur) * 0.15;
            }

            float getRimHighlight(float2 localCoord, float2 halfSize, float cornerRadius) {
                float sdf = sdfRoundedRect(localCoord, halfSize, cornerRadius);
                float rimWidth = 5.0;
                
                if (sdf <= 0.0 || sdf >= rimWidth) return 0.0;
                
                float intensity = (rimWidth - sdf) / rimWidth;
                float verticalPos = localCoord.y / halfSize.y;
                float lightingFactor = mix(1.2, 0.7, (verticalPos + 1.0) * 0.5);
                
                return intensity * 0.8 * lightingFactor;
            }

            float4 main(float2 fragCoord) {
                float2 finalCoord = fragCoord;
                float shadowAlpha = 0.0;
                float rimHighlight = 0.0;
                float4 tintColor = float4(0.0);
                float darknessEffect = 0.0;
                float blurRadius = 0.0;
                float2 surfaceNormal = float2(0.0);
                
                for (int i = 0; i < 10; i++) {
                    if (i >= elementsCount) break;
                    float2 center = glassPositions[i] + glassSizes[i] * 0.5;
                    float2 localCoord = fragCoord - center;
                    float2 halfSize = glassSizes[i] * 0.5;
                    float cornerRadius = cornerRadii[i];
                    
                    float sdf = sdfRoundedRect(localCoord, halfSize, cornerRadius);
                    
                    if (sdf < 0.0 && glassBlurs[i] > 0.0) {
                        blurRadius = max(blurRadius, glassBlurs[i] * 20.0);
                    }
                    
                    float warpRegion = getWarpRegion(localCoord, halfSize, cornerRadius, glassWarpEdges[i]);
                    if (warpRegion > 0.0) {
                        float2 warpedCoord = applyWarpDistortion(localCoord, halfSize, cornerRadius, glassWarpEdges[i]);
                        float2 warpedFragCoord = center + warpedCoord;
                        finalCoord = applyLensEffect(warpedFragCoord, glassPositions[i] + glassSizes[i] * 0.5, 
                                                   glassSizes[i], cornerRadius, glassScales[i], centerDistortions[i]);
                    } else {
                        finalCoord = applyLensEffect(finalCoord, center, glassSizes[i], cornerRadius, 
                                                   glassScales[i], centerDistortions[i]);
                    }
                    
                    shadowAlpha = max(shadowAlpha, getShadowIntensity(localCoord, halfSize, cornerRadius, elevations[i]));
                    rimHighlight = max(rimHighlight, getRimHighlight(localCoord, halfSize, cornerRadius));
                    
                    if (sdf > 0.0 && sdf < 4.0 && surfaceNormal.x == 0.0 && surfaceNormal.y == 0.0) {
                        float epsilon = 1.0;
                        float sdfX = sdfRoundedRect(localCoord + float2(epsilon, 0.0), halfSize, cornerRadius);
                        float sdfY = sdfRoundedRect(localCoord + float2(0.0, epsilon), halfSize, cornerRadius);
                        surfaceNormal = normalize(float2(sdfX - sdf, sdfY - sdf));
                    }
                    
                    if (sdf < 0.0) {
                        float4 elementTint = float4(glassTints[i * 4], glassTints[i * 4 + 1], 
                                                  glassTints[i * 4 + 2], glassTints[i * 4 + 3]);
                        if (elementTint.a > 0.0) {
                            tintColor = mix(tintColor, elementTint, elementTint.a);
                        }
                        
                        float currentDarkness = glassDarkness[i];
                        if (currentDarkness > 0.0) {
                            float maxRadius = min(halfSize.x, halfSize.y) * 0.8;
                            float distanceFromEdge = abs(sdf);
                            if (distanceFromEdge < maxRadius) {
                                float intensity = smoothstep(0.0, 1.0, (maxRadius - distanceFromEdge) / maxRadius);
                                darknessEffect = max(darknessEffect, currentDarkness * intensity);
                            }
                        }
                    }
                }
                
                float4 color = contents.eval(finalCoord);
                
                if (blurRadius > 0.0) {
                    float4 blurredColor = float4(0.0);
                    float totalWeight = 0.0;
                    float invRadius = 1.0 / max(blurRadius, 1.0);
                    
                    for (int dx = -5; dx <= 5; dx++) {
                        for (int dy = -5; dy <= 5; dy++) {
                            float2 offset = float2(float(dx), float(dy)) * blurRadius * 0.4;
                            float distance = length(offset) * invRadius;
                            float weight = exp(-distance * distance * 2.0);
                            blurredColor += contents.eval(finalCoord + offset) * weight;
                            totalWeight += weight;
                        }
                    }
                    color = blurredColor / totalWeight;
                }
                
                if (tintColor.a > 0.0) {
                    color.rgb = mix(color.rgb, tintColor.rgb, tintColor.a * 0.9);
                }
                
                if (darknessEffect > 0.0) {
                    color.rgb = mix(color.rgb, float3(0.0), darknessEffect * 0.5);
                }
                
                if (rimHighlight > 0.0) {
                    float2 reflectionOffset = surfaceNormal * 24.0;
                    float4 reflectedColor = contents.eval(fragCoord + reflectionOffset);
                    reflectedColor.rgb = max(reflectedColor.rgb * 1.8 + 0.35, 0.15);
                    color = mix(color, reflectedColor, rimHighlight);
                }
                
                if (shadowAlpha > 0.0) {
                    color.rgb = mix(color.rgb, float3(0.0), shadowAlpha);
                }
                
                return color;
            }
        """.trimIndent()
    }
}
