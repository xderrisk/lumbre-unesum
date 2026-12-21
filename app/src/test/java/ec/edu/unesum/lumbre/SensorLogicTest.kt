package ec.edu.unesum.lumbre

import ec.edu.unesum.lumbre.model.DeviceReading
import ec.edu.unesum.lumbre.model.STALE_MS
import ec.edu.unesum.lumbre.model.SensorMeta
import ec.edu.unesum.lumbre.model.SensorStatus
import ec.edu.unesum.lumbre.model.GradeGroup
import ec.edu.unesum.lumbre.model.ParallelGroup
import ec.edu.unesum.lumbre.model.SensorAssignment
import ec.edu.unesum.lumbre.model.buildSensors
import ec.edu.unesum.lumbre.model.isGradeInUse
import ec.edu.unesum.lumbre.model.isParallelInUse
import ec.edu.unesum.lumbre.model.slugify
import ec.edu.unesum.lumbre.model.sortGrades
import ec.edu.unesum.lumbre.model.sortParallels
import ec.edu.unesum.lumbre.model.deriveStatus
import ec.edu.unesum.lumbre.data.isImageName
import ec.edu.unesum.lumbre.data.isVideoName
import ec.edu.unesum.lumbre.model.normalizeMac
import ec.edu.unesum.lumbre.model.statusNowMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorLogicTest {

    @Test
    fun normalizeMac_stripsPrefixAndRegroups() {
        assertEquals("AA:BB:CC:DD:EE:FF", normalizeMac("device_AABBCCDDEEFF"))
        assertEquals("AA:BB:CC:DD:EE:FF", normalizeMac("aa:bb:cc:dd:ee:ff"))
        assertEquals("AA:BB", normalizeMac("device_AABB"))
    }

    @Test
    fun normalizeMac_dropsTrailingPartialPairAndNonHex() {
        assertEquals("AA:BB", normalizeMac("AABBC"))
        assertEquals("AA:BB", normalizeMac("GG-AABBZZ"))
    }

    @Test
    fun deriveStatus_disconnectedWhenMissingOrStale() {
        val now = 1_000_000L
        assertEquals(SensorStatus.DISCONNECTED, deriveStatus(null, now))
        assertEquals(SensorStatus.DISCONNECTED, deriveStatus(DeviceReading(presence = true, ts = null), now))
        assertEquals(
            SensorStatus.DISCONNECTED,
            deriveStatus(DeviceReading(presence = true, ts = now - STALE_MS - 1), now),
        )
    }

    @Test
    fun deriveStatus_followsPresenceWhenFresh() {
        val now = 1_000_000L
        // Exactly STALE_MS old is still fresh (the rule is strictly greater).
        assertEquals(
            SensorStatus.OCCUPIED,
            deriveStatus(DeviceReading(presence = true, ts = now - STALE_MS), now),
        )
        assertEquals(
            SensorStatus.FREE,
            deriveStatus(DeviceReading(presence = false, ts = now), now),
        )
    }

    @Test
    fun mediaNames_classifiedByExtension() {
        assertTrue(isImageName("foto.JPG"))
        assertTrue(isImageName("banner.webp"))
        assertTrue(isVideoName("promo.mp4"))
        assertTrue(isVideoName("clip.MKV"))
        assertTrue(!isImageName("notas.txt"))
        assertTrue(!isVideoName("foto.png"))
        assertTrue(!isImageName("video.mp4"))
    }

    @Test
    fun statusNowMs_freezesAtLastDataWhileOffline() {
        assertEquals(1_000L, statusNowMs(nowMs = 1_000L, connected = true, lastDataAtMs = 500L))
        assertEquals(500L, statusNowMs(nowMs = 1_000L, connected = false, lastDataAtMs = 500L))
    }

    @Test
    fun slugify_stripsAccentsAndSeparators() {
        assertEquals("septimo", slugify("Séptimo"))
        assertEquals("primero-a", slugify("Primero A"))
        assertEquals("quinto", slugify("  Quinto  "))
        assertEquals("", slugify("¡¿!"))
    }

    @Test
    fun sorting_usesOrdenThenName() {
        val grades = sortGrades(
            listOf(
                GradeGroup("quinto", "Quinto", orden = 5),
                GradeGroup("primero", "Primero", orden = 1),
                GradeGroup("segundo", "Segundo", orden = 2),
            ),
        )
        assertEquals(listOf("primero", "segundo", "quinto"), grades.map { it.id })

        val parallels = sortParallels(
            listOf(
                ParallelGroup("c", "C", orden = 3),
                ParallelGroup("a", "A", orden = 1),
                ParallelGroup("b", "B", orden = 2),
            ),
        )
        assertEquals(listOf("a", "b", "c"), parallels.map { it.id })
    }

    @Test
    fun buildSensors_includesAssignmentLabelAndInUseChecks() {
        val now = 1_000_000L
        val sensors = mapOf(
            "device_AA:BB:CC:DD:EE:FF" to SensorMeta(deviceId = "AABBCCDDEEFF", name = "Lab 1"),
        )
        val assignments = mapOf(
            "device_AA:BB:CC:DD:EE:FF" to SensorAssignment("quinto", "Quinto", "c", "C"),
        )
        val result = buildSensors(sensors, emptyMap(), now, assignments)
        assertEquals("Quinto C", result[0].assignmentLabel)
        assertTrue(isGradeInUse(assignments, "quinto"))
        assertTrue(isParallelInUse(assignments, "quinto", "c"))
        assertTrue(!isGradeInUse(assignments, "primero"))
        assertTrue(!isParallelInUse(assignments, "quinto", "a"))
    }

    @Test
    fun buildSensors_skipsBlockedAndMismatchedIds() {
        val now = 1_000_000L
        val sensors = mapOf(
            "device_AA:BB:CC:DD:EE:FF" to SensorMeta(deviceId = "AA:BB:CC:DD:EE:FF", name = "Room 1"),
            "device_11:22:33:44:55:66" to SensorMeta(deviceId = "112233445566", blocked = true),
            "device_BROKEN" to SensorMeta(deviceId = "001122334455"),
        )
        val readings = mapOf(
            "device_AA:BB:CC:DD:EE:FF" to DeviceReading(presence = true, ts = now),
        )

        val result = buildSensors(sensors, readings, now)

        assertEquals(1, result.size)
        assertEquals("Room 1", result[0].name)
        assertEquals(SensorStatus.OCCUPIED, result[0].status)
        assertTrue(result.none { it.id == "device_BROKEN" })
    }
}
