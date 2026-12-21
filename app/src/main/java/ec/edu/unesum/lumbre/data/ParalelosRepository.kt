package ec.edu.unesum.lumbre.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import ec.edu.unesum.lumbre.model.GradeGroup
import ec.edu.unesum.lumbre.model.ParallelGroup
import ec.edu.unesum.lumbre.model.SensorAssignment
import ec.edu.unesum.lumbre.model.isGradeInUse
import ec.edu.unesum.lumbre.model.isParallelInUse
import ec.edu.unesum.lumbre.model.slugify
import ec.edu.unesum.lumbre.model.sortGrades
import ec.edu.unesum.lumbre.model.sortParallels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Grade/parallel catalog (`paralelos`) and per-lab assignments (`assignments`)
 * in RTDB. Reads are public (TV/phone display); writes are admin-only by
 * security rules, so only a signed-in admin can mutate the catalog.
 */
class ParalelosRepository {

    private val database: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }

    fun observeCatalog(): Flow<List<GradeGroup>> = callbackFlow {
        val ref = database.getReference("paralelos")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val grades = snapshot.children.mapNotNull { gradeNode ->
                    @Suppress("UNCHECKED_CAST")
                    val value = gradeNode.value as? Map<String, Any?> ?: return@mapNotNull null
                    val gradeId = gradeNode.key ?: return@mapNotNull null
                    @Suppress("UNCHECKED_CAST")
                    val parallelsMap = value["paralelos"] as? Map<String, Any?> ?: emptyMap()
                    val parallels = parallelsMap.entries.mapNotNull { (parallelId, raw) ->
                        @Suppress("UNCHECKED_CAST")
                        val p = raw as? Map<String, Any?> ?: return@mapNotNull null
                        ParallelGroup(
                            id = parallelId,
                            name = p["nombre"] as? String ?: parallelId,
                            orden = (p["orden"] as? Number)?.toInt() ?: 0,
                        )
                    }
                    GradeGroup(
                        id = gradeId,
                        name = value["nombre"] as? String ?: gradeId,
                        orden = (value["orden"] as? Number)?.toInt() ?: 0,
                        paralelos = sortParallels(parallels),
                    )
                }
                trySend(sortGrades(grades))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    fun observeAssignments(): Flow<Map<String, SensorAssignment>> = callbackFlow {
        val ref = database.getReference("assignments")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val result = mutableMapOf<String, SensorAssignment>()
                for (child in snapshot.children) {
                    @Suppress("UNCHECKED_CAST")
                    val value = child.value as? Map<String, Any?> ?: continue
                    val sensorId = child.key ?: continue
                    result[sensorId] = SensorAssignment(
                        gradeId = value["gradoId"] as? String ?: continue,
                        gradeName = value["grado"] as? String ?: continue,
                        parallelId = value["paraleloId"] as? String ?: continue,
                        parallelName = value["paralelo"] as? String ?: continue,
                    )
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

    private suspend fun currentCatalog(): List<GradeGroup> {
        val snapshot = database.getReference("paralelos").get().await()
        return snapshot.children.mapNotNull { gradeNode ->
            @Suppress("UNCHECKED_CAST")
            val value = gradeNode.value as? Map<String, Any?> ?: return@mapNotNull null
            val gradeId = gradeNode.key ?: return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            val parallelsMap = value["paralelos"] as? Map<String, Any?> ?: emptyMap()
            GradeGroup(
                id = gradeId,
                name = value["nombre"] as? String ?: gradeId,
                orden = (value["orden"] as? Number)?.toInt() ?: 0,
                paralelos = parallelsMap.entries.mapNotNull { (parallelId, raw) ->
                    @Suppress("UNCHECKED_CAST")
                    val p = raw as? Map<String, Any?> ?: return@mapNotNull null
                    ParallelGroup(parallelId, p["nombre"] as? String ?: parallelId, (p["orden"] as? Number)?.toInt() ?: 0)
                },
            )
        }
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

    private suspend fun currentAssignments(): Map<String, SensorAssignment> {
        val snapshot = database.getReference("assignments").get().await()
        val result = mutableMapOf<String, SensorAssignment>()
        for (child in snapshot.children) {
            @Suppress("UNCHECKED_CAST")
            val value = child.value as? Map<String, Any?> ?: continue
            result[child.key ?: continue] = SensorAssignment(
                gradeId = value["gradoId"] as? String ?: continue,
                gradeName = value["grado"] as? String ?: continue,
                parallelId = value["paraleloId"] as? String ?: continue,
                parallelName = value["paralelo"] as? String ?: continue,
            )
        }
        val activeIds = activeSensorIds()
        return result.filterKeys { it in activeIds }
    }

    suspend fun addGrade(rawName: String) {
        val name = rawName.trim()
        require(name.isNotEmpty()) { "Grade name is empty" }
        val id = slugify(name)
        require(id.isNotEmpty()) { "Grade name is invalid" }
        val catalog = currentCatalog()
        require(catalog.none { it.id == id }) { "Grade already exists" }
        val orden = (catalog.maxOfOrNull { it.orden } ?: 0) + 1
        database.getReference("paralelos").child(id)
            .setValue(mapOf("nombre" to name, "orden" to orden)).await()
    }

    suspend fun deleteGrade(gradeId: String) {
        try {
            require(!isGradeInUse(currentAssignments(), gradeId)) { "Grade is in use" }
        } catch (e: CancellationException) {
            throw e
        }
        database.getReference("paralelos").child(gradeId).removeValue().await()
    }

    suspend fun addParallel(gradeId: String, rawName: String) {
        val name = rawName.trim()
        require(name.isNotEmpty()) { "Parallel name is empty" }
        val id = slugify(name)
        require(id.isNotEmpty()) { "Parallel name is invalid" }
        val grade = currentCatalog().find { it.id == gradeId }
        require(grade != null) { "Grade not found" }
        require(grade.paralelos.none { it.id == id }) { "Parallel already exists" }
        val orden = (grade.paralelos.maxOfOrNull { it.orden } ?: 0) + 1
        database.getReference("paralelos").child(gradeId).child("paralelos").child(id)
            .setValue(mapOf("nombre" to name, "orden" to orden)).await()
    }

    suspend fun deleteParallel(gradeId: String, parallelId: String) {
        try {
            require(!isParallelInUse(currentAssignments(), gradeId, parallelId)) { "Parallel is in use" }
        } catch (e: CancellationException) {
            throw e
        }
        database.getReference("paralelos").child(gradeId).child("paralelos").child(parallelId)
            .removeValue().await()
    }

    suspend fun setAssignment(sensorId: String, assignment: SensorAssignment) {
        val value = mapOf(
            "gradoId" to assignment.gradeId,
            "grado" to assignment.gradeName,
            "paraleloId" to assignment.parallelId,
            "paralelo" to assignment.parallelName,
            "updatedAt" to com.google.firebase.database.ServerValue.TIMESTAMP,
        )
        database.getReference("assignments").child(sensorId).setValue(value).await()
    }

    suspend fun clearAssignment(sensorId: String) {
        database.getReference("assignments").child(sensorId).removeValue().await()
    }
}
