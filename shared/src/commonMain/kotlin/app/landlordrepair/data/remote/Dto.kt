package app.landlordrepair.data.remote

import app.landlordrepair.data.ApiException
import app.landlordrepair.domain.AuthorRole
import app.landlordrepair.domain.Landlord
import app.landlordrepair.domain.RentEntry
import app.landlordrepair.domain.RentLine
import app.landlordrepair.domain.RepairDetail
import app.landlordrepair.domain.RepairNote
import app.landlordrepair.domain.RepairStatus
import app.landlordrepair.domain.RepairSummary
import app.landlordrepair.domain.RentalUnit
import app.landlordrepair.domain.StatusChange
import app.landlordrepair.domain.Tenancy
import app.landlordrepair.domain.UnitDraft
import app.landlordrepair.domain.UnitRecord
import app.landlordrepair.domain.UnitRules
import app.landlordrepair.domain.resolvePhotoUrl
import kotlinx.serialization.Serializable

@Serializable
internal data class ErrorDto(val message: String = "")

@Serializable
internal data class LoginRequest(val phone: String, val password: String)

@Serializable
internal data class LoginResponse(val token: String, val landlord: LandlordDto)

@Serializable
internal data class LandlordDto(val id: String, val name: String, val phone: String)

@Serializable
internal data class UnitsResponse(val units: List<UnitDto> = emptyList())

@Serializable
internal data class UnitDto(
    val id: String,
    val label: String,
    val occupied: Boolean,
    val tenancy: TenancyDto? = null,
)

@Serializable
internal data class TenancyDto(
    val id: String,
    val tenantName: String,
    val tenantPhone: String,
    val monthlyRentRupees: Long,
    val dueDay: Int = 1,
    val leaseEndDate: String? = null,
    val tenantLink: String? = null,
)

@Serializable
internal data class UnitBody(
    val label: String,
    val occupied: Boolean,
    val tenantName: String? = null,
    val tenantPhone: String? = null,
    val monthlyRentRupees: Long? = null,
    val dueDay: Int? = null,
    val leaseEndDate: String? = null,
)

@Serializable
internal data class UnitRecordResponse(
    val unit: UnitDto,
    val repairs: List<RepairSummaryDto> = emptyList(),
    val rentLines: List<RentLineDto> = emptyList(),
)

@Serializable
internal data class RepairsResponse(val repairs: List<RepairSummaryDto> = emptyList())

@Serializable
internal data class RepairSummaryDto(
    val id: String,
    val unitId: String,
    val unitLabel: String = "",
    val description: String,
    val openingPhotoUrl: String,
    val status: String,
    val openedAt: String,
)

@Serializable
internal data class RepairDetailDto(
    val id: String,
    val unitId: String,
    val unitLabel: String = "",
    val description: String,
    val openingPhotoUrl: String,
    val status: String,
    val openedBy: String,
    val openedAt: String,
    val statusHistory: List<StatusChangeDto> = emptyList(),
    val notes: List<RepairNoteDto> = emptyList(),
)

@Serializable
internal data class StatusChangeDto(
    val status: String,
    val byName: String,
    val byRole: String,
    val at: String,
)

@Serializable
internal data class RepairNoteDto(
    val id: String,
    val text: String,
    val photoUrl: String? = null,
    val authorName: String,
    val authorRole: String,
    val at: String,
)

@Serializable
internal data class StatusBody(val status: String)

@Serializable
internal data class RentResponse(
    val month: String,
    val lines: List<RentLineDto> = emptyList(),
)

@Serializable
internal data class RentLineDto(
    val tenancyId: String,
    val unitId: String,
    val unitLabel: String = "",
    val tenantName: String = "",
    val month: String,
    val amountDueRupees: Long,
    val occupied: Boolean = true,
    val entries: List<RentEntryDto> = emptyList(),
)

@Serializable
internal data class RentEntryDto(
    val id: String,
    val amountRupees: Long,
    val date: String,
    val method: String,
    val reference: String? = null,
)

@Serializable
internal data class NewReceiptDto(
    val month: String,
    val amountRupees: Long,
    val date: String,
    val method: String,
    val reference: String? = null,
)

internal object ApiPaths {
    const val LOGIN = "auth/login"
    const val UNITS = "units"
    const val REPAIRS = "repairs"
    const val RENT = "rent"

    fun unit(id: String) = "units/$id"
    fun repair(id: String) = "repairs/$id"
    fun repairStatus(id: String) = "repairs/$id/status"
    fun repairNotes(id: String) = "repairs/$id/notes"
    fun rentEntries(tenancyId: String) = "tenancies/$tenancyId/rent-entries"
}

internal fun UnitDraft.toRequestBody(): UnitBody {
    if (!occupied) {
        return UnitBody(label = label.trim(), occupied = false)
    }
    return UnitBody(
        label = label.trim(),
        occupied = true,
        tenantName = tenantName.trim(),
        tenantPhone = tenantPhone.trim(),
        monthlyRentRupees = monthlyRentRupees.trim().toLong(),
        dueDay = UnitRules.dueDay(dueDay),
        leaseEndDate = UnitRules.leaseEndOrNull(leaseEndDate),
    )
}

internal fun LandlordDto.toDomain() = Landlord(id = id, name = name, phone = phone)

internal fun TenancyDto.toDomain() = Tenancy(
    id = id,
    tenantName = tenantName,
    tenantPhone = tenantPhone,
    monthlyRentRupees = monthlyRentRupees,
    dueDay = dueDay,
    leaseEndDate = leaseEndDate,
    tenantLink = tenantLink,
)

internal fun UnitDto.toDomain() = RentalUnit(
    id = id,
    label = label,
    occupied = occupied,
    tenancy = tenancy?.toDomain(),
)

internal fun RepairSummaryDto.toDomain(baseUrl: String) = RepairSummary(
    id = id,
    unitId = unitId,
    unitLabel = unitLabel,
    description = description,
    openingPhotoUrl = resolvePhotoUrl(baseUrl, openingPhotoUrl).orEmpty(),
    status = status.toStatus(),
    openedAtIso = openedAt,
)

internal fun RepairDetailDto.toDomain(baseUrl: String) = RepairDetail(
    id = id,
    unitId = unitId,
    unitLabel = unitLabel,
    description = description,
    openingPhotoUrl = resolvePhotoUrl(baseUrl, openingPhotoUrl).orEmpty(),
    status = status.toStatus(),
    openedBy = AuthorRole.fromWire(openedBy),
    openedAtIso = openedAt,
    statusHistory = statusHistory.map { it.toDomain() },
    notes = notes.map { it.toDomain(baseUrl) },
)

internal fun StatusChangeDto.toDomain() = StatusChange(
    status = status.toStatus(),
    authorName = byName,
    authorRole = AuthorRole.fromWire(byRole),
    atIso = at,
)

internal fun RepairNoteDto.toDomain(baseUrl: String) = RepairNote(
    id = id,
    text = text,
    photoUrl = resolvePhotoUrl(baseUrl, photoUrl),
    authorName = authorName,
    authorRole = AuthorRole.fromWire(authorRole),
    atIso = at,
)

internal fun RentEntryDto.toDomain() = RentEntry(
    id = id,
    amountRupees = amountRupees,
    date = date,
    method = method,
    reference = reference,
)

internal fun RentLineDto.toDomain() = RentLine(
    tenancyId = tenancyId,
    unitId = unitId,
    unitLabel = unitLabel,
    tenantName = tenantName,
    month = month,
    amountDueRupees = amountDueRupees,
    occupied = occupied,
    entries = entries.map { it.toDomain() },
)

internal fun UnitRecordResponse.toDomain(baseUrl: String) = UnitRecord(
    unit = unit.toDomain(),
    repairs = repairs.map { it.toDomain(baseUrl) },
    rentLines = rentLines.map { it.toDomain() },
)

private fun String.toStatus(): RepairStatus = try {
    RepairStatus.fromWire(this)
} catch (_: IllegalArgumentException) {
    throw ApiException("The API returned a status this app does not use.")
}
