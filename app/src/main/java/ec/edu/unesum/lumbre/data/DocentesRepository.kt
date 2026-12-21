package ec.edu.unesum.lumbre.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import ec.edu.unesum.lumbre.model.Teacher
import ec.edu.unesum.lumbre.model.TeacherAssignment
import ec.edu.unesum.lumbre.model.TeacherSubject
import ec.edu.unesum.lumbre.model.isSubjectInUse
import ec.edu.unesum.lumbre.model.isTeacherInUse
import ec.edu.unesum.lumbre.model.legacySubjects
import ec.edu.unesum.lumbre.model.slugify
import ec.edu.unesum.lumbre.model.sortSubjects
import ec.edu.unesum.lumbre.model.sortTeachers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Teacher catalog (`docentes/{id}` = `{nombre, materias}`) and per-lab teacher
 * assignments (`docenteAssignments/{sensorId}`, one teacher+subject per lab)
 * in RTDB. Reads are public; writes are admin-only by security rules.
 * Teachers written with the legacy single `materia` field are normalized to a
 * one-subject list on read, so no data migration is needed.
 */
class DocentesRepository {

    private val database: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }

    private fun parseTeacher(node: DataSnapshot): Teacher? {
        @Suppress("UNCHECKED_CAST")
        val value = node.value as? Map<String, Any?> ?: return null
        val id = node.key ?: return null
        val name = value["nombre"] as? String ?: return null
        @Suppress("UNCHECKED_CAST")
        val subjectsMap = value["materias"] as? Map<String, Any?>
        val subjects = if (subjectsMap != null) {
            sortSubjects(
                subjectsMap.entries.mapNotNull { (subjectId, raw) ->
                    @Suppress("UNCHECKED_CAST")
                    val s = raw as? Map<String, Any?> ?: return@mapNotNull null
                    TeacherSubject(
                        id = subjectId,
                        name = s["nombre"] as? String ?: subjectId,
                        orden = (s["orden"] as? Number)?.toInt() ?: 0,
                    )
                },
            )
        } else {
            legacySubjects(value["materia"] as? String)
        }
        return Teacher(id = id, name = name, subjects = subjects)
    }

    private fun parseAssignment(sensorId: String, value: Map<String, Any?>): TeacherAssignment? {
        val subject = value["materia"] as? String ?: return null
        return TeacherAssignment(
            teacherId = value["docenteId"] as? String ?: return null,
            teacherName = value["docente"] as? String ?: return null,
            subject = subject,
            subjectId = value["materiaId"] as? String ?: slugify(subject),
        )
    }

    fun observeTeachers(): Flow<List<Teacher>> = callbackFlow {
        val ref = database.getReference("docentes")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(sortTeachers(snapshot.children.mapNotNull { parseTeacher(it) }))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeTeacherAssignments(): Flow<Map<String, TeacherAssignment>> = callbackFlow {
        val ref = database.getReference("docenteAssignments")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val result = mutableMapOf<String, TeacherAssignment>()
                for (child in snapshot.children) {
                    @Suppress("UNCHECKED_CAST")
                    val value = child.value as? Map<String, Any?> ?: continue
                    val sensorId = child.key ?: continue
                    result[sensorId] = parseAssignment(sensorId, value) ?: continue
                }
                trySend(result)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private suspend fun currentTeachers(): List<Teacher> {
        val snapshot = database.getReference("docentes").get().await()
        return snapshot.children.mapNotNull { parseTeacher(it) }
    }

    /** Sensors that still exist and are not blocked (orphan assignments don't count). */
    private suspend fun activeSensorIds(): Set<String> {
        val snapshot = database.getReference("sensors").get().await()
        return snapshot.children.mapNotNull { child ->
            @Suppress("UNCHECKED_CAST")
            val value = child.value as? Map<String, Any?>
            if (value?.get("blocked") == true) null else child.key
        }.toSet()
    }

    private suspend fun currentAssignments(): Map<String, TeacherAssignment> {
        val snapshot = database.getReference("docenteAssignments").get().await()
        val result = mutableMapOf<String, TeacherAssignment>()
        for (child in snapshot.children) {
            @Suppress("UNCHECKED_CAST")
            val value = child.value as? Map<String, Any?> ?: continue
            val sensorId = child.key ?: continue
            result[sensorId] = parseAssignment(sensorId, value) ?: continue
        }
        val activeIds = activeSensorIds()
        return result.filterKeys { it in activeIds }
    }

    suspend fun addTeacher(rawName: String, rawSubject: String) {
        val name = rawName.trim()
        val subject = rawSubject.trim()
        require(name.isNotEmpty()) { "Teacher name is empty" }
        require(subject.isNotEmpty()) { "Teacher subject is empty" }
        val id = slugify(name)
        require(id.isNotEmpty()) { "Teacher name is invalid" }
        val ref = database.getReference("docentes").child(id)
        require(ref.get().await().value == null) { "Teacher already exists" }
        val subjectId = slugify(subject)
        require(subjectId.isNotEmpty()) { "Teacher subject is invalid" }
        ref.setValue(
            mapOf(
                "nombre" to name,
                "materias" to mapOf(subjectId to mapOf("nombre" to subject, "orden" to 1)),
            ),
        ).await()
    }

    suspend fun deleteTeacher(teacherId: String) {
        try {
            require(!isTeacherInUse(currentAssignments(), teacherId)) { "Teacher is in use" }
        } catch (e: CancellationException) {
            throw e
        }
        database.getReference("docentes").child(teacherId).removeValue().await()
    }

    suspend fun addTeacherSubject(teacherId: String, rawSubject: String) {
        val subject = rawSubject.trim()
        require(subject.isNotEmpty()) { "Teacher subject is empty" }
        val subjectId = slugify(subject)
        require(subjectId.isNotEmpty()) { "Teacher subject is invalid" }
        val teacher = currentTeachers().find { it.id == teacherId }
        require(teacher != null) { "Teacher not found" }
        require(teacher.subjects.none { it.id == subjectId }) { "Subject already exists" }
        val orden = (teacher.subjects.maxOfOrNull { it.orden } ?: 0) + 1
        database.getReference("docentes").child(teacherId).child("materias").child(subjectId)
            .setValue(mapOf("nombre" to subject, "orden" to orden)).await()
    }

    suspend fun deleteTeacherSubject(teacherId: String, subjectId: String) {
        try {
            require(!isSubjectInUse(currentAssignments(), teacherId, subjectId)) { "Subject is in use" }
        } catch (e: CancellationException) {
            throw e
        }
        val ref = database.getReference("docentes").child(teacherId)
        ref.child("materias").child(subjectId).removeValue().await()
        // Legacy single-subject teachers normalize on read; drop the legacy
        // field too so the deleted subject does not reappear.
        if (ref.get().await().hasChild("materia")) {
            ref.updateChildren(mapOf("materia" to null)).await()
        }
    }

    suspend fun setTeacherAssignment(sensorId: String, assignment: TeacherAssignment) {
        val value = mapOf(
            "docenteId" to assignment.teacherId,
            "docente" to assignment.teacherName,
            "materiaId" to assignment.subjectId,
            "materia" to assignment.subject,
            "updatedAt" to com.google.firebase.database.ServerValue.TIMESTAMP,
        )
        database.getReference("docenteAssignments").child(sensorId).setValue(value).await()
    }

    suspend fun clearTeacherAssignment(sensorId: String) {
        database.getReference("docenteAssignments").child(sensorId).removeValue().await()
    }
}
