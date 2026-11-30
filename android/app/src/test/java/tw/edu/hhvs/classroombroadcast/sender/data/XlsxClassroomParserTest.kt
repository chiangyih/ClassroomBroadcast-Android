package tw.edu.hhvs.classroombroadcast.sender.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxClassroomParserTest {
    @Test
    fun parsesValidWorkbookWithSharedStringsAndInlineStr() {
        val xlsx = buildXlsx(
            sharedStrings = listOf("RoomId", "RoomName", "IpAddress", "Port", "DefaultSelected", "R01", "資訊一甲", "192.0.2.211"),
            sheetRowsXml = """
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="s"><v>1</v></c>
                  <c r="C1" t="s"><v>2</v></c>
                  <c r="D1" t="s"><v>3</v></c>
                  <c r="E1" t="s"><v>4</v></c>
                </row>
                <row r="2">
                  <c r="A2" t="s"><v>5</v></c>
                  <c r="B2" t="s"><v>6</v></c>
                  <c r="C2" t="s"><v>7</v></c>
                  <c r="D2"><v>55000</v></c>
                  <c r="E2" t="b"><v>1</v></c>
                </row>
                <row r="3">
                  <c r="A3" t="inlineStr"><is><t>R02</t></is></c>
                  <c r="B3" t="inlineStr"><is><t>資訊二甲</t></is></c>
                  <c r="C3" t="inlineStr"><is><t>192.0.2.212</t></is></c>
                  <c r="D3"><v>55000</v></c>
                  <c r="E3" t="inlineStr"><is><t>false</t></is></c>
                </row>
            """.trimIndent(),
        )

        val rooms = XlsxClassroomParser.parse(ByteArrayInputStream(xlsx))
        assertEquals(2, rooms.size)
        assertEquals("R01", rooms[0].roomId)
        assertEquals("資訊一甲", rooms[0].roomName)
        assertEquals("192.0.2.211", rooms[0].ipAddress)
        assertEquals(55000, rooms[0].port)
        assertTrue(rooms[0].defaultSelected)

        assertEquals("R02", rooms[1].roomId)
        assertEquals("資訊二甲", rooms[1].roomName)
        assertFalse(rooms[1].defaultSelected)
    }

    @Test
    fun rejectsFormulasAndDuplicateEndpoints() {
        val withFormula = buildXlsx(
            sharedStrings = emptyList(),
            sheetRowsXml = """
                <row r="1">
                  <c r="A1" t="inlineStr"><is><t>RoomId</t></is></c>
                  <c r="B1" t="inlineStr"><is><t>RoomName</t></is></c>
                  <c r="C1" t="inlineStr"><is><t>IpAddress</t></is></c>
                  <c r="D1" t="inlineStr"><is><t>Port</t></is></c>
                  <c r="E1" t="inlineStr"><is><t>DefaultSelected</t></is></c>
                </row>
                <row r="2">
                  <c r="A2" t="inlineStr"><is><t>R01</t></is></c>
                  <c r="B2" t="inlineStr"><is><t>教室</t></is></c>
                  <c r="C2" t="inlineStr"><is><t>192.0.2.10</t></is></c>
                  <c r="D2"><f>55000</f><v>55000</v></c>
                  <c r="E2" t="inlineStr"><is><t>true</t></is></c>
                </row>
            """.trimIndent(),
        )
        val formulaEx = assertThrows(ClassroomImportException::class.java) {
            XlsxClassroomParser.parse(ByteArrayInputStream(withFormula))
        }
        assertTrue("Expected formula error, got: ${formulaEx.message}", formulaEx.message!!.contains("公式"))

        val duplicateEndpoint = buildXlsx(
            sharedStrings = emptyList(),
            sheetRowsXml = """
                <row r="1">
                  <c r="A1" t="inlineStr"><is><t>RoomId</t></is></c>
                  <c r="B1" t="inlineStr"><is><t>RoomName</t></is></c>
                  <c r="C1" t="inlineStr"><is><t>IpAddress</t></is></c>
                  <c r="D1" t="inlineStr"><is><t>Port</t></is></c>
                  <c r="E1" t="inlineStr"><is><t>DefaultSelected</t></is></c>
                </row>
                <row r="2">
                  <c r="A2" t="inlineStr"><is><t>R01</t></is></c>
                  <c r="B2" t="inlineStr"><is><t>教室一</t></is></c>
                  <c r="C2" t="inlineStr"><is><t>192.0.2.10</t></is></c>
                  <c r="D2"><v>55000</v></c>
                  <c r="E2" t="inlineStr"><is><t>true</t></is></c>
                </row>
                <row r="3">
                  <c r="A3" t="inlineStr"><is><t>R02</t></is></c>
                  <c r="B3" t="inlineStr"><is><t>教室二</t></is></c>
                  <c r="C3" t="inlineStr"><is><t>192.0.2.10</t></is></c>
                  <c r="D3"><v>55000</v></c>
                  <c r="E3" t="inlineStr"><is><t>true</t></is></c>
                </row>
            """.trimIndent(),
        )
        val dupEx = assertThrows(ClassroomImportException::class.java) {
            XlsxClassroomParser.parse(ByteArrayInputStream(duplicateEndpoint))
        }
        assertTrue("Expected duplicate endpoint error, got: ${dupEx.message}", dupEx.message!!.contains("重複"))
    }

    private fun buildXlsx(sharedStrings: List<String>, sheetRowsXml: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putEntry(
                "xl/workbook.xml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
                """.trimIndent(),
            )
            zip.putEntry(
                "xl/_rels/workbook.xml.rels",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1"
                                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"
                                Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent(),
            )
            if (sharedStrings.isNotEmpty()) {
                val items = sharedStrings.joinToString("") { "<si><t>$it</t></si>" }
                zip.putEntry(
                    "xl/sharedStrings.xml",
                    """<?xml version="1.0" encoding="UTF-8"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">$items</sst>""",
                )
            }
            zip.putEntry(
                "xl/worksheets/sheet1.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                    "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n" +
                    "  <sheetData>\n$sheetRowsXml\n  </sheetData>\n" +
                    "</worksheet>",
            )
        }
        return out.toByteArray()
    }

    private fun ZipOutputStream.putEntry(name: String, xml: String) {
        putNextEntry(ZipEntry(name))
        write(xml.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}
