package ec.edu.unesum.lumbre.model

/** A sensor that has not written a fresh ts within this window is disconnected. */
const val STALE_MS = 60_000L

enum class SensorStatus { OCCUPIED, FREE, DISCONNECTED }

/** Raw metadata stored at `sensors/device_<id>`. */
data class SensorMeta(
    val deviceId: String = "",
    val name: String? = null,
    val owner: String? = null,
    val blocked: Boolean = false,
)

/** Raw reading stored at `device_data/device_<id>`. */
data class DeviceReading(
    val presence: Boolean = false,
    val ts: Long? = null,
)

/** Display-ready sensor: metadata joined with its derived status. */
data class Sensor(
    val id: String,
    val name: String,
    val status: SensorStatus,
    val owner: String? = null,
    /** Label of the grade+parallel currently assigned to this lab, if any. */
    val assignmentLabel: String? = null,
    /** Label of the teacher currently assigned to this lab, if any. */
    val teacherLabel: String? = null,
)

/** One subject a teacher can teach, nested inside the teacher catalog entry. */
data class TeacherSubject(
    val id: String,
    val name: String,
    val orden: Int,
)

/** One teacher in the catalog, with every subject they can teach. */
data class Teacher(
    val id: String,
    val name: String,
    val subjects: List<TeacherSubject> = emptyList(),
)

/** Current teacher assignment for one lab/sensor (one teacher per lab). */
data class TeacherAssignment(
    val teacherId: String,
    val teacherName: String,
    val subject: String,
    val subjectId: String = "",
) {
    val label: String get() = "$teacherName · $subject"
}

/**
 * Normalizes the legacy single-subject field (`materia`) into a subject list,
 * so teachers written before subjects were nested keep working unchanged.
 */
fun legacySubjects(materia: String?): List<TeacherSubject> {
    val name = materia?.trim().orEmpty()
    if (name.isEmpty()) return emptyList()
    return listOf(TeacherSubject(id = slugify(name), name = name, orden = 1))
}

/** Subjects ordered by stored order, then name. */
fun sortSubjects(subjects: List<TeacherSubject>): List<TeacherSubject> =
    subjects.sortedWith(compareBy<TeacherSubject> { it.orden }.thenBy { it.name.lowercase() })

/** Teachers ordered alphabetically by name. */
fun sortTeachers(teachers: List<Teacher>): List<Teacher> =
    teachers.sortedBy { it.name.lowercase() }

fun isTeacherInUse(assignments: Map<String, TeacherAssignment>, teacherId: String): Boolean =
    assignments.values.any { it.teacherId == teacherId }

fun isSubjectInUse(
    assignments: Map<String, TeacherAssignment>,
    teacherId: String,
    subjectId: String,
): Boolean = assignments.values.any { it.teacherId == teacherId && it.subjectId == subjectId }

/** One parallel (section) inside a grade, e.g. "A" in "Primero A". */
data class ParallelGroup(
    val id: String,
    val name: String,
    val orden: Int,
)

/** One grade with its parallels, e.g. "Primero" with parallels A and B. */
data class GradeGroup(
    val id: String,
    val name: String,
    val orden: Int,
    val paralelos: List<ParallelGroup> = emptyList(),
)

/** Current grade+parallel assignment for one lab/sensor. */
data class SensorAssignment(
    val gradeId: String,
    val gradeName: String,
    val parallelId: String,
    val parallelName: String,
) {
    val label: String get() = "$gradeName $parallelName"
}

/** Database-key slug for a catalog name ("Séptimo" -> "septimo", "Primero A" -> "primero-a"). */
fun slugify(value: String): String {
    val stripped = java.text.Normalizer.normalize(value.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return stripped.replace(Regex("[^a-z0-9]+"), "-").trim('-')
}

/** Grades ordered by stored order, then name. */
fun sortGrades(grades: List<GradeGroup>): List<GradeGroup> =
    grades.sortedWith(compareBy<GradeGroup> { it.orden }.thenBy { it.name.lowercase() })

/** Parallels ordered by stored order, then name. */
fun sortParallels(parallels: List<ParallelGroup>): List<ParallelGroup> =
    parallels.sortedWith(compareBy<ParallelGroup> { it.orden }.thenBy { it.name.lowercase() })

/**
 * Assignments that belong to sensors which still exist and are not blocked.
 * Orphaned assignments (left behind when a lab was deleted before unlink
 * cleaned them up) must not block catalog deletions.
 */
fun <T> activeAssignments(
    assignments: Map<String, T>,
    sensors: Map<String, SensorMeta>,
): Map<String, T> = assignments.filterKeys { sensorId ->
    sensors[sensorId]?.blocked == false
}

fun isGradeInUse(assignments: Map<String, SensorAssignment>, gradeId: String): Boolean =
    assignments.values.any { it.gradeId == gradeId }

fun isParallelInUse(assignments: Map<String, SensorAssignment>, gradeId: String, parallelId: String): Boolean =
    assignments.values.any { it.gradeId == gradeId && it.parallelId == parallelId }

/**
 * Normalizes a MAC the way the Flet app did: strip `device_`, uppercase,
 * keep hex digits only, then re-join into colon-separated pairs. A trailing
 * partial pair (odd-length input) is dropped.
 */
fun normalizeMac(value: String): String {
    val chars = value.removePrefix("device_").uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
    return chars.chunked(2).filter { it.length == 2 }.joinToString(":")
}

/**
 * Live input formatting for the MAC field: keep hex digits only (uppercase,
 * max 12) and insert `:` every two digits, so typing `48aff36a8dcc` becomes
 * `48:AF:F3:6A:8D:CC` as you type.
 */
fun formatMacInput(raw: String): String {
    val hex = raw.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(12)
    return hex.chunked(2).joinToString(":")
}

/** True only for a complete MAC in colon format (6 uppercase hex pairs). */
fun isValidMac(value: String): Boolean =
    value.matches(Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}"))

/**
 * Cursor index in a formatted MAC that sits right after the [digitCount]-th
 * hex digit (skipping colons). Recomputing the selection this way after
 * auto-formatting keeps typed digits in order instead of stranding the
 * cursor before an inserted colon.
 */
fun cursorAfterDigits(formatted: String, digitCount: Int): Int {
    var seen = 0
    for ((index, ch) in formatted.withIndex()) {
        if (seen == digitCount) return index
        if (ch in '0'..'9' || ch in 'A'..'F') seen++
    }
    return formatted.length
}

/**
 * Reference time for status derivation. While the phone itself is offline,
 * statuses freeze at the last data arrival instead of flipping every
 * sensor to disconnected just because the phone was asleep.
 */
fun statusNowMs(nowMs: Long, connected: Boolean, lastDataAtMs: Long): Long =
    if (connected) nowMs else lastDataAtMs

fun deriveStatus(reading: DeviceReading?, nowMs: Long): SensorStatus {
    if (reading?.ts == null || nowMs - reading.ts > STALE_MS) return SensorStatus.DISCONNECTED
    return if (reading.presence) SensorStatus.OCCUPIED else SensorStatus.FREE
}

/**
 * Joins sensor metadata with readings, skipping blocked sensors and sensors
 * whose id does not match `device_<normalized MAC>` (same rule as the Flet app).
 */
fun buildSensors(
    sensors: Map<String, SensorMeta>,
    readings: Map<String, DeviceReading>,
    nowMs: Long,
    assignments: Map<String, SensorAssignment> = emptyMap(),
    teacherAssignments: Map<String, TeacherAssignment> = emptyMap(),
): List<Sensor> = sensors.entries.mapNotNull { (sensorId, meta) ->
    val deviceId = normalizeMac(meta.deviceId)
    if (meta.blocked || sensorId != "device_$deviceId") {
        null
    } else {
        Sensor(
            id = sensorId,
            name = meta.name ?: sensorId,
            status = deriveStatus(readings[sensorId], nowMs),
            owner = meta.owner,
            assignmentLabel = assignments[sensorId]?.label,
            teacherLabel = teacherAssignments[sensorId]?.label,
        )
    }
}
