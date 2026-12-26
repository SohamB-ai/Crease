package com.crease.reader.ui.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.crease.reader.MainActivity
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.ReadingSessionDao
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.usecase.EstimateTimeLeftUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.io.File

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ContinueReadingWidgetEntryPoint {
    fun bookDao(): BookDao
    fun readingSessionDao(): ReadingSessionDao
    fun estimateTimeLeftUseCase(): EstimateTimeLeftUseCase
}

private data class WidgetBookSnapshot(
    val book: Book,
    val coverBitmap: Bitmap?,
    val estimatedTimeLeft: String?
)

/**
 * Jetpack Glance home-screen widget matching the Stitch "Continue Reading" card aesthetic
 * with 1-tap deep-link launch straight into `Reader(bookId)`.
 */
class ContinueReadingWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = loadSnapshot(context)

        provideContent {
            GlanceTheme {
                ContinueReadingWidgetContent(
                    context = context,
                    snapshot = snapshot
                )
            }
        }
    }

    private suspend fun loadSnapshot(context: Context): WidgetBookSnapshot? {
        return runCatching {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                ContinueReadingWidgetEntryPoint::class.java
            )
            val bookDao = entryPoint.bookDao()
            val sessionDao = entryPoint.readingSessionDao()
            val estimator = entryPoint.estimateTimeLeftUseCase()

            val allBooks = bookDao.observeAllBooks().first().map { it.toDomain() }
            val recent = bookDao.observeMostRecentBook().first()?.toDomain() ?: allBooks.firstOrNull()
                ?: return@runCatching null

            val allSessions = sessionDao.observeAllSessions().first().map { it.toDomain() }
            val modeIds = allBooks.filter { it.readingMode == recent.readingMode }.map { it.id }.toSet()
            val bookSessions = allSessions.filter { it.bookId == recent.id }
            val modeSessions = allSessions.filter { it.bookId in modeIds }
            val eta = estimator.formatTimeLeft(recent, bookSessions, modeSessions)
            val cover = decodeWidgetCoverBitmap(recent.coverImagePath)

            WidgetBookSnapshot(
                book = recent,
                coverBitmap = cover,
                estimatedTimeLeft = eta
            )
        }.getOrNull()
    }

    private fun decodeWidgetCoverBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while ((bounds.outWidth / (sampleSize * 2)) >= 140 &&
                (bounds.outHeight / (sampleSize * 2)) >= 200
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }
}

@Composable
private fun ContinueReadingWidgetContent(
    context: Context,
    snapshot: WidgetBookSnapshot?
) {
    val inkColor = ColorProvider(Color(0xFF1E172A))
    val creamColor = ColorProvider(Color(0xFFFCF9FF))
    val apricotColor = ColorProvider(Color(0xFFEFE6FF))
    val secondaryInk = ColorProvider(Color(0xFF5D5370))
    val purpleAccent = ColorProvider(Color(0xFFC2A8FF))
    val purpleOnAccent = ColorProvider(Color(0xFF1E172A))

    val targetIntent = if (snapshot != null) {
        Intent(context, MainActivity::class.java).apply {
            action = "com.crease.reader.ACTION_OPEN_BOOK_${snapshot.book.id}"
            putExtra(MainActivity.EXTRA_OPEN_BOOK_ID, snapshot.book.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    } else {
        Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    // Crisp 1.5dp Espresso ink border around Warm Apricot / Butter Cream stationery card
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(inkColor)
            .cornerRadius(22.dp)
            .padding(1.5.dp)
            .clickable(actionStartActivity(targetIntent))
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(if (snapshot != null) apricotColor else creamColor)
                .cornerRadius(20.dp)
                .padding(12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (snapshot == null) {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.Start
                ) {
                    Box(
                        modifier = GlanceModifier
                            .background(apricotColor)
                            .cornerRadius(99.dp)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "CREASE OFFLINE READER",
                            style = TextStyle(
                                color = inkColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Text(
                        text = "Your shelf is ready for a story",
                        style = TextStyle(
                            color = inkColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Tap to import a PDF, CBZ, or EPUB.",
                        style = TextStyle(
                            color = secondaryInk,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                }
            } else {
                val book = snapshot.book
                val (badgeBg, accentColor) = when (book.readingMode) {
                    ReadingMode.BOOK -> ColorProvider(Color(0xFFFFF3CD)) to ColorProvider(Color(0xFFFFB703))
                    ReadingMode.MANGA -> ColorProvider(Color(0xFFFFE3EB)) to ColorProvider(Color(0xFFFF4D79))
                    ReadingMode.MANHWA -> ColorProvider(Color(0xFFDCF8EE)) to ColorProvider(Color(0xFF1FC28B))
                }

                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Framed Cover Thumbnail
                    Box(
                        modifier = GlanceModifier
                            .width(64.dp)
                            .height(92.dp)
                            .background(inkColor)
                            .cornerRadius(11.dp)
                            .padding(1.5.dp)
                    ) {
                        if (snapshot.coverBitmap != null) {
                            Image(
                                provider = ImageProvider(snapshot.coverBitmap),
                                contentDescription = "${book.title} cover",
                                contentScale = ContentScale.Crop,
                                modifier = GlanceModifier
                                    .fillMaxSize()
                                    .cornerRadius(9.dp)
                            )
                        } else {
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxSize()
                                    .background(badgeBg)
                                    .cornerRadius(9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = book.fileFormat.name,
                                    style = TextStyle(
                                        color = inkColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.width(12.dp))

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = GlanceModifier
                                    .background(inkColor)
                                    .cornerRadius(99.dp)
                                    .padding(1.dp)
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .background(badgeBg)
                                        .cornerRadius(99.dp)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    val formatSuffix = if (book.fileFormat != FileFormat.PDF) {
                                        " · ${book.fileFormat.name}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${book.readingMode.name}$formatSuffix",
                                        style = TextStyle(
                                            color = inkColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = GlanceModifier.width(6.dp))

                            Text(
                                text = "${book.progressPercent}%",
                                style = TextStyle(
                                    color = inkColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = GlanceModifier.height(5.dp))

                        Text(
                            text = book.title,
                            style = TextStyle(
                                color = inkColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 2
                        )

                        Spacer(modifier = GlanceModifier.height(3.dp))

                        val etaPart = snapshot.estimatedTimeLeft?.let { " • $it" }.orEmpty()
                        Text(
                            text = "Page ${book.currentPage + 1} of ${book.totalPages}$etaPart",
                            style = TextStyle(
                                color = secondaryInk,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )

                        Spacer(modifier = GlanceModifier.height(7.dp))

                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinearProgressIndicator(
                                progress = book.progressFraction.coerceIn(0f, 1f),
                                color = accentColor,
                                backgroundColor = creamColor,
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(7.dp)
                                    .cornerRadius(99.dp)
                            )

                            Spacer(modifier = GlanceModifier.width(8.dp))

                            Box(
                                modifier = GlanceModifier
                                    .background(inkColor)
                                    .cornerRadius(99.dp)
                                    .padding(1.dp)
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .background(purpleAccent)
                                        .cornerRadius(99.dp)
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Read →",
                                        style = TextStyle(
                                            color = purpleOnAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
