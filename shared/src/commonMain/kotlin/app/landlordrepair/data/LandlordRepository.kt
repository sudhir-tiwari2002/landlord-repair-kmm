package app.landlordrepair.data

import app.landlordrepair.domain.Landlord
import app.landlordrepair.domain.NewReceipt
import app.landlordrepair.domain.RentLine
import app.landlordrepair.domain.RepairDetail
import app.landlordrepair.domain.RepairStatus
import app.landlordrepair.domain.RepairSummary
import app.landlordrepair.domain.RentalUnit
import app.landlordrepair.domain.UnitDraft
import app.landlordrepair.domain.UnitRecord

interface LandlordRepository {
    suspend fun login(phone: String, password: String): Landlord
    suspend fun listUnits(): List<RentalUnit>
    suspend fun getUnit(id: String): UnitRecord
    suspend fun saveUnit(draft: UnitDraft): RentalUnit
    suspend fun listRepairs(): List<RepairSummary>
    suspend fun getRepair(id: String): RepairDetail
    suspend fun openRepair(unitId: String, description: String, photo: ByteArray): RepairDetail
    suspend fun setStatus(repairId: String, status: RepairStatus): RepairDetail
    suspend fun addNote(repairId: String, text: String, photo: ByteArray?): RepairDetail
    suspend fun listRent(month: String): List<RentLine>
    suspend fun recordReceipt(tenancyId: String, receipt: NewReceipt): RentLine
}

class ApiException(message: String) : Exception(message)

class UnauthorizedException(message: String) : Exception(message)
