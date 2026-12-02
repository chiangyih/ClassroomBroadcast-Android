package tw.edu.hhvs.classroombroadcast.sender.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.TargetRuntimeState

class TargetValidatorTest {
    @Test
    fun validatesStrictUnicastIpv4() {
        assertEquals("192.168.1.10", TargetValidator.parseUnicastIpv4(" 192.168.1.10 ").getOrThrow())
        assertEquals("127.0.0.1", TargetValidator.parseUnicastIpv4("127.0.0.1").getOrThrow())

        assertTrue(TargetValidator.parseUnicastIpv4("").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("192.168.01.1").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("0.0.0.1").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("224.0.0.1").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("255.255.255.255").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("192.168.1.256").isFailure)
        assertTrue(TargetValidator.parseUnicastIpv4("192.168.1").isFailure)
    }

    @Test
    fun detectsTemporaryTargetConflictOnlyWhenExistingIsSelected() {
        val room = ClassroomTarget("R01", "資訊一甲", "192.0.2.10", 55000, defaultSelected = true)
        val selectedConflict = TargetValidator.createTemporaryTarget(
            "192.0.2.10",
            listOf(TargetRuntimeState(room, isSelected = true)),
        )
        assertTrue(selectedConflict.isFailure)

        val unselectedOk = TargetValidator.createTemporaryTarget(
            "192.0.2.10",
            listOf(TargetRuntimeState(room, isSelected = false)),
        )
        assertTrue(unselectedOk.isSuccess)
        assertTrue(unselectedOk.getOrThrow().isTemporary)
    }

    @Test
    fun detectsDuplicateIpForImageBroadcast() {
        val a = ClassroomTarget("R01", "教室一", "192.0.2.10", 55000)
        val b = ClassroomTarget("R02", "教室二", "192.0.2.10", 55001)
        val c = ClassroomTarget("R03", "教室三", "192.0.2.11", 55000)
        assertTrue(TargetValidator.hasDuplicateIpForImage(listOf(a, b)))
        assertFalse(TargetValidator.hasDuplicateIpForImage(listOf(a, c)))
    }

    @Test
    fun rejectsReservedTemporaryRoomId() {
        assertFalse(TargetValidator.isValidRoomId("__temporary__"))
        assertFalse(TargetValidator.isValidRoomId("__TEMPORARY__"))
        assertFalse(TargetValidator.isValidRoomId(" __Temporary__ "))
        assertTrue(TargetValidator.isValidRoomId("temporary"))

        val result = TargetValidator.validateNewClassroom(
            roomId = " __temporary__ ",
            roomName = "測試教室",
            ipText = "192.0.2.20",
            portText = "55000",
            defaultSelected = true,
            existingRooms = emptyList(),
        )
        assertTrue(result.isFailure)
    }
}
