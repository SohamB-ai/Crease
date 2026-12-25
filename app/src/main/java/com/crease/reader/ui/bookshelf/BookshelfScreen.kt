package com.crease.reader.ui.bookshelf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.crease.reader.ui.theme.CreaseTheme
import kotlinx.coroutines.launch

/**
 * Phase 1 Empty Bookshelf Screen featuring the Crease masthead and tactile empty-state card.
 */
@Composable
fun BookshelfScreen(
    onOpenSettings: () -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAddPdfClick: (() -> Unit)? = null
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val handleAddPdf: () -> Unit = {
        if (onAddPdfClick != null) {
            onAddPdfClick()
        } else {
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("SAF PDF picker will be connected in Phase 2.")
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            EditorialTopBar(onOpenSettings = onOpenSettings)
        }
    ) { innerPadding ->
        EmptyBookshelfContent(
            onAddPdfClick = handleAddPdf,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        )
    }
}

@Composable
private fun EditorialTopBar(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Crease",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                thickness = 1.dp,
                color = CreaseTheme.colors.subtleBorder
            )
        }
    }
}

@Composable
private fun EmptyBookshelfContent(
    onAddPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(20.dp),
            color = CreaseTheme.colors.paperElevated,
            border = BorderStroke(1.dp, CreaseTheme.colors.subtleBorder),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyFolioIllustration(
                    modifier = Modifier.size(width = 148.dp, height = 104.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Your shelf is quiet.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Import local PDFs for unhurried, offline reading across novels, manga, and long-strip manhwa.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                FormatCueRow()

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = onAddPdfClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add PDF",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatCueRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FormatPill(label = "Book · LTR")
        FormatPill(label = "Manga · RTL")
        FormatPill(label = "Manhwa · Scroll")
    }
}

@Composable
private fun FormatPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, CreaseTheme.colors.subtleBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

/**
 * Tactile open-book line illustration rendered directly on Canvas using theme tokens.
 */
@Composable
private fun EmptyFolioIllustration(modifier: Modifier = Modifier) {
    val paperBack = MaterialTheme.colorScheme.surfaceContainerLow
    val paperFront = MaterialTheme.colorScheme.background
    val inkColor = MaterialTheme.colorScheme.onSurface
    val borderColor = CreaseTheme.colors.subtleBorder
    val accentColor = MaterialTheme.colorScheme.primary
    val warmTint = CreaseTheme.colors.warmHighlight

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val centerX = w * 0.5f

        // Soft paper backing sheet
        drawRoundRect(
            color = paperBack,
            topLeft = Offset(w * 0.08f, h * 0.16f),
            size = Size(w * 0.84f, h * 0.76f),
            cornerRadius = CornerRadius(12f, 12f)
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(w * 0.08f, h * 0.16f),
            size = Size(w * 0.84f, h * 0.76f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = 2.5f)
        )

        // Open folio spread path
        val folioPath = Path().apply {
            moveTo(w * 0.13f, h * 0.19f)
            cubicTo(
                w * 0.27f, h * 0.16f,
                w * 0.40f, h * 0.20f,
                centerX, h * 0.28f
            )
            cubicTo(
                w * 0.60f, h * 0.20f,
                w * 0.73f, h * 0.16f,
                w * 0.87f, h * 0.19f
            )
            lineTo(w * 0.87f, h * 0.84f)
            cubicTo(
                w * 0.73f, h * 0.81f,
                w * 0.60f, h * 0.84f,
                centerX, h * 0.91f
            )
            cubicTo(
                w * 0.40f, h * 0.84f,
                w * 0.27f, h * 0.81f,
                w * 0.13f, h * 0.84f
            )
            close()
        }

        drawPath(path = folioPath, color = paperFront)
        drawPath(
            path = folioPath,
            color = inkColor.copy(alpha = 0.78f),
            style = Stroke(width = 3f, join = StrokeJoin.Round)
        )

        // Warm spine crease glow + terracotta crease rule
        drawLine(
            color = warmTint,
            start = Offset(centerX, h * 0.28f),
            end = Offset(centerX, h * 0.90f),
            strokeWidth = 10f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = accentColor,
            start = Offset(centerX, h * 0.28f),
            end = Offset(centerX, h * 0.91f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )

        // Subtle terracotta ribbon bookmark peeking at top-right page
        val ribbonPath = Path().apply {
            moveTo(w * 0.71f, h * 0.11f)
            lineTo(w * 0.77f, h * 0.11f)
            lineTo(w * 0.77f, h * 0.36f)
            lineTo(w * 0.74f, h * 0.31f)
            lineTo(w * 0.71f, h * 0.36f)
            close()
        }
        drawPath(path = ribbonPath, color = accentColor)

        // Delicate left-page editorial line rules
        val lineStroke = 2.5f
        listOf(0.38f, 0.49f, 0.60f, 0.71f).forEachIndexed { index, yRatio ->
            val endX = if (index == 3) 0.38f else 0.43f
            drawLine(
                color = borderColor,
                start = Offset(w * 0.21f, h * yRatio),
                end = Offset(w * endX, h * (yRatio + 0.02f)),
                strokeWidth = lineStroke,
                cap = StrokeCap.Round
            )
        }

        // Delicate right-page panel frame hint
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(w * 0.57f, h * 0.42f),
            size = Size(w * 0.22f, h * 0.30f),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 2.5f)
        )
    }
}

@Preview(showBackground = true, name = "Bookshelf Empty - Light")
@Composable
private fun BookshelfScreenLightPreview() {
    CreaseTheme(darkTheme = false) {
        BookshelfScreen(
            onOpenSettings = {},
            onOpenBook = {}
        )
    }
}

@Preview(showBackground = true, name = "Bookshelf Empty - Dark")
@Composable
private fun BookshelfScreenDarkPreview() {
    CreaseTheme(darkTheme = true) {
        BookshelfScreen(
            onOpenSettings = {},
            onOpenBook = {}
        )
    }
}
