package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BulkHandlingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun formatCurrentTimestampLabel(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return formatter.format(Date())
    }

    private fun generateJoinCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString {
            append("WH")
            repeat(6) {
                append(chars.random())
            }
        }
    }

    // =========================================================================
    // REAL-TIME OBSERVERS (Query.snapshots() with ServerTimestampBehavior.ESTIMATE)
    // =========================================================================

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeWarehouses(userId: String): Flow<List<Warehouse>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user list." }
        val path = "warehouses"
        emitAll(
            db.collection("warehouses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Warehouse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLocations(warehouseId: String, userId: String): Flow<List<LocationMaster>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/locations"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("locations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LocationMaster::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.code }
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeArrivals(warehouseId: String, userId: String): Flow<List<ArrivalBatch>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/arrivals"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("arrivals")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ArrivalBatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<ArrivalBatch> { it.expireDate }.thenBy { it.partNumber })
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLiveStock(warehouseId: String, userId: String): Flow<List<LiveStockItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/liveStock"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("liveStock")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LiveStockItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<LiveStockItem> { it.expireDate }.thenBy { it.location })
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(warehouseId: String, userId: String): Flow<List<StockTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/transactions"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("transactions")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StockTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMembers(warehouseId: String, userId: String): Flow<List<WarehouseMember>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/members"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("members")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WarehouseMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<WarehouseMember> { it.role == "ADMIN" }.thenBy { it.displayName })
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOperators(warehouseId: String, userId: String): Flow<List<OperatorProfile>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/operators"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("operators")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OperatorProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.operatorCode }
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeJoinRequests(warehouseId: String, userId: String): Flow<List<JoinRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed." }
        val path = "warehouses/$warehouseId/joinRequests"
        emitAll(
            db.collection("warehouses").document(warehouseId).collection("joinRequests")
                .whereArrayContains("adminUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(JoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "PENDING" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val root = extractFirestoreRootError(error) ?: throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // =========================================================================
    // BOOTSTRAP & WORKSPACE MANAGEMENT
    // =========================================================================

    suspend fun bootstrapSession(displayName: String, email: String?): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val safeName = displayName.trim().ifEmpty { "Warehouse Admin" }.take(100)
        val userRef = db.collection("users").document(uid)
        return try {
            val userSnap = userRef.get().await()
            val existingWarehouses = db.collection("warehouses")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .toObjects(Warehouse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val activeWarehouseId = if (existingWarehouses.isNotEmpty()) {
                val savedId = userSnap.getString("activeWarehouseId")
                existingWarehouses.firstOrNull { it.id == savedId }?.id ?: existingWarehouses.first().id
            } else {
                createWarehouseInternal(uid, safeName, "Main Warehouse")
            }

            if (!userSnap.exists()) {
                val profilePayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                    "activeWarehouseId" to activeWarehouseId,
                    "activeOperatorName" to safeName.take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(profilePayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to safeName,
                    "email" to email?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                    "activeWarehouseId" to activeWarehouseId,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.update(updatePayload).await()
            }

            Result.success(activeWarehouseId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun createWarehouseInternal(uid: String, displayName: String, name: String): String {
        val safeName = name.trim().ifEmpty { "Main Warehouse" }.take(100)
        val warehouseRef = db.collection("warehouses").document()
        val joinCode = generateJoinCode()
        val codeRef = db.collection("warehouseCodes").document(joinCode)
        val memberRef = warehouseRef.collection("members").document(uid)

        val batch = db.batch()
        batch.set(
            warehouseRef,
            mapOf(
                "name" to safeName,
                "joinCode" to joinCode,
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "adminUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            codeRef,
            mapOf(
                "warehouseId" to warehouseRef.id,
                "warehouseName" to safeName,
                "ownerId" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            memberRef,
            mapOf(
                "memberUid" to uid,
                "displayName" to displayName.take(100),
                "role" to "ADMIN",
                "ownerId" to uid,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        return warehouseRef.id
    }

    suspend fun createWarehouse(name: String, displayName: String): Result<String> {
        return try {
            val uid = requireUserId()
            require(name.trim().isNotEmpty()) { "Warehouse name is required" }
            val warehouseId = createWarehouseInternal(uid, displayName.ifBlank { "Admin" }, name)
            db.collection("users").document(uid).update(
                mapOf(
                    "activeWarehouseId" to warehouseId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(warehouseId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "warehouses")
            Result.failure(e)
        }
    }

    suspend fun setActiveWarehouse(warehouseId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "activeWarehouseId" to warehouseId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setActiveOperatorName(operatorName: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "activeOperatorName" to operatorName.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun requestJoinWarehouse(rawCode: String, displayName: String): Result<String> {
        val code = rawCode.trim().uppercase()
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{6,12}$"))) { "Enter a valid 6–12 character Warehouse Code" }
            val codeSnap = db.collection("warehouseCodes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("Warehouse code '$code' not found"))
            }
            val codeData = codeSnap.toObject(WarehouseCode::class.java)
                ?: return Result.failure(IllegalArgumentException("Invalid warehouse code record"))

            val reqRef = db.collection("warehouses")
                .document(codeData.warehouseId)
                .collection("joinRequests")
                .document(uid)

            reqRef.set(
                mapOf(
                    "requesterUid" to uid,
                    "displayName" to displayName.trim().ifEmpty { "Operator" }.take(100),
                    "joinCode" to code,
                    "status" to "PENDING",
                    "warehouseOwnerId" to codeData.ownerId,
                    "adminUids" to listOf(codeData.ownerId),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(codeData.warehouseName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "warehouseCodes/$code")
            Result.failure(e)
        }
    }

    // =========================================================================
    // TEAM MEMBER & OPERATOR MANAGEMENT (ADMIN)
    // =========================================================================

    suspend fun approveJoinRequest(
        warehouse: Warehouse,
        request: JoinRequest,
        grantAdmin: Boolean
    ): Result<Unit> {
        val whPath = "warehouses/${warehouse.id}"
        return try {
            val uid = requireUserId()
            check(uid in warehouse.adminUids) { "Only warehouse admins can approve requests" }
            val newMembers = (warehouse.memberUids + request.requesterUid).distinct()
            val newAdmins = if (grantAdmin) {
                (warehouse.adminUids + request.requesterUid).distinct()
            } else {
                warehouse.adminUids
            }
            require(newMembers.size <= 50) { "Maximum 50 members per warehouse" }
            require(newAdmins.size <= 10) { "Maximum 10 admins per warehouse" }

            // Step 1: Update warehouse document first so rules see updated membership
            val whRef = db.collection("warehouses").document(warehouse.id)
            whRef.update(
                mapOf(
                    "memberUids" to newMembers,
                    "adminUids" to newAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Step 2: Create member record + mark joinRequest approved
            val step2Batch = db.batch()
            step2Batch.set(
                whRef.collection("members").document(request.requesterUid),
                mapOf(
                    "memberUid" to request.requesterUid,
                    "displayName" to request.displayName.take(100),
                    "role" to if (grantAdmin) "ADMIN" else "USER",
                    "ownerId" to warehouse.ownerId,
                    "memberUids" to newMembers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            step2Batch.update(
                whRef.collection("joinRequests").document(request.requesterUid),
                mapOf(
                    "status" to "APPROVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            step2Batch.commit().await()

            // Step 3: Propagate memberUids across subcollections so new member sees all live data
            syncSubcollectionMembers(warehouse.id, uid, newMembers)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, whPath)
            Result.failure(e)
        }
    }

    suspend fun rejectJoinRequest(warehouseId: String, requesterUid: String): Result<Unit> {
        val path = "warehouses/$warehouseId/joinRequests/$requesterUid"
        return try {
            requireUserId()
            db.collection("warehouses").document(warehouseId)
                .collection("joinRequests").document(requesterUid)
                .update(
                    mapOf(
                        "status" to "REJECTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(
        warehouse: Warehouse,
        member: WarehouseMember,
        promoteToAdmin: Boolean
    ): Result<Unit> {
        val path = "warehouses/${warehouse.id}/members/${member.memberUid}"
        return try {
            val uid = requireUserId()
            check(uid in warehouse.adminUids) { "Only admins can change roles" }
            require(member.memberUid != warehouse.ownerId) { "Warehouse owner must remain Admin" }

            val newAdmins = if (promoteToAdmin) {
                (warehouse.adminUids + member.memberUid).distinct()
            } else {
                warehouse.adminUids.filter { it != member.memberUid }
            }
            require(newAdmins.size <= 10) { "Maximum 10 admins per warehouse" }

            val whRef = db.collection("warehouses").document(warehouse.id)
            whRef.update(
                mapOf(
                    "adminUids" to newAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            whRef.collection("members").document(member.memberUid).update(
                mapOf(
                    "role" to if (promoteToAdmin) "ADMIN" else "USER",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(warehouse: Warehouse, memberUid: String): Result<Unit> {
        val path = "warehouses/${warehouse.id}/members/$memberUid"
        return try {
            val uid = requireUserId()
            check(uid in warehouse.adminUids) { "Only admins can remove members" }
            require(memberUid != warehouse.ownerId) { "Cannot remove warehouse owner" }

            val newMembers = warehouse.memberUids.filter { it != memberUid }
            val newAdmins = warehouse.adminUids.filter { it != memberUid }
            val whRef = db.collection("warehouses").document(warehouse.id)

            whRef.update(
                mapOf(
                    "memberUids" to newMembers,
                    "adminUids" to newAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            whRef.collection("members").document(memberUid).delete().await()
            syncSubcollectionMembers(warehouse.id, uid, newMembers)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncSubcollectionMembers(
        warehouseId: String,
        adminUid: String,
        newMembers: List<String>
    ) {
        val whRef = db.collection("warehouses").document(warehouseId)
        val collections = listOf("members", "locations", "arrivals", "liveStock", "transactions", "operators")
        val refsToUpdate = mutableListOf<DocumentReference>()
        for (col in collections) {
            val docs = whRef.collection(col)
                .whereArrayContains("memberUids", adminUid)
                .get()
                .await()
            docs.documents.forEach { refsToUpdate.add(it.reference) }
        }
        refsToUpdate.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { ref ->
                batch.update(
                    ref,
                    mapOf(
                        "memberUids" to newMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun addOperatorProfile(
        warehouse: Warehouse,
        fullName: String,
        operatorCode: String
    ): Result<Unit> {
        val path = "warehouses/${warehouse.id}/operators"
        return try {
            requireUserId()
            val cleanName = fullName.trim().take(100)
            val cleanCode = operatorCode.trim().uppercase().take(50)
            require(cleanName.isNotEmpty() && cleanCode.isNotEmpty()) { "Name and Operator ID are required" }

            db.collection("warehouses").document(warehouse.id)
                .collection("operators").document()
                .set(
                    mapOf(
                        "operatorCode" to cleanCode,
                        "fullName" to cleanName,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOperatorProfile(warehouseId: String, operatorId: String): Result<Unit> {
        val path = "warehouses/$warehouseId/operators/$operatorId"
        return try {
            requireUserId()
            db.collection("warehouses").document(warehouseId)
                .collection("operators").document(operatorId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // STOCK, INBOUND, OUTBOUND OPERATIONS
    // =========================================================================

    suspend fun addOrEditLiveStock(
        warehouse: Warehouse,
        existingLocations: List<LocationMaster>,
        existingLiveStock: List<LiveStockItem>,
        editStockId: String?,
        location: String,
        partNumber: String,
        description: String,
        wdr: String,
        expireDate: String,
        quantity: Long,
        operatorId: String
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/liveStock"
        return try {
            val uid = requireUserId()
            val cleanLoc = location.trim().uppercase().take(60)
            val cleanPart = partNumber.trim().uppercase().take(80)
            val cleanDesc = description.trim().take(200)
            val cleanWdr = wdr.trim().uppercase().take(80)
            val cleanExpire = expireDate.trim()
            val cleanOp = operatorId.trim().ifEmpty { "Operator" }.take(80)

            require(cleanLoc.isNotEmpty() && cleanPart.isNotEmpty() && cleanDesc.isNotEmpty() && cleanWdr.isNotEmpty()) {
                "All fields are required"
            }
            require(CsvParser.isValidIsoDate(cleanExpire)) { "Expire date must be YYYY-MM-DD" }
            require(quantity in 1L..10_000_000L) { "Quantity must be between 1 and 10,000,000" }

            val batch = db.batch()
            if (existingLocations.none { it.code.equals(cleanLoc, ignoreCase = true) }) {
                batch.set(
                    whRef.collection("locations").document(),
                    mapOf(
                        "code" to cleanLoc,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (!editStockId.isNullOrBlank()) {
                batch.update(
                    whRef.collection("liveStock").document(editStockId),
                    mapOf(
                        "location" to cleanLoc,
                        "partNumber" to cleanPart,
                        "description" to cleanDesc,
                        "wdr" to cleanWdr,
                        "expireDate" to cleanExpire,
                        "quantity" to quantity,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val mergeTarget = existingLiveStock.firstOrNull {
                    it.location.equals(cleanLoc, ignoreCase = true) &&
                        it.partNumber.equals(cleanPart, ignoreCase = true) &&
                        it.wdr.equals(cleanWdr, ignoreCase = true) &&
                        it.expireDate == cleanExpire
                }
                if (mergeTarget != null) {
                    batch.update(
                        whRef.collection("liveStock").document(mergeTarget.id),
                        mapOf(
                            "quantity" to (mergeTarget.quantity + quantity),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        whRef.collection("liveStock").document(),
                        mapOf(
                            "location" to cleanLoc,
                            "partNumber" to cleanPart,
                            "description" to cleanDesc,
                            "wdr" to cleanWdr,
                            "expireDate" to cleanExpire,
                            "quantity" to quantity,
                            "ownerId" to warehouse.ownerId,
                            "memberUids" to warehouse.memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                batch.set(
                    whRef.collection("transactions").document(),
                    mapOf(
                        "partNumber" to cleanPart,
                        "description" to cleanDesc,
                        "wdr" to cleanWdr,
                        "expireDate" to cleanExpire,
                        "quantity" to quantity,
                        "location" to cleanLoc,
                        "type" to "INBOUND",
                        "operatorId" to cleanOp,
                        "actorUid" to uid,
                        "timestampLabel" to formatCurrentTimestampLabel(),
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLiveStock(warehouseId: String, stockId: String): Result<Unit> {
        val path = "warehouses/$warehouseId/liveStock/$stockId"
        return try {
            requireUserId()
            db.collection("warehouses").document(warehouseId)
                .collection("liveStock").document(stockId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmInboundPutaway(
        warehouse: Warehouse,
        arrival: ArrivalBatch,
        existingLocations: List<LocationMaster>,
        existingLiveStock: List<LiveStockItem>,
        editedWdr: String,
        editedExpireDate: String,
        putawayQty: Long,
        toLocation: String,
        operatorId: String
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/arrivals/${arrival.id}"
        return try {
            val uid = requireUserId()
            val cleanWdr = editedWdr.trim().uppercase().take(80)
            val cleanExpire = editedExpireDate.trim()
            val cleanLoc = toLocation.trim().uppercase().take(60)
            val cleanOp = operatorId.trim().ifEmpty { "Operator" }.take(80)

            require(cleanWdr.isNotEmpty() && cleanLoc.isNotEmpty()) { "WDR and Location are required" }
            require(CsvParser.isValidIsoDate(cleanExpire)) { "Expire date must be YYYY-MM-DD" }
            require(putawayQty in 1L..arrival.quantity) { "Quantity must be between 1 and ${arrival.quantity}" }

            val batch = db.batch()
            val arrivalRef = whRef.collection("arrivals").document(arrival.id)
            val remaining = arrival.quantity - putawayQty
            if (remaining <= 0L) {
                batch.delete(arrivalRef)
            } else {
                batch.update(
                    arrivalRef,
                    mapOf(
                        "quantity" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (existingLocations.none { it.code.equals(cleanLoc, ignoreCase = true) }) {
                batch.set(
                    whRef.collection("locations").document(),
                    mapOf(
                        "code" to cleanLoc,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val mergeTarget = existingLiveStock.firstOrNull {
                it.location.equals(cleanLoc, ignoreCase = true) &&
                    it.partNumber.equals(arrival.partNumber, ignoreCase = true) &&
                    it.wdr.equals(cleanWdr, ignoreCase = true) &&
                    it.expireDate == cleanExpire
            }
            if (mergeTarget != null) {
                batch.update(
                    whRef.collection("liveStock").document(mergeTarget.id),
                    mapOf(
                        "quantity" to (mergeTarget.quantity + putawayQty),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    whRef.collection("liveStock").document(),
                    mapOf(
                        "location" to cleanLoc,
                        "partNumber" to arrival.partNumber,
                        "description" to arrival.description,
                        "wdr" to cleanWdr,
                        "expireDate" to cleanExpire,
                        "quantity" to putawayQty,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                whRef.collection("transactions").document(),
                mapOf(
                    "partNumber" to arrival.partNumber,
                    "description" to arrival.description,
                    "wdr" to cleanWdr,
                    "expireDate" to cleanExpire,
                    "quantity" to putawayQty,
                    "location" to cleanLoc,
                    "type" to "INBOUND",
                    "operatorId" to cleanOp,
                    "actorUid" to uid,
                    "timestampLabel" to formatCurrentTimestampLabel(),
                    "ownerId" to warehouse.ownerId,
                    "memberUids" to warehouse.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmOutboundDispatch(
        warehouse: Warehouse,
        stockItem: LiveStockItem,
        outQty: Long,
        operatorId: String
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/liveStock/${stockItem.id}"
        return try {
            val uid = requireUserId()
            val cleanOp = operatorId.trim().ifEmpty { "Operator" }.take(80)
            require(outQty in 1L..stockItem.quantity) { "Out quantity must be between 1 and ${stockItem.quantity}" }

            val batch = db.batch()
            val stockRef = whRef.collection("liveStock").document(stockItem.id)
            val remaining = stockItem.quantity - outQty
            if (remaining <= 0L) {
                batch.delete(stockRef)
            } else {
                batch.update(
                    stockRef,
                    mapOf(
                        "quantity" to remaining,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                whRef.collection("transactions").document(),
                mapOf(
                    "partNumber" to stockItem.partNumber,
                    "description" to stockItem.description,
                    "wdr" to stockItem.wdr,
                    "expireDate" to stockItem.expireDate,
                    "quantity" to outQty,
                    "location" to stockItem.location,
                    "type" to "OUTBOUND",
                    "operatorId" to cleanOp,
                    "actorUid" to uid,
                    "timestampLabel" to formatCurrentTimestampLabel(),
                    "ownerId" to warehouse.ownerId,
                    "memberUids" to warehouse.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // ADMIN CSV UPLOADS, REPORTS EDIT/REMOVE & DATA RESETS
    // =========================================================================

    suspend fun uploadLocations(
        warehouse: Warehouse,
        newCodes: List<String>
    ): Result<Int> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/locations"
        return try {
            requireUserId()
            newCodes.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { code ->
                    batch.set(
                        whRef.collection("locations").document(),
                        mapOf(
                            "code" to code.trim().uppercase().take(60),
                            "ownerId" to warehouse.ownerId,
                            "memberUids" to warehouse.memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(newCodes.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLocation(warehouseId: String, locationId: String): Result<Unit> {
        val path = "warehouses/$warehouseId/locations/$locationId"
        return try {
            requireUserId()
            db.collection("warehouses").document(warehouseId)
                .collection("locations").document(locationId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadArrivals(
        warehouse: Warehouse,
        rows: List<ParsedArrivalRow>
    ): Result<Int> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/arrivals"
        return try {
            requireUserId()
            rows.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    batch.set(
                        whRef.collection("arrivals").document(),
                        mapOf(
                            "partNumber" to row.partNumber,
                            "description" to row.description,
                            "wdr" to row.wdr,
                            "expireDate" to row.expireDate,
                            "quantity" to row.quantity,
                            "ownerId" to warehouse.ownerId,
                            "memberUids" to warehouse.memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(rows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadLiveStockCsv(
        warehouse: Warehouse,
        existingLocations: List<LocationMaster>,
        existingLiveStock: List<LiveStockItem>,
        rows: List<ParsedLiveStockRow>,
        operatorId: String
    ): Result<Int> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/liveStock"
        return try {
            val uid = requireUserId()
            val cleanOp = operatorId.trim().ifEmpty { "Admin" }.take(80)
            val timestampLabel = formatCurrentTimestampLabel()

            val knownLocations = existingLocations.map { it.code.uppercase() }.toMutableSet()
            // Accumulate merged stock deltas in memory first so multiple CSV rows for same bucket combine cleanly
            data class StockBucketKey(val loc: String, val part: String, val wdr: String, val exp: String)
            val existingByKey = existingLiveStock.associateBy {
                StockBucketKey(it.location.uppercase(), it.partNumber.uppercase(), it.wdr.uppercase(), it.expireDate)
            }.toMutableMap()
            val addedQtyByKey = linkedMapOf<StockBucketKey, Long>()
            val descByKey = mutableMapOf<StockBucketKey, String>()
            val newLocationsToCreate = linkedSetOf<String>()

            rows.forEach { row ->
                if (knownLocations.add(row.location)) {
                    newLocationsToCreate.add(row.location)
                }
                val key = StockBucketKey(row.location, row.partNumber, row.wdr, row.expireDate)
                addedQtyByKey[key] = (addedQtyByKey[key] ?: 0L) + row.quantity
                descByKey[key] = row.description
            }

            val operations = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()

            newLocationsToCreate.forEach { locCode ->
                operations.add { batch ->
                    batch.set(
                        whRef.collection("locations").document(),
                        mapOf(
                            "code" to locCode,
                            "ownerId" to warehouse.ownerId,
                            "memberUids" to warehouse.memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            addedQtyByKey.forEach { (key, deltaQty) ->
                val existing = existingByKey[key]
                if (existing != null) {
                    operations.add { batch ->
                        batch.update(
                            whRef.collection("liveStock").document(existing.id),
                            mapOf(
                                "quantity" to (existing.quantity + deltaQty),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    operations.add { batch ->
                        batch.set(
                            whRef.collection("liveStock").document(),
                            mapOf(
                                "location" to key.loc,
                                "partNumber" to key.part,
                                "description" to (descByKey[key] ?: key.part),
                                "wdr" to key.wdr,
                                "expireDate" to key.exp,
                                "quantity" to deltaQty,
                                "ownerId" to warehouse.ownerId,
                                "memberUids" to warehouse.memberUids,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            rows.forEach { row ->
                operations.add { batch ->
                    batch.set(
                        whRef.collection("transactions").document(),
                        mapOf(
                            "partNumber" to row.partNumber,
                            "description" to row.description,
                            "wdr" to row.wdr,
                            "expireDate" to row.expireDate,
                            "quantity" to row.quantity,
                            "location" to row.location,
                            "type" to "INBOUND",
                            "operatorId" to cleanOp,
                            "actorUid" to uid,
                            "timestampLabel" to timestampLabel,
                            "ownerId" to warehouse.ownerId,
                            "memberUids" to warehouse.memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            operations.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { applyOp -> applyOp(batch) }
                batch.commit().await()
            }
            Result.success(rows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearArrivals(warehouseId: String, arrivals: List<ArrivalBatch>): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouseId)
        val path = "warehouses/$warehouseId/arrivals"
        return try {
            requireUserId()
            arrivals.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { arr ->
                    batch.delete(whRef.collection("arrivals").document(arr.id))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun editTransactionWithStockAdjustment(
        warehouse: Warehouse,
        tx: StockTransaction,
        existingLocations: List<LocationMaster>,
        existingLiveStock: List<LiveStockItem>,
        newPart: String,
        newDesc: String,
        newWdr: String,
        newExpire: String,
        newQty: Long,
        newLoc: String
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/transactions/${tx.id}"
        return try {
            requireUserId()
            val cleanPart = newPart.trim().uppercase().take(80)
            val cleanDesc = newDesc.trim().take(200)
            val cleanWdr = newWdr.trim().uppercase().take(80)
            val cleanExpire = newExpire.trim()
            val cleanLoc = newLoc.trim().uppercase().take(60)
            require(cleanPart.isNotEmpty() && cleanDesc.isNotEmpty() && cleanWdr.isNotEmpty() && cleanLoc.isNotEmpty())
            require(CsvParser.isValidIsoDate(cleanExpire))
            require(newQty in 1L..10_000_000L)

            val batch = db.batch()
            if (existingLocations.none { it.code.equals(cleanLoc, ignoreCase = true) }) {
                batch.set(
                    whRef.collection("locations").document(),
                    mapOf(
                        "code" to cleanLoc,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            applyStockAdjustmentInBatch(
                batch = batch,
                warehouse = warehouse,
                existingLiveStock = existingLiveStock,
                tx = tx,
                newPart = cleanPart,
                newDesc = cleanDesc,
                newWdr = cleanWdr,
                newExpire = cleanExpire,
                newLoc = cleanLoc,
                newQty = newQty,
                isRemoval = false
            )

            batch.update(
                whRef.collection("transactions").document(tx.id),
                mapOf(
                    "partNumber" to cleanPart,
                    "description" to cleanDesc,
                    "wdr" to cleanWdr,
                    "expireDate" to cleanExpire,
                    "quantity" to newQty,
                    "location" to cleanLoc,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeTransactionWithStockReversal(
        warehouse: Warehouse,
        tx: StockTransaction,
        existingLiveStock: List<LiveStockItem>
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val path = "warehouses/${warehouse.id}/transactions/${tx.id}"
        return try {
            requireUserId()
            val batch = db.batch()
            applyStockAdjustmentInBatch(
                batch = batch,
                warehouse = warehouse,
                existingLiveStock = existingLiveStock,
                tx = tx,
                newPart = tx.partNumber,
                newDesc = tx.description,
                newWdr = tx.wdr,
                newExpire = tx.expireDate,
                newLoc = tx.location,
                newQty = tx.quantity,
                isRemoval = true
            )
            batch.delete(whRef.collection("transactions").document(tx.id))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun applyStockAdjustmentInBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        warehouse: Warehouse,
        existingLiveStock: List<LiveStockItem>,
        tx: StockTransaction,
        newPart: String,
        newDesc: String,
        newWdr: String,
        newExpire: String,
        newLoc: String,
        newQty: Long,
        isRemoval: Boolean
    ) {
        val whRef = db.collection("warehouses").document(warehouse.id)
        val oldSign = if (tx.type == "INBOUND") 1L else -1L
        val newSign = if (isRemoval) 0L else oldSign
        val effectiveNewQty = if (isRemoval) 0L else newQty

        val sameBucket = tx.partNumber.equals(newPart, ignoreCase = true) &&
            tx.wdr.equals(newWdr, ignoreCase = true) &&
            tx.expireDate == newExpire &&
            tx.location.equals(newLoc, ignoreCase = true)

        fun findStock(part: String, wdr: String, exp: String, loc: String): LiveStockItem? {
            return existingLiveStock.firstOrNull {
                it.partNumber.equals(part, ignoreCase = true) &&
                    it.wdr.equals(wdr, ignoreCase = true) &&
                    it.expireDate == exp &&
                    it.location.equals(loc, ignoreCase = true)
            }
        }

        fun applyDeltaToBucket(part: String, desc: String, wdr: String, exp: String, loc: String, delta: Long) {
            if (delta == 0L) return
            val existing = findStock(part, wdr, exp, loc)
            if (existing != null) {
                val updatedQty = (existing.quantity + delta).coerceAtLeast(0L)
                val ref = whRef.collection("liveStock").document(existing.id)
                if (updatedQty <= 0L) {
                    batch.delete(ref)
                } else {
                    batch.update(
                        ref,
                        mapOf(
                            "quantity" to updatedQty,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else if (delta > 0L) {
                batch.set(
                    whRef.collection("liveStock").document(),
                    mapOf(
                        "location" to loc.uppercase(),
                        "partNumber" to part.uppercase(),
                        "description" to desc,
                        "wdr" to wdr.uppercase(),
                        "expireDate" to exp,
                        "quantity" to delta,
                        "ownerId" to warehouse.ownerId,
                        "memberUids" to warehouse.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }

        if (sameBucket && !isRemoval) {
            val netDelta = (newSign * effectiveNewQty) - (oldSign * tx.quantity)
            applyDeltaToBucket(newPart, newDesc, newWdr, newExpire, newLoc, netDelta)
            return
        }

        // Reverse old transaction impact
        applyDeltaToBucket(tx.partNumber, tx.description, tx.wdr, tx.expireDate, tx.location, -(oldSign * tx.quantity))
        // Apply new transaction impact
        if (!isRemoval) {
            applyDeltaToBucket(newPart, newDesc, newWdr, newExpire, newLoc, newSign * effectiveNewQty)
        }
    }

    suspend fun resetOperationalData(
        warehouseId: String,
        locations: List<LocationMaster>,
        arrivals: List<ArrivalBatch>,
        liveStock: List<LiveStockItem>,
        transactions: List<StockTransaction>
    ): Result<Unit> {
        val whRef = db.collection("warehouses").document(warehouseId)
        val path = "warehouses/$warehouseId"
        return try {
            requireUserId()
            val refs = buildList {
                locations.forEach { add(whRef.collection("locations").document(it.id)) }
                arrivals.forEach { add(whRef.collection("arrivals").document(it.id)) }
                liveStock.forEach { add(whRef.collection("liveStock").document(it.id)) }
                transactions.forEach { add(whRef.collection("transactions").document(it.id)) }
            }
            refs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
