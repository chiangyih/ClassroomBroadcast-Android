package tw.edu.hhvs.classroombroadcast.sender.data

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.SAXException
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

class ClassroomImportException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Zero-dependency .xlsx parser matching Windows XlsxImportService validation & safety rules.
 */
object XlsxClassroomParser {
    private const val MAX_FILE_BYTES = 10L * 1024 * 1024
    private const val MAX_XML_BYTES = 20L * 1024 * 1024
    private const val MAX_ENTRIES = 1000
    private const val MAX_ROWS = 1000

    private val REQUIRED_HEADERS = listOf("RoomId", "RoomName", "IpAddress", "Port", "DefaultSelected")
    private const val NS_SPREADSHEET = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val NS_OFFICE_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_PACKAGE_REL = "http://schemas.openxmlformats.org/package/2006/relationships"

    @Throws(IOException::class)
    fun parse(input: InputStream): List<ClassroomTarget> {
        val rawZip = readBounded(input, MAX_FILE_BYTES, "Excel 檔案不可超過 10 MB。")
        val entries = extractZipEntries(rawZip)

        val workbook = parseXml(entries, "xl/workbook.xml")
        val sheetsEl = workbook.documentElement?.firstChildElement(NS_SPREADSHEET, "sheets")
        val sheetEl = sheetsEl?.childElements(NS_SPREADSHEET, "sheet")?.firstOrNull()
            ?: throw ClassroomImportException("Excel 檔案沒有工作表。")

        val relId = sheetEl.getAttributeNS(NS_OFFICE_REL, "id").ifEmpty {
            sheetEl.getAttribute("r:id")
        }
        if (relId.isBlank()) throw ClassroomImportException("工作表連結無效。")

        val rels = parseXml(entries, "xl/_rels/workbook.xml.rels")
        val matchingRels = rels.documentElement
            ?.childElements(NS_PACKAGE_REL, "Relationship")
            ?.filter { it.getAttribute("Id") == relId }
            ?: emptyList()
        if (matchingRels.size != 1) throw ClassroomImportException("第一個工作表連結無效。")

        val rel = matchingRels.single()
        val targetMode = rel.getAttribute("TargetMode")
        val relType = rel.getAttribute("Type")
        if (targetMode == "External" || !relType.endsWith("/worksheet")) {
            throw ClassroomImportException("第一個工作表連結無效。")
        }

        val sheetTarget = rel.getAttribute("Target")
        val sheetPath = resolveSheetPath(sheetTarget)

        val sharedStrings: List<String> = if (entries.containsKey("xl/sharedStrings.xml")) {
            val ssDoc = parseXml(entries, "xl/sharedStrings.xml")
            ssDoc.documentElement
                ?.childElements(NS_SPREADSHEET, "si")
                ?.map { si -> collectText(si, NS_SPREADSHEET, "t") }
                ?: emptyList()
        } else {
            emptyList()
        }

        val sheetXml = parseXml(entries, sheetPath)
        val sheetData = sheetXml.documentElement?.firstChildElement(NS_SPREADSHEET, "sheetData")
            ?: throw ClassroomImportException("工作表沒有資料。")
        val sheetRows = sheetData.childElements(NS_SPREADSHEET, "row")

        val rows = ArrayList<Map<Int, String>>()
        for (row in sheetRows) {
            val cells = HashMap<Int, String>()
            for (cell in row.childElements(NS_SPREADSHEET, "c")) {
                if (cell.firstChildElement(NS_SPREADSHEET, "f") != null) {
                    throw ClassroomImportException("教室清單不可包含公式，請先貼上為值。")
                }
                val column = parseColumnNumber(cell.getAttribute("r"))
                val value = readCellValue(cell, sharedStrings)
                if (cells.putIfAbsent(column, value) != null) {
                    throw ClassroomImportException("Excel 欄位重複。")
                }
            }
            if (cells.values.all { it.isBlank() }) continue
            if (rows.size == MAX_ROWS + 1) {
                throw ClassroomImportException("最多可匯入 $MAX_ROWS 間教室。")
            }
            rows.add(cells)
        }

        if (rows.size < 2) {
            throw ClassroomImportException("請提供欄名及至少一筆教室資料。")
        }

        val headerRow = rows[0]
        val columns = LinkedHashMap<String, Int>()
        for ((index, value) in headerRow) {
            if (value.isBlank()) continue
            val header = value.trim()
            val canonical = REQUIRED_HEADERS.firstOrNull { it.equals(header, ignoreCase = true) }
                ?: throw ClassroomImportException(
                    "欄名不正確或重複；第一列須包含 RoomId、RoomName、IpAddress、Port、DefaultSelected。",
                )
            if (columns.putIfAbsent(canonical, index) != null) {
                throw ClassroomImportException(
                    "欄名不正確或重複；第一列須包含 RoomId、RoomName、IpAddress、Port、DefaultSelected。",
                )
            }
        }
        if (columns.size != REQUIRED_HEADERS.size) {
            throw ClassroomImportException(
                "欄位不完整；第一列須包含 RoomId、RoomName、IpAddress、Port、DefaultSelected。",
            )
        }

        val allowedCols = columns.values.toSet()
        val rooms = ArrayList<ClassroomTarget>(rows.size - 1)
        val seenIds = HashSet<String>()
        val seenEndpoints = HashSet<String>()

        for (i in 1 until rows.size) {
            val row = rows[i]
            val rowLabel = i + 1
            if (row.any { (col, value) -> col !in allowedCols && value.isNotBlank() }) {
                throw ClassroomImportException("第 $rowLabel 筆資料包含未定義欄位。")
            }
            fun get(colName: String): String = row[columns.getValue(colName)]?.trim() ?: ""

            val id = get("RoomId")
            val name = get("RoomName")
            val ipRaw = get("IpAddress")
            val portRaw = get("Port")
            val selectedRaw = get("DefaultSelected")

            if (!TargetValidator.isValidRoomId(id) || !seenIds.add(id.lowercase())) {
                throw ClassroomImportException("第 $rowLabel 筆資料的教室 ID 空白、無效或重複。")
            }
            if (!TargetValidator.isValidRoomName(name)) {
                throw ClassroomImportException("第 $rowLabel 筆資料的教室名稱無效。")
            }
            val ip = TargetValidator.parseUnicastIpv4(ipRaw).getOrElse {
                throw ClassroomImportException("第 $rowLabel 筆資料的 IPv4 位址無效。")
            }
            val port = if (portRaw.isNotEmpty() && portRaw.all { it in '0'..'9' }) {
                portRaw.toIntOrNull()
            } else {
                null
            }
            if (port == null || !TargetValidator.isValidPort(port)) {
                throw ClassroomImportException("第 $rowLabel 筆資料的連接埠無效。")
            }
            val selected = when {
                selectedRaw == "1" || selectedRaw.equals("true", ignoreCase = true) -> true
                selectedRaw == "0" || selectedRaw.equals("false", ignoreCase = true) -> false
                else -> throw ClassroomImportException("第 $rowLabel 筆資料的預設勾選值須為 true 或 false。")
            }
            if (!seenEndpoints.add("$ip:$port")) {
                throw ClassroomImportException("第 $rowLabel 筆資料的 IP 與連接埠重複。")
            }
            rooms.add(
                ClassroomTarget(
                    roomId = id,
                    roomName = name,
                    ipAddress = ip,
                    port = port,
                    defaultSelected = selected,
                ),
            )
        }
        return rooms
    }

    private fun extractZipEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val entries = HashMap<String, ByteArray>()
        var entryCount = 0
        var totalUncompressed = 0L
        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        throw ClassroomImportException("Excel 檔案內容過大。")
                    }
                    if (!entry.isDirectory) {
                        val content = readBounded(
                            input = zis,
                            maxBytes = MAX_XML_BYTES - totalUncompressed,
                            errorMessage = "Excel 檔案內容過大。",
                        )
                        totalUncompressed += content.size
                        entries[entry.name] = content
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: ClassroomImportException) {
            throw e
        } catch (e: ZipException) {
            throw ClassroomImportException("Excel 檔案格式無效或已損壞。", e)
        } catch (e: IOException) {
            throw ClassroomImportException("無法讀取 Excel 壓縮內容。", e)
        }
        return entries
    }

    private fun resolveSheetPath(sheetTarget: String): String {
        if (sheetTarget.isBlank() || sheetTarget.contains('\\')) {
            throw ClassroomImportException("工作表連結無效。")
        }
        val resolved = try {
            URI("https://xlsx.invalid/xl/workbook.xml").resolve(sheetTarget).normalize()
        } catch (e: IllegalArgumentException) {
            throw ClassroomImportException("工作表連結無效。", e)
        }
        val path = URLDecoder.decode(resolved.rawPath.orEmpty().removePrefix("/"), "UTF-8")
        if (resolved.host != "xlsx.invalid" || !path.startsWith("xl/") || path.contains('\\')) {
            throw ClassroomImportException("工作表連結無效。")
        }
        return path
    }

    private fun parseXml(entries: Map<String, ByteArray>, name: String): Document {
        val bytes = entries[name] ?: throw ClassroomImportException("Excel 檔案結構不完整。")
        if (bytes.size > MAX_XML_BYTES) {
            throw ClassroomImportException("Excel 檔案內容過大。")
        }
        // Reject DTD / entity declarations upfront across both Android & JVM XML parsers.
        val probe = String(bytes, Charsets.UTF_8)
        if (probe.contains("<!DOCTYPE", ignoreCase = true) || probe.contains("<!ENTITY", ignoreCase = true)) {
            throw ClassroomImportException("Excel XML 包含不允許的 DTD 宣告。")
        }
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isValidating = false
                isExpandEntityReferences = false
                trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                trySetFeature("http://xml.org/sax/features/external-general-entities", false)
                trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
            factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: SAXException) {
            throw ClassroomImportException("Excel XML 格式無效。", e)
        } catch (e: ParserConfigurationException) {
            throw ClassroomImportException("無法初始化 XML 解析器。", e)
        }
    }

    private fun DocumentBuilderFactory.trySetFeature(feature: String, value: Boolean) {
        try {
            setFeature(feature, value)
        } catch (_: ParserConfigurationException) {
            // Optional on some Android XML parser implementations; raw DOCTYPE check still guards input.
        }
    }

    private fun parseColumnNumber(reference: String?): Int {
        if (reference.isNullOrEmpty()) throw ClassroomImportException("Excel 儲存格位置無效。")
        var result = 0
        var i = 0
        while (i < reference.length && reference[i] in 'A'..'Z') {
            result = result * 26 + (reference[i] - 'A' + 1)
            if (result > 16384) throw ClassroomImportException("Excel 欄位無效。")
            i++
        }
        if (i == 0 || i == reference.length || !reference.substring(i).all { it in '0'..'9' }) {
            throw ClassroomImportException("Excel 儲存格位置無效。")
        }
        return result
    }

    private fun readCellValue(cell: Element, shared: List<String>): String {
        val type = cell.getAttribute("t").ifEmpty { null }
        val value = cell.firstChildElement(NS_SPREADSHEET, "v")?.textContent ?: ""
        return when (type) {
            "inlineStr" -> {
                val isEl = cell.firstChildElement(NS_SPREADSHEET, "is")
                if (isEl != null) collectText(isEl, NS_SPREADSHEET, "t") else ""
            }
            "s" -> {
                val idx = if (value.isNotEmpty() && value.all { it in '0'..'9' }) value.toIntOrNull() else null
                if (idx != null && idx in shared.indices) {
                    shared[idx]
                } else {
                    throw ClassroomImportException("Excel 共用字串索引無效。")
                }
            }
            null, "n", "str", "b" -> value
            else -> throw ClassroomImportException("Excel 儲存格類型不支援。")
        }
    }

    private fun Element.firstChildElement(namespace: String, localName: String): Element? {
        var child: Node? = firstChild
        while (child != null) {
            if (child is Element && child.matchesName(namespace, localName)) return child
            child = child.nextSibling
        }
        return null
    }

    private fun Element.childElements(namespace: String, localName: String): List<Element> {
        val list = ArrayList<Element>()
        var child: Node? = firstChild
        while (child != null) {
            if (child is Element && child.matchesName(namespace, localName)) list.add(child)
            child = child.nextSibling
        }
        return list
    }

    private fun collectText(root: Element, namespace: String, localName: String): String {
        val sb = StringBuilder()
        fun walk(node: Node) {
            var child: Node? = node.firstChild
            while (child != null) {
                if (child is Element) {
                    if (child.matchesName(namespace, localName)) {
                        sb.append(child.textContent)
                    } else {
                        walk(child)
                    }
                }
                child = child.nextSibling
            }
        }
        walk(root)
        return sb.toString()
    }

    private fun Element.matchesName(namespace: String, localName: String): Boolean {
        val name = this.localName ?: this.nodeName
        return name == localName && (namespaceURI == null || namespaceURI == namespace)
    }

    private fun readBounded(input: InputStream, maxBytes: Long, errorMessage: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) throw ClassroomImportException(errorMessage)
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}
