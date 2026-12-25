package com.crease.reader.data.local.db

import androidx.room.TypeConverter
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode

/**
 * Room type converters for domain enums stored as readable string values.
 */
class CreaseTypeConverters {
    @TypeConverter
    fun fromReadingMode(mode: ReadingMode): String = mode.name

    @TypeConverter
    fun toReadingMode(value: String): ReadingMode =
        ReadingMode.entries.firstOrNull { it.name == value } ?: ReadingMode.BOOK

    @TypeConverter
    fun fromFileFormat(format: FileFormat): String = format.name

    @TypeConverter
    fun toFileFormat(value: String): FileFormat =
        FileFormat.entries.firstOrNull { it.name == value } ?: FileFormat.PDF

    @TypeConverter
    fun fromReaderTheme(theme: ReaderTheme?): String? = theme?.name

    @TypeConverter
    fun toReaderTheme(value: String?): ReaderTheme? =
        value?.let { raw -> ReaderTheme.entries.firstOrNull { it.name == raw } }
}
