package com.crease.reader.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a crisp stationery-style offset shadow behind a rounded rectangle without blur.
 */
fun Modifier.tactileOffsetShadow(
    shadowColor: Color,
    cornerRadius: Dp = 20.dp,
    offset: Dp = 3.dp
): Modifier = this.drawBehind {
    val offsetPx = offset.toPx()
    val radiusPx = cornerRadius.toPx()
    drawRoundRect(
        color = shadowColor,
        topLeft = Offset(offsetPx, offsetPx),
        size = size,
        cornerRadius = CornerRadius(radiusPx, radiusPx)
    )
}

/**
 * Reusable stationery card/pill container with crisp ink border and hard offset shadow.
 */
@Composable
fun TactileSurface(
    containerColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    cornerRadius: Dp = 20.dp,
    shadowOffset: Dp = 3.dp,
    borderWidth: Dp = 1.5.dp,
    borderColor: Color = CreaseTheme.colors.tactileInk,
    shadowColor: Color = CreaseTheme.colors.tactileInk,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier.tactileOffsetShadow(
            shadowColor = shadowColor,
            cornerRadius = cornerRadius,
            offset = shadowOffset
        ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(content = content)
    }
}
