package app.landlordrepair.domain

enum class RepairStatus {
    OPEN,
    IN_PROGRESS,
    CLOSED,
    ;

    fun wire(): String = when (this) {
        OPEN -> "open"
        IN_PROGRESS -> "in_progress"
        CLOSED -> "closed"
    }

    fun label(): String = when (this) {
        OPEN -> "Open"
        IN_PROGRESS -> "In progress"
        CLOSED -> "Closed"
    }

    companion object {
        fun fromWire(value: String): RepairStatus = when (value) {
            "open" -> OPEN
            "in_progress" -> IN_PROGRESS
            "closed" -> CLOSED
            else -> throw IllegalArgumentException(value)
        }
    }
}

enum class AuthorRole {
    TENANT,
    LANDLORD,
    ;

    fun label(): String = when (this) {
        TENANT -> "Tenant"
        LANDLORD -> "Landlord"
    }

    companion object {
        fun fromWire(value: String): AuthorRole = when (value.lowercase()) {
            "tenant" -> TENANT
            "landlord" -> LANDLORD
            else -> throw IllegalArgumentException(value)
        }
    }
}

data class Landlord(
    val id: String,
    val name: String,
    val phone: String,
)

data class Tenancy(
    val id: String,
    val tenantName: String,
    val tenantPhone: String,
    val monthlyRentRupees: Long,
    val dueDay: Int,
    val leaseEndDate: String?,
    val tenantLink: String?,
)

data class RentalUnit(
    val id: String,
    val label: String,
    val occupied: Boolean,
    val tenancy: Tenancy?,
)

data class StatusChange(
    val status: RepairStatus,
    val authorName: String,
    val authorRole: AuthorRole,
    val atIso: String,
)

data class RepairNote(
    val id: String,
    val text: String,
    val photoUrl: String?,
    val authorName: String,
    val authorRole: AuthorRole,
    val atIso: String,
)

data class RepairSummary(
    val id: String,
    val unitId: String,
    val unitLabel: String,
    val description: String,
    val openingPhotoUrl: String,
    val status: RepairStatus,
    val openedAtIso: String,
)

data class RepairDetail(
    val id: String,
    val unitId: String,
    val unitLabel: String,
    val description: String,
    val openingPhotoUrl: String,
    val status: RepairStatus,
    val openedBy: AuthorRole,
    val openedAtIso: String,
    val statusHistory: List<StatusChange>,
    val notes: List<RepairNote>,
)

data class RentEntry(
    val id: String,
    val amountRupees: Long,
    val date: String,
    val method: String,
    val reference: String?,
)

data class RentLine(
    val tenancyId: String,
    val unitId: String,
    val unitLabel: String,
    val tenantName: String,
    val month: String,
    val amountDueRupees: Long,
    val occupied: Boolean = true,
    val entries: List<RentEntry> = emptyList(),
) {
    val amountReceivedRupees: Long get() = entries.sumOf { it.amountRupees }
    val unpaid: Boolean get() = RentRules.isUnpaid(amountDueRupees, amountReceivedRupees)
}

data class UnitRecord(
    val unit: RentalUnit,
    val repairs: List<RepairSummary>,
    val rentLines: List<RentLine>,
)

data class UnitDraft(
    val id: String? = null,
    val label: String = "",
    val occupied: Boolean = true,
    val tenantName: String = "",
    val tenantPhone: String = "",
    val monthlyRentRupees: String = "",
    val dueDay: String = "1",
    val leaseEndDate: String = "",
)

data class NewReceipt(
    val month: String,
    val amountRupees: Long,
    val date: String,
    val method: String,
    val reference: String?,
)
