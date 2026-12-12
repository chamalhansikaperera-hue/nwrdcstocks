package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class WorkspaceRoleMode {
    ADMIN,
    USER
}

enum class UserTab {
    STOCK,
    INBOUND,
    OUTBOUND
}

enum class AdminTab {
    UPLOADS,
    REPORTS,
    LIVE_STOCK,
    USERS
}

enum class ReportTypeFilter {
    ALL,
    INBOUND,
    OUTBOUND
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeWarehouseId: String = "",
    val activeOperatorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val name: String = "",
    val joinCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WarehouseCode(
    @DocumentId val id: String = "",
    val warehouseId: String = "",
    val warehouseName: String = "",
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WarehouseMember(
    @DocumentId val id: String = "",
    val memberUid: String = "",
    val displayName: String = "",
    val role: String = "USER",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val requesterUid: String = "",
    val displayName: String = "",
    val joinCode: String = "",
    val status: String = "PENDING",
    val warehouseOwnerId: String = "",
    val adminUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LocationMaster(
    @DocumentId val id: String = "",
    val code: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ArrivalBatch(
    @DocumentId val id: String = "",
    val partNumber: String = "",
    val description: String = "",
    val wdr: String = "",
    val expireDate: String = "",
    val quantity: Long = 0L,
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LiveStockItem(
    @DocumentId val id: String = "",
    val location: String = "",
    val partNumber: String = "",
    val description: String = "",
    val wdr: String = "",
    val expireDate: String = "",
    val quantity: Long = 0L,
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StockTransaction(
    @DocumentId val id: String = "",
    val partNumber: String = "",
    val description: String = "",
    val wdr: String = "",
    val expireDate: String = "",
    val quantity: Long = 0L,
    val location: String = "",
    val type: String = "INBOUND",
    val operatorId: String = "",
    val actorUid: String = "",
    val timestampLabel: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class OperatorProfile(
    @DocumentId val id: String = "",
    val operatorCode: String = "",
    val fullName: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class ParsedArrivalRow(
    val partNumber: String,
    val description: String,
    val wdr: String,
    val expireDate: String,
    val quantity: Long,
)

data class ParsedLiveStockRow(
    val location: String,
    val partNumber: String,
    val description: String,
    val wdr: String,
    val expireDate: String,
    val quantity: Long,
)

data class QuickPickCatalogItem(
    val partNumber: String,
    val description: String,
    val wdr: String,
    val expireDate: String,
)

object CsvParser {
    private val dateRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    fun isValidIsoDate(value: String): Boolean = dateRegex.matches(value.trim())

    fun parseLocations(rawText: String, existingCodes: Set<String>): List<String> {
        return rawText.split(Regex("[\\r\\n,]+"))
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() && it.length <= 60 }
            .distinct()
            .filterNot { existingCodes.contains(it) }
    }

    fun parseArrivals(rawText: String): List<ParsedArrivalRow> {
        val result = mutableListOf<ParsedArrivalRow>()
        rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val cols = line.split(",").map { it.trim() }
            if (cols.size >= 5) {
                val partNo = cols[0].uppercase().take(80)
                val desc = cols[1].take(200)
                val wdr = cols[2].uppercase().take(80)
                val expire = cols[3]
                val qty = cols[4].toLongOrNull()
                if (partNo.isNotEmpty() && desc.isNotEmpty() && wdr.isNotEmpty() &&
                    isValidIsoDate(expire) && qty != null && qty in 1L..10_000_000L
                ) {
                    result.add(ParsedArrivalRow(partNo, desc, wdr, expire, qty))
                }
            }
        }
        return result
    }

    fun parseLiveStock(rawText: String): List<ParsedLiveStockRow> {
        val result = mutableListOf<ParsedLiveStockRow>()
        rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val cols = line.split(",").map { it.trim() }
            if (cols.size >= 6) {
                val loc = cols[0].uppercase().take(60)
                val partNo = cols[1].uppercase().take(80)
                val desc = cols[2].take(200)
                val wdr = cols[3].uppercase().take(80)
                val expire = cols[4]
                val qty = cols[5].toLongOrNull()
                if (loc.isNotEmpty() && partNo.isNotEmpty() && desc.isNotEmpty() &&
                    wdr.isNotEmpty() && isValidIsoDate(expire) && qty != null && qty in 1L..10_000_000L
                ) {
                    result.add(ParsedLiveStockRow(loc, partNo, desc, wdr, expire, qty))
                }
            }
        }
        return result
    }

    fun formatTransactionsCsv(transactions: List<StockTransaction>): String {
        val sb = StringBuilder()
        sb.appendLine("Part No,Description,WDR,Expire,Qty,Location,Type,User ID,Timestamp")
        transactions.forEach { tx ->
            val safeDesc = tx.description.replace("\"", "\"\"")
            sb.appendLine(
                "${tx.partNumber},\"$safeDesc\",${tx.wdr},${tx.expireDate},${tx.quantity},${tx.location},${tx.type},${tx.operatorId},${tx.timestampLabel}"
            )
        }
        return sb.toString()
    }
}
