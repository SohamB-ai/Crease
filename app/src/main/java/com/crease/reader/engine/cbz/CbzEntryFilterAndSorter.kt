package com.crease.reader.engine.cbz

import com.crease.reader.engine.archive.ZipEntryMeta

/**
 * Natural alphanumeric sorter and metadata-junk filter for CBZ comic archives.
 *
 * Ensures `page_2.jpg` sorts before `page_10.jpg`, `ch2/001.png` before `ch10/001.png`,
 * and ignores `__MACOSX/`, `.DS_Store`, `Thumbs.db`, AppleDouble `._*` files, and directories.
 */
object CbzEntryFilterAndSorter {

    private val SUPPORTED_IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp"
    )

    private val IGNORED_BASENAMES = setOf(
        ".ds_store",
        "thumbs.db",
        "desktop.ini"
    )

    fun filterAndSort(entries: List<ZipEntryMeta>): List<ZipEntryMeta> {
        return entries
            .filter { isSupportedComicImage(it) }
            .sortedWith { a, b -> naturalCompare(a.name, b.name) }
    }

    fun isSupportedComicImage(entry: ZipEntryMeta): Boolean {
        if (entry.isDirectory) return false
        return isSupportedComicImagePath(entry.name)
    }

    fun isSupportedComicImagePath(rawPath: String): Boolean {
        val normalized = rawPath.replace('\\', '/').trim()
        if (normalized.isEmpty() || normalized.endsWith("/")) return false

        val segments = normalized.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return false

        for (segment in segments) {
            if (segment.equals("__MACOSX", ignoreCase = true)) return false
            if (segment.startsWith(".")) return false
        }

        val fileName = segments.last()
        if (fileName.lowercase() in IGNORED_BASENAMES) return false

        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_IMAGE_EXTENSIONS
    }

    /**
     * Compares strings naturally so embedded numbers sort numerically without `Int` overflow
     * (`page_2.jpg` < `page_10.jpg`, `01` < `2` < `10`).
     */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val chA = a[i]
            val chB = b[j]
            val isDigitA = chA.isDigit()
            val isDigitB = chB.isDigit()

            if (isDigitA && isDigitB) {
                val startA = i
                val startB = j
                while (i < lenA && a[i].isDigit()) i++
                while (j < lenB && b[j].isDigit()) j++

                val numCmp = compareNumericChunks(a, startA, i, b, startB, j)
                if (numCmp != 0) return numCmp
            } else {
                val lowerA = chA.lowercaseChar()
                val lowerB = chB.lowercaseChar()
                if (lowerA != lowerB) {
                    return lowerA.compareTo(lowerB)
                }
                i++
                j++
            }
        }

        val lenCmp = (lenA - i).compareTo(lenB - j)
        if (lenCmp != 0) return lenCmp
        return a.compareTo(b)
    }

    private fun compareNumericChunks(
        a: String,
        startA: Int,
        endA: Int,
        b: String,
        startB: Int,
        endB: Int
    ): Int {
        var nzA = startA
        while (nzA < endA && a[nzA] == '0') nzA++
        var nzB = startB
        while (nzB < endB && b[nzB] == '0') nzB++

        val sigLenA = endA - nzA
        val sigLenB = endB - nzB
        if (sigLenA != sigLenB) {
            return sigLenA.compareTo(sigLenB)
        }

        for (k in 0 until sigLenA) {
            val cmp = a[nzA + k].compareTo(b[nzB + k])
            if (cmp != 0) return cmp
        }

        val rawLenA = endA - startA
        val rawLenB = endB - startB
        return rawLenA.compareTo(rawLenB)
    }
}
