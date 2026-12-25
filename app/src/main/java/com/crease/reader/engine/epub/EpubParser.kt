package com.crease.reader.engine.epub

import com.crease.reader.engine.archive.ZipArchiveReader
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max

/**
 * Structured content block extracted from an EPUB XHTML chapter.
 */
sealed interface EpubBlock {
    data class Heading(val level: Int, val text: String) : EpubBlock
    data class Paragraph(val text: String, val isQuote: Boolean = false) : EpubBlock
    data object SceneBreak : EpubBlock
}

/**
 * Parsed chapter from an EPUB OPF spine entry.
 */
data class EpubChapter(
    val id: String,
    val href: String,
    val title: String,
    val blocks: List<EpubBlock>
) {
    val characterCount: Int by lazy {
        blocks.sumOf { block ->
            when (block) {
                is EpubBlock.Heading -> block.text.length + 2
                is EpubBlock.Paragraph -> block.text.length + 2
                EpubBlock.SceneBreak -> 6
            }
        }
    }
}

/**
 * Parsed EPUB metadata, cover archive path, and ordered spine chapters.
 */
data class EpubBookData(
    val title: String?,
    val author: String?,
    val coverEntryPath: String?,
    val opfPath: String,
    val chapters: List<EpubChapter>
)

internal data class EpubManifestItem(
    val id: String,
    val resolvedHref: String,
    val mediaType: String,
    val properties: String
)

/**
 * Pure offline Kotlin EPUB 2 / EPUB 3 parser reading `META-INF/container.xml`, OPF metadata,
 * manifest, spine order, cover reference, and chapter XHTML blocks without WebView or network access.
 */
object EpubParser {

    private const val CONTAINER_XML_PATH = "META-INF/container.xml"

    fun parseMetadataAndCoverOnly(reader: ZipArchiveReader): EpubBookData {
        val opfPath = resolveOpfPath(reader)
        val opfEntry = reader.findEntry(opfPath)
            ?: throw IllegalStateException("OPF package file not found: $opfPath")
        val opfBytes = reader.readEntryBytes(opfEntry)
        val parsedOpf = parseOpf(opfBytes, opfPath)
        return EpubBookData(
            title = parsedOpf.title,
            author = parsedOpf.author,
            coverEntryPath = parsedOpf.coverHref?.takeIf { reader.findEntry(it) != null },
            opfPath = opfPath,
            chapters = emptyList()
        )
    }

    fun parse(reader: ZipArchiveReader): EpubBookData {
        val opfPath = resolveOpfPath(reader)
        val opfEntry = reader.findEntry(opfPath)
            ?: throw IllegalStateException("OPF package file not found: $opfPath")
        val opfBytes = reader.readEntryBytes(opfEntry)
        val parsedOpf = parseOpf(opfBytes, opfPath)

        val chapters = ArrayList<EpubChapter>(parsedOpf.spineHrefs.size)
        parsedOpf.spineHrefs.forEachIndexed { index, spineItem ->
            val entry = reader.findEntry(spineItem.resolvedHref) ?: return@forEachIndexed
            val htmlBytes = reader.readEntryBytes(entry)
            val htmlText = decodeXmlOrUtf8(htmlBytes)
            val blocks = EpubXhtmlParser.parse(htmlText)
            if (blocks.isNotEmpty()) {
                val firstHeading = blocks.filterIsInstance<EpubBlock.Heading>()
                    .firstOrNull()
                    ?.text
                    ?.takeIf { it.isNotBlank() }
                val fallbackName = spineItem.resolvedHref
                    .substringAfterLast('/')
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                val chapterTitle = firstHeading
                    ?: fallbackName.takeIf { it.isNotBlank() }
                    ?: "Chapter ${index + 1}"
                chapters.add(
                    EpubChapter(
                        id = spineItem.id,
                        href = spineItem.resolvedHref,
                        title = chapterTitle,
                        blocks = blocks
                    )
                )
            }
        }

        return EpubBookData(
            title = parsedOpf.title,
            author = parsedOpf.author,
            coverEntryPath = parsedOpf.coverHref?.takeIf { reader.findEntry(it) != null },
            opfPath = opfPath,
            chapters = chapters
        )
    }

    internal fun resolveOpfPath(reader: ZipArchiveReader): String {
        val containerEntry = reader.findEntry(CONTAINER_XML_PATH)
        if (containerEntry != null) {
            val doc = parseXmlDocument(reader.readEntryBytes(containerEntry))
            val rootFiles = doc.getElementsByTagName("rootfile")
            for (i in 0 until rootFiles.length) {
                val el = rootFiles.item(i) as? Element ?: continue
                val fullPath = el.getAttribute("full-path").trim()
                if (fullPath.isNotEmpty()) {
                    return normalizeArchivePath("", fullPath)
                }
            }
        }
        return reader.entries
            .firstOrNull { !it.isDirectory && it.name.endsWith(".opf", ignoreCase = true) }
            ?.name
            ?: throw IllegalStateException("No OPF rootfile found in EPUB archive")
    }

    private data class ParsedOpf(
        val title: String?,
        val author: String?,
        val coverHref: String?,
        val manifest: Map<String, EpubManifestItem>,
        val spineHrefs: List<EpubManifestItem>
    )

    private fun parseOpf(opfBytes: ByteArray, opfPath: String): ParsedOpf {
        val opfDir = opfPath.substringBeforeLast('/', "")
        val doc = parseXmlDocument(opfBytes)
        val root = doc.documentElement

        var title: String? = null
        var author: String? = null
        var coverMetaId: String? = null
        val manifest = LinkedHashMap<String, EpubManifestItem>()
        val spineIds = mutableListOf<Pair<String, Boolean>>()

        val childNodes = root.childNodes
        for (i in 0 until childNodes.length) {
            val section = childNodes.item(i) as? Element ?: continue
            when (localName(section)) {
                "metadata" -> {
                    val metaChildren = section.childNodes
                    for (j in 0 until metaChildren.length) {
                        val node = metaChildren.item(j) as? Element ?: continue
                        when (localName(node)) {
                            "title" -> if (title == null) {
                                title = node.textContent?.trim()?.takeIf { it.isNotEmpty() }
                            }
                            "creator" -> if (author == null) {
                                author = node.textContent?.trim()?.takeIf { it.isNotEmpty() }
                            }
                            "meta" -> {
                                val nameAttr = node.getAttribute("name").trim()
                                val contentAttr = node.getAttribute("content").trim()
                                if (nameAttr.equals("cover", ignoreCase = true) && contentAttr.isNotEmpty()) {
                                    coverMetaId = contentAttr
                                }
                            }
                        }
                    }
                }

                "manifest" -> {
                    val items = section.childNodes
                    for (j in 0 until items.length) {
                        val item = items.item(j) as? Element ?: continue
                        if (localName(item) != "item") continue
                        val id = item.getAttribute("id").trim()
                        val href = item.getAttribute("href").trim()
                        if (id.isEmpty() || href.isEmpty()) continue
                        val mediaType = item.getAttribute("media-type").trim()
                        val properties = item.getAttribute("properties").trim()
                        val resolved = normalizeArchivePath(opfDir, href)
                        manifest[id] = EpubManifestItem(
                            id = id,
                            resolvedHref = resolved,
                            mediaType = mediaType,
                            properties = properties
                        )
                    }
                }

                "spine" -> {
                    val refs = section.childNodes
                    for (j in 0 until refs.length) {
                        val ref = refs.item(j) as? Element ?: continue
                        if (localName(ref) != "itemref") continue
                        val idref = ref.getAttribute("idref").trim()
                        if (idref.isEmpty()) continue
                        val linearAttr = ref.getAttribute("linear").trim()
                        val isLinear = !linearAttr.equals("no", ignoreCase = true)
                        spineIds.add(idref to isLinear)
                    }
                }
            }
        }

        val linearSpine = spineIds
            .filter { it.second }
            .mapNotNull { manifest[it.first] }
        val resolvedSpine = linearSpine.ifEmpty {
            spineIds.mapNotNull { manifest[it.first] }
        }

        val coverItem = manifest.values.firstOrNull { item ->
            item.properties.split(' ').any { it.equals("cover-image", ignoreCase = true) }
        } ?: coverMetaId?.let { manifest[it] }
            ?: manifest.values.firstOrNull { item ->
                item.mediaType.startsWith("image/", ignoreCase = true) &&
                    (item.id.contains("cover", ignoreCase = true) ||
                        item.resolvedHref.substringAfterLast('/').contains("cover", ignoreCase = true))
            }

        return ParsedOpf(
            title = title,
            author = author,
            coverHref = coverItem?.resolvedHref,
            manifest = manifest,
            spineHrefs = resolvedSpine
        )
    }

    internal fun normalizeArchivePath(baseDir: String, relativeHref: String): String {
        val withoutFragment = relativeHref.substringBefore('#').substringBefore('?')
        val decoded = runCatching { URLDecoder.decode(withoutFragment, "UTF-8") }
            .getOrDefault(withoutFragment)
        val combined = if (baseDir.isBlank() || decoded.startsWith("/")) {
            decoded.trimStart('/')
        } else {
            "${baseDir.trimEnd('/')}/$decoded"
        }
        val stack = ArrayDeque<String>()
        combined.replace('\\', '/').split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(segment)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseXmlDocument(bytes: ByteArray): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { isExpandEntityReferences = false }
        }
        val builder = factory.newDocumentBuilder()
        return builder.parse(ByteArrayInputStream(bytes))
    }

    private fun localName(node: Node): String =
        (node.localName ?: node.nodeName).substringAfter(':').lowercase()

    private fun decodeXmlOrUtf8(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        val start = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0
        return String(bytes, start, bytes.size - start, Charsets.UTF_8)
    }
}

/**
 * Lightweight, entity-safe XHTML/HTML5 block extractor for offline EPUB chapters.
 * Handles unclosed tags, `<br>`, `<hr>`, `<blockquote>`, headings `h1..h6`, and strips
 * `<head>`, `<script>`, `<style>`, and `<svg>` blocks cleanly.
 */
object EpubXhtmlParser {

    private val STRIP_BLOCKS_REGEX = Regex(
        """(?is)<(head|script|style|svg|noscript)\b[^>]*>.*?</\1>"""
    )
    private val TAG_OR_TEXT_REGEX = Regex("""(?s)<[^>]+>|[^<]+""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t\r\n]+""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")

    private val NAMED_ENTITIES = mapOf(
        "nbsp" to "\u00A0",
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "mdash" to "\u2014",
        "ndash" to "\u2013",
        "hellip" to "\u2026",
        "lsquo" to "\u2018",
        "rsquo" to "\u2019",
        "ldquo" to "\u201C",
        "rdquo" to "\u201D",
        "laquo" to "\u00AB",
        "raquo" to "\u00BB",
        "copy" to "\u00A9",
        "reg" to "\u00AE",
        "trade" to "\u2122",
        "bull" to "\u2022",
        "middot" to "\u00B7",
        "times" to "\u00D7",
        "divide" to "\u00F7",
        "eacute" to "\u00E9",
        "egrave" to "\u00E8",
        "aacute" to "\u00E1",
        "agrave" to "\u00E0",
        "oacute" to "\u00F3",
        "uacute" to "\u00FA",
        "ntilde" to "\u00F1"
    )

    fun parse(rawHtml: String): List<EpubBlock> {
        val cleaned = STRIP_BLOCKS_REGEX.replace(rawHtml, "")
        val blocks = mutableListOf<EpubBlock>()
        val buffer = StringBuilder()

        var activeHeadingLevel: Int? = null
        var inQuote = false
        var inPre = false

        fun flushBuffer() {
            val rawText = buffer.toString()
            buffer.clear()
            val formatted = if (inPre) {
                rawText.trim('\n', '\r')
            } else {
                MULTI_SPACE_REGEX.replace(rawText, " ").trim()
            }
            if (formatted.isEmpty()) return

            val level = activeHeadingLevel
            if (level != null) {
                blocks.add(EpubBlock.Heading(level = level, text = formatted))
            } else {
                blocks.add(EpubBlock.Paragraph(text = formatted, isQuote = inQuote))
            }
        }

        for (match in TAG_OR_TEXT_REGEX.findAll(cleaned)) {
            val token = match.value
            if (token.startsWith("<")) {
                val inner = token.removePrefix("<").removeSuffix(">").trim()
                if (inner.isEmpty() || inner.startsWith("!") || inner.startsWith("?")) continue

                val isClosing = inner.startsWith("/")
                val tagName = inner
                    .removePrefix("/")
                    .substringBefore(' ')
                    .substringBefore('\t')
                    .substringBefore('\n')
                    .substringBefore('/')
                    .lowercase()

                when (tagName) {
                    "h1", "h2", "h3", "h4", "h5", "h6" -> {
                        flushBuffer()
                        activeHeadingLevel = if (isClosing) null else tagName[1].digitToInt()
                    }
                    "p", "div", "section", "article", "li", "dt", "dd" -> {
                        flushBuffer()
                        if (tagName == "li" && !isClosing) {
                            buffer.append("\u2022 ")
                        }
                    }
                    "blockquote" -> {
                        flushBuffer()
                        inQuote = !isClosing
                    }
                    "pre" -> {
                        flushBuffer()
                        inPre = !isClosing
                    }
                    "br" -> {
                        if (buffer.isNotEmpty() && !buffer.endsWith("\n")) {
                            buffer.append('\n')
                        }
                    }
                    "hr" -> {
                        flushBuffer()
                        blocks.add(EpubBlock.SceneBreak)
                    }
                }
            } else {
                val decoded = decodeEntities(token)
                if (inPre) {
                    buffer.append(decoded)
                } else {
                    val normalized = MULTI_SPACE_REGEX.replace(decoded, " ")
                    if (buffer.isEmpty()) {
                        buffer.append(normalized.trimStart())
                    } else if (buffer.endsWith(" ") && normalized.startsWith(" ")) {
                        buffer.append(normalized.trimStart())
                    } else {
                        buffer.append(normalized)
                    }
                }
            }
        }
        flushBuffer()
        return blocks
    }

    internal fun decodeEntities(text: String): String {
        if (!text.contains('&')) return text
        var result = NUMERIC_ENTITY_REGEX.replace(text) { m ->
            val raw = m.groupValues[1]
            val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (codePoint != null && codePoint in 1..0x10FFFF) {
                String(Character.toChars(codePoint))
            } else {
                m.value
            }
        }
        if (!result.contains('&')) return result
        NAMED_ENTITIES.forEach { (entity, replacement) ->
            val token = "&$entity;"
            if (result.contains(token)) {
                result = result.replace(token, replacement)
            }
        }
        return result
    }
}

/**
 * Pure-Kotlin structural text paginator slice used for unit testing EPUB pagination math
 * and approximating layout budget without Android `StaticLayout`.
 */
data class EpubTextPageSlice(
    val pageIndex: Int,
    val chapterIndex: Int,
    val chapterTitle: String,
    val text: String
)

object EpubTextPaginator {
    /**
     * Paginates [chapters] into text slices sized for the given font and spacing parameters.
     * Larger [fontSizeSp] or [lineSpacingMultiplier] reduces lines/chars per page cleanly.
     */
    fun paginate(
        chapters: List<EpubChapter>,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        fontSizeSp: Float,
        lineSpacingMultiplier: Float
    ): List<EpubTextPageSlice> {
        if (chapters.isEmpty()) return emptyList()
        val safeWidthDp = viewportWidthDp.coerceAtLeast(240f)
        val safeHeightDp = viewportHeightDp.coerceAtLeast(320f)
        val safeFontSp = fontSizeSp.coerceIn(12f, 32f)
        val safeSpacing = lineSpacingMultiplier.coerceIn(1.1f, 2.2f)

        val contentWidthDp = (safeWidthDp - 48f).coerceAtLeast(160f)
        val contentHeightDp = (safeHeightDp - 88f).coerceAtLeast(200f)
        val charsPerLine = max(18, (contentWidthDp / (safeFontSp * 0.54f)).toInt())
        val linesPerPage = max(6, (contentHeightDp / (safeFontSp * safeSpacing)).toInt())

        val pages = mutableListOf<EpubTextPageSlice>()
        chapters.forEachIndexed { chapterIndex, chapter ->
            val currentPageLines = mutableListOf<String>()

            fun emitPage() {
                if (currentPageLines.isEmpty()) return
                pages.add(
                    EpubTextPageSlice(
                        pageIndex = pages.size,
                        chapterIndex = chapterIndex,
                        chapterTitle = chapter.title,
                        text = currentPageLines.joinToString("\n")
                    )
                )
                currentPageLines.clear()
            }

            chapter.blocks.forEach { block ->
                val blockLines = when (block) {
                    is EpubBlock.Heading -> {
                        val headerChars = max(12, (charsPerLine * 0.78f).toInt())
                        wrapText(block.text, headerChars) + ""
                    }
                    is EpubBlock.Paragraph -> {
                        val paraChars = if (block.isQuote) max(14, charsPerLine - 4) else charsPerLine
                        wrapText(block.text, paraChars) + ""
                    }
                    EpubBlock.SceneBreak -> listOf("* * *", "")
                }
                val neededLines = blockLines.size
                if (currentPageLines.isNotEmpty() && currentPageLines.size + neededLines > linesPerPage) {
                    if (blockLines.size <= linesPerPage) {
                        emitPage()
                    }
                }
                for (line in blockLines) {
                    if (currentPageLines.size >= linesPerPage) {
                        emitPage()
                    }
                    if (!(currentPageLines.isEmpty() && line.isEmpty())) {
                        currentPageLines.add(line)
                    }
                }
            }
            emitPage()
        }
        return pages
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        text.split('\n').forEach { paragraphLine ->
            val words = paragraphLine.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                result.add("")
                return@forEach
            }
            val current = StringBuilder()
            for (word in words) {
                if (current.isEmpty()) {
                    current.append(word)
                } else if (current.length + 1 + word.length <= maxChars) {
                    current.append(' ').append(word)
                } else {
                    result.add(current.toString())
                    current.clear()
                    current.append(word)
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result
    }
}
