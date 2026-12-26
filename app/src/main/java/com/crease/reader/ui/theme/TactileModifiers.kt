package com.crease.reader.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crease.reader.R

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

/**
 * Renders Crease's adaptive launcher app icon inside a crisp tactile stationery badge.
 */
@Composable
fun CreaseAppIconBadge(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    shadowOffset: Dp = 2.dp,
    borderWidth: Dp = 1.5.dp,
    contentDescription: String? = null
) {
    TactileSurface(
        containerColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(cornerRadius),
        cornerRadius = cornerRadius,
        shadowOffset = shadowOffset,
        borderWidth = borderWidth,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_background),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.62f
                        scaleY = 1.62f
                        translationY = -size.height * 0.045f
                    }
            )
        }
    }
}
