package app.landlordrepair

import app.landlordrepair.data.AppSettings
import app.landlordrepair.data.LandlordRepository
import app.landlordrepair.data.remote.KtorLandlordRepository
import app.landlordrepair.data.remote.NewReceiptDto
import app.landlordrepair.data.remote.RentLineDto
import app.landlordrepair.data.remote.RepairDetailDto
import app.landlordrepair.data.remote.UnitBody
import app.landlordrepair.data.remote.createHttpClient
import app.landlordrepair.data.remote.toDomain
import app.landlordrepair.data.remote.toRequestBody
import app.landlordrepair.domain.ApiConfig
import app.landlordrepair.domain.CalendarMonths
import app.landlordrepair.domain.Format
import app.landlordrepair.domain.NewReceipt
import app.landlordrepair.domain.PhotoFiles
import app.landlordrepair.domain.RentEntry
import app.landlordrepair.domain.RentLine
import app.landlordrepair.domain.RentRules
import app.landlordrepair.domain.RepairDetail
import app.landlordrepair.domain.RepairRules
import app.landlordrepair.domain.RepairStatus
import app.landlordrepair.domain.RepairSummary
import app.landlordrepair.domain.RentalUnit
import app.landlordrepair.domain.Today
import app.landlordrepair.domain.UnitDraft
import app.landlordrepair.domain.UnitRecord
import app.landlordrepair.domain.UnitRules
import app.landlordrepair.domain.resolvePhotoUrl
import app.landlordrepair.presentation.NewRepairModel
import app.landlordrepair.presentation.RecordRentModel
import app.landlordrepair.presentation.RentModel
import app.landlordrepair.presentation.RepairsModel
import app.landlordrepair.presentation.RepairDetailModel
import app.landlordrepair.presentation.UnitEditorModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedRulesTest {
    @Test
    fun rupeesUseIndianGrouping() {
        assertEquals("₹0", Format.rupees(0))
        assertEquals("₹500", Format.rupees(500))
        assertEquals("₹15,000", Format.rupees(15_000))
        assertEquals("₹1,00,000", Format.rupees(100_000))
        assertEquals("₹12,00,000", Format.rupees(1_200_000))
    }

    @Test
    fun timesAreShownInAsiaKolkata() {
        assertEquals("4 December 2026", Format.longDate("2026-12-04"))
        assertEquals("December 2026", Format.monthLabel("2026-12"))
        assertEquals("4 December 2026, 3:15 pm", Format.whenText("2026-12-04T09:45:00Z"))
    }

    @Test
    fun datePickerMillisStayOnTheUtcCalendarDay() {
        val millis = LocalDate.parse("2026-12-04").atStartOfDayIn(TimeZone.UTC).epochSeconds * 1000
        assertEquals("2026-12-04", Format.isoDateFromEpochMillis(millis))
    }

    @Test
    fun theRentMonthIsTheCalendarMonthOn4December() {
        assertEquals("2026-12", CalendarMonths.currentMonth("2026-12-04"))
    }

    @Test
    fun decemberStartsUnpaidUntilAFullReceipt() {
        val open = line(due = 15_000)
        assertTrue(open.unpaid)
        assertEquals("Nothing recorded yet", Format.rentPosition(15_000, 0))
        val paid = RentRules.addEntry(open, entry(15_000, "2026-12-04", "UPI", null))
        assertEquals(15_000L, paid.amountReceivedRupees)
        assertFalse(paid.unpaid)
        assertEquals("Received in full", Format.rentPosition(15_000, 15_000))
    }

    @Test
    fun aPartialReceiptStaysUnpaidAndALaterAmountAddsToTheSameMonth() {
        val partial = RentRules.addEntry(line(due = 12_000), entry(5_000, "2026-12-04", "cash", null))
        assertEquals(5_000L, partial.amountReceivedRupees)
        assertTrue(partial.unpaid)
        assertEquals("₹7,000 still outstanding", Format.rentPosition(12_000, 5_000))
        val settled = RentRules.addEntry(partial, entry(7_000, "2026-12-18", "bank", "UTR123"))
        assertEquals("2026-12", settled.month)
        assertEquals(12_000L, settled.amountReceivedRupees)
        assertEquals(2, settled.entries.size)
        assertEquals("UTR123", settled.entries.last().reference)
        assertFalse(settled.unpaid)
    }

    @Test
    fun moreThanTheAmountDueStaysOnThisMonth() {
        val over = RentRules.addEntry(line(due = 15_000), entry(16_000, "2026-12-04", "UPI", null))
        assertEquals(16_000L, over.amountReceivedRupees)
        assertEquals("2026-12", over.month)
        assertFalse(over.unpaid)
        assertEquals("Received ₹16,000 this month", Format.rentPosition(15_000, 16_000))
    }

    @Test
    fun theReferenceIsOptionalAndTheMethodIsTypedText() {
        assertNull(RentRules.referenceOrNull("  "))
        assertEquals("UTR123", RentRules.referenceOrNull(" UTR123 "))
        assertNull(RentRules.validateReceipt("2026-12", "15000", "2026-12-04", "UPI"))
        assertNull(RentRules.validateReceipt("2026-12", "15000", "2026-12-04", "bank"))
        assertNull(RentRules.validateReceipt("2026-12", "15000", "2026-12-04", "cash"))
        assertNull(RentRules.validateReceipt("2026-12", "15000", "2026-12-04", "other"))
        assertEquals(
            "Enter how it arrived, such as UPI, bank, cash, or other.",
            RentRules.validateReceipt("2026-12", "15000", "2026-12-04", "  "),
        )
    }

    @Test
    fun aDateOutsideTheCalendarMonthIsRejected() {
        assertEquals(
            "The date should fall in this calendar month.",
            RentRules.validateReceipt("2026-12", "5000", "2026-11-30", "cash"),
        )
    }

    @Test
    fun aVacantLineIsDroppedAndTheUnpaidFilterKeepsPartialUnits() {
        val lines = listOf(
            line(unitId = "u1", due = 15_000, entries = listOf(entry(15_000, "2026-12-04", "UPI", null))),
            line(unitId = "u2", due = 12_000, entries = listOf(entry(5_000, "2026-12-04", "cash", null))),
            line(unitId = "v", due = 0, occupied = false),
        )
        assertEquals(listOf("u1", "u2"), RentRules.occupiedOnly(lines).map { it.unitId })
        assertEquals(listOf("u2"), RentRules.unpaid(RentRules.occupiedOnly(lines)).map { it.unitId })
    }

    @Test
    fun dueDayDefaultsToTheFirstAndLeaseEndIsOnlyADate() {
        assertEquals(1, UnitRules.dueDay(""))
        assertEquals(10, UnitRules.dueDay("10"))
        assertEquals("Due day is a day of the month, from 1 to 31.", UnitRules.validateDueDay("32"))
        assertNull(UnitRules.validate(occupiedDraft(dueDay = "")))
        val body = occupiedDraft(dueDay = "", leaseEnd = "2027-03-31").toRequestBody()
        assertEquals(1, body.dueDay)
        assertEquals("2027-03-31", body.leaseEndDate)
        val json = Json { encodeDefaults = true; explicitNulls = true }
        val keys = Json.parseToJsonElement(json.encodeToString(body)).jsonObject.keys
        assertEquals(
            setOf("label", "occupied", "tenantName", "tenantPhone", "monthlyRentRupees", "dueDay", "leaseEndDate"),
            keys,
        )
    }

    @Test
    fun aVacantUnitSendsNoTenancy() {
        val draft = UnitDraft(label = "C-3, Andheri", occupied = false)
        assertNull(UnitRules.validate(draft))
        val body = draft.toRequestBody()
        assertFalse(body.occupied)
        assertNull(body.tenantName)
        assertNull(body.monthlyRentRupees)
        assertNull(body.dueDay)
    }

    @Test
    fun openingARepairNeedsOnePhotoAndOnlyThreeStatusesExist() {
        assertEquals("Add one photo.", RepairRules.validateOpening("Leak under the sink", null))
        assertEquals("Describe the problem in a sentence.", RepairRules.validateOpening("  ", byteArrayOf(1)))
        assertNull(RepairRules.validateOpening("Leak under the sink", byteArrayOf(1)))
        assertEquals(listOf(RepairStatus.OPEN, RepairStatus.IN_PROGRESS, RepairStatus.CLOSED), RepairRules.statuses())
        assertEquals(listOf("Open", "In progress", "Closed"), RepairRules.statuses().map { it.label() })
    }

    @Test
    fun openWorkHidesClosedRepairs() {
        val repairs = listOf(
            summary("r1", RepairStatus.OPEN),
            summary("r2", RepairStatus.IN_PROGRESS),
            summary("r3", RepairStatus.CLOSED),
        )
        assertEquals(listOf("r1", "r2"), RepairRules.openWork(repairs).map { it.id })
    }

    @Test
    fun photoUrlsJoinTheBaseAndPngIsDetected() {
        assertEquals("http://api.test:3000/photos/open.jpg", resolvePhotoUrl("http://api.test:3000/", "/photos/open.jpg"))
        assertEquals("https://cdn.test/a.jpg", resolvePhotoUrl("http://api.test:3000", "https://cdn.test/a.jpg"))
        assertEquals("image/png", PhotoFiles.contentType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0)))
        assertEquals("photo.jpg", PhotoFiles.filename(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
    }

    @Test
    fun theBaseUrlMustBeAnHttpAddress() {
        assertEquals("http://10.0.2.2:3000", ApiConfig.normalizeBaseUrl(" http://10.0.2.2:3000/ "))
        assertEquals("Enter the API base URL.", ApiConfig.validateBaseUrl("  "))
        assertEquals(
            "The API base URL should start with http:// or https://.",
            ApiConfig.validateBaseUrl("10.0.2.2:3000"),
        )
    }

    @Test
    fun aClosedRepairKeepsItsPhotoNotesAndStatusTimes() {
        val json = Json { ignoreUnknownKeys = true }
        val detail = json.decodeFromString<RepairDetailDto>(
            """
            {
              "id": "r1",
              "unitId": "u1",
              "unitLabel": "B-204, Andheri",
              "description": "Leak under the sink",
              "openingPhotoUrl": "/photos/open.jpg",
              "status": "closed",
              "openedBy": "tenant",
              "openedAt": "2026-12-04T04:30:00Z",
              "statusHistory": [
                {"status": "open", "byName": "Asha", "byRole": "tenant", "at": "2026-12-04T04:30:00Z"},
                {"status": "in_progress", "byName": "Sudhir", "byRole": "landlord", "at": "2026-12-04T09:45:00Z"},
                {"status": "closed", "byName": "Sudhir", "byRole": "landlord", "at": "2026-12-05T06:00:00Z"}
              ],
              "notes": [
                {
                  "id": "n1",
                  "text": "Finished",
                  "photoUrl": "/photos/done.jpg",
                  "authorName": "Sudhir",
                  "authorRole": "landlord",
                  "at": "2026-12-05T06:00:00Z"
                }
              ],
              "amountReceivedRupees": 1
            }
            """.trimIndent(),
        ).toDomain("http://api.test:3000")
        assertEquals("http://api.test:3000/photos/open.jpg", detail.openingPhotoUrl)
        assertEquals(RepairStatus.CLOSED, detail.status)
        assertEquals(3, detail.statusHistory.size)
        assertEquals("Sudhir", detail.statusHistory.last().authorName)
        assertEquals("http://api.test:3000/photos/done.jpg", detail.notes.single().photoUrl)
        assertTrue(Format.statusLine(detail.statusHistory[1]).contains("In progress · Sudhir"))
    }

    @Test
    fun rentReceivedIsTheSumOfEntriesEvenIfATotalIsSent() {
        val json = Json { ignoreUnknownKeys = true }
        val line = json.decodeFromString<RentLineDto>(
            """
            {
              "tenancyId": "t1",
              "unitId": "u2",
              "unitLabel": "A-12, Andheri",
              "tenantName": "Ravi",
              "month": "2026-12",
              "amountDueRupees": 12000,
              "amountReceivedRupees": 1,
              "occupied": true,
              "entries": [
                {"id": "e1", "amountRupees": 5000, "date": "2026-12-04", "method": "cash", "reference": null},
                {"id": "e2", "amountRupees": 7000, "date": "2026-12-18", "method": "bank", "reference": "UTR123"}
              ]
            }
            """.trimIndent(),
        ).toDomain()
        assertEquals(12_000L, line.amountReceivedRupees)
        assertFalse(line.unpaid)
    }

    @Test
    fun aReceiptBodyIsARecordAndNotAPayment() {
        val json = Json { encodeDefaults = true; explicitNulls = true }
        val text = json.encodeToString(
            NewReceiptDto(
                month = "2026-12",
                amountRupees = 15_000,
                date = "2026-12-04",
                method = "UPI",
                reference = null,
            ),
        )
        assertEquals(
            setOf("month", "amountRupees", "date", "method", "reference"),
            Json.parseToJsonElement(text).jsonObject.keys,
        )
        assertTrue("upi" !in text.lowercase() || "method" in text)
        assertFalse(text.contains("gateway"))
        assertFalse(text.contains("intent"))
    }

    @Test
    fun theClientCallsTheConfiguredBaseUrlAndStoresTheLogin() = runBlocking {
        var unitsAuth: String? = null
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/auth/login" -> respond(LOGIN_JSON, headers = jsonHeaders())
                "/units" -> {
                    unitsAuth = request.headers[HttpHeaders.Authorization]
                    respond("""{"units":[]}""", headers = jsonHeaders())
                }
                "/rent" -> respond(RENT_JSON, headers = jsonHeaders())
                else -> respond("""{"message":"missing"}""", status = HttpStatusCode.NotFound, headers = jsonHeaders())
            }
        }
        val settings = MemorySettings().also { it.setApiBaseUrl("http://api.test:3000/") }
        val repository = KtorLandlordRepository("http://unused.test", settings, createHttpClient(engine))
        val landlord = repository.login("99999", "secret")
        assertEquals("Sudhir", landlord.name)
        assertEquals("abc", settings.token())
        repository.listUnits()
        assertEquals("Bearer abc", unitsAuth)
        val lines = repository.listRent("2026-12")
        assertEquals(5_000L, lines.single().amountReceivedRupees)
        assertTrue(lines.single().unpaid)
        assertTrue(engine.requestHistory.first().url.toString().startsWith("http://api.test:3000/auth/login"))
    }

    @Test
    fun theRepairListCanHideClosedWork() = runBlocking {
        val repository = FakeRepository()
        val model = RepairsModel(repository, {}, Dispatchers.Unconfined)
        model.refresh()
        assertEquals(3, model.state.value.repairs.size)
        model.setOpenWorkOnly(true)
        assertEquals(listOf(RepairStatus.OPEN, RepairStatus.IN_PROGRESS), model.state.value.repairs.map { it.status })
        model.close()
    }

    @Test
    fun openingARepairRequiresOnePhotoAndAFollowUpIsANote() = runBlocking {
        val repository = FakeRepository()
        val created = NewRepairModel(repository, {}, Dispatchers.Unconfined)
        created.setUnitId("u1")
        created.setDescription("Leak under the sink")
        created.submit()
        assertEquals("Add one photo.", created.state.value.error)
        assertEquals(0, repository.openCalls)
        created.setPhoto(byteArrayOf(1, 2, 3))
        created.submit()
        assertEquals(1, repository.openCalls)
        created.close()

        val detail = RepairDetailModel("r1", repository, {}, Dispatchers.Unconfined)
        detail.load()
        detail.setNote("Finished")
        detail.setNotePhoto(byteArrayOf(9))
        detail.addNote()
        assertEquals(1, repository.noteCalls)
        assertEquals(1, repository.openCalls)
        detail.close()
    }

    @Test
    fun recordingRentStoresTheTypedMethodAndLeavesTheReferenceEmpty() = runBlocking {
        val repository = FakeRepository()
        val model = RecordRentModel("t1", repository, "2026-12", "2026-12-04", {}, Dispatchers.Unconfined)
        model.setAmount("15000")
        model.setMethod("UPI")
        model.save()
        assertEquals("UPI", repository.lastReceipt?.method)
        assertNull(repository.lastReceipt?.reference)
        assertTrue(model.state.value.saved)
        model.close()
    }

    @Test
    fun thisMonthsListUsesDecemberEvenWhenTheDueDayIsLater() = runBlocking {
        val repository = FakeRepository()
        val model = RentModel(repository, Today { "2026-12-04" }, {}, Dispatchers.Unconfined)
        model.refresh()
        assertEquals("2026-12", model.state.value.month)
        assertEquals("December 2026", model.state.value.monthLabel)
        model.setUnpaidOnly(true)
        assertEquals(listOf("u2"), model.state.value.lines.map { it.unitId })
        model.close()
    }

    @Test
    fun aVacantUnitCanBeSavedWithoutATenant() = runBlocking {
        val repository = FakeRepository()
        val model = UnitEditorModel(null, repository, {}, Dispatchers.Unconfined)
        model.setLabel("C-3, Andheri")
        model.setOccupied(false)
        model.save()
        assertEquals(1, repository.saveCalls)
        assertFalse(repository.lastDraft?.occupied ?: true)
        model.close()
    }
}

private fun line(
    unitId: String = "u1",
    due: Long = 15_000,
    occupied: Boolean = true,
    entries: List<RentEntry> = emptyList(),
) = RentLine(
    tenancyId = "t-$unitId",
    unitId = unitId,
    unitLabel = unitId,
    tenantName = "Asha",
    month = "2026-12",
    amountDueRupees = due,
    occupied = occupied,
    entries = entries,
)

private fun entry(amount: Long, date: String, method: String, reference: String?) = RentEntry(
    id = "e$amount",
    amountRupees = amount,
    date = date,
    method = method,
    reference = reference,
)

private fun summary(id: String, status: RepairStatus) = RepairSummary(
    id = id,
    unitId = "u1",
    unitLabel = "B-204, Andheri",
    description = "Leak",
    openingPhotoUrl = "http://api.test/open.jpg",
    status = status,
    openedAtIso = "2026-12-04T04:30:00Z",
)

private fun occupiedDraft(dueDay: String, leaseEnd: String = "") = UnitDraft(
    label = "B-204, Andheri",
    occupied = true,
    tenantName = "Asha",
    tenantPhone = "99999",
    monthlyRentRupees = "15000",
    dueDay = dueDay,
    leaseEndDate = leaseEnd,
)

private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

private const val LOGIN_JSON = """{"token":"abc","landlord":{"id":"l1","name":"Sudhir","phone":"99999"}}"""

private const val RENT_JSON =
    """{"month":"2026-12","lines":[{"tenancyId":"t1","unitId":"u1","unitLabel":"B-204, Andheri","tenantName":"Asha","month":"2026-12","amountDueRupees":15000,"amountReceivedRupees":99999,"occupied":true,"entries":[{"id":"e1","amountRupees":5000,"date":"2026-12-04","method":"cash","reference":null}]}]}"""

private class MemorySettings : AppSettings {
    private var base: String? = null
    private var sessionToken: String? = null
    private var name: String? = null
    override fun apiBaseUrl(): String? = base
    override fun setApiBaseUrl(url: String) { base = url }
    override fun token(): String? = sessionToken
    override fun landlordName(): String? = name
    override fun setSession(token: String, name: String) {
        sessionToken = token
        this.name = name
    }
    override fun clearSession() {
        sessionToken = null
        name = null
    }
}

private class FakeRepository : LandlordRepository {
    var openCalls = 0
    var noteCalls = 0
    var saveCalls = 0
    var lastDraft: UnitDraft? = null
    var lastReceipt: NewReceipt? = null
    private val detail = RepairDetail(
        id = "r1",
        unitId = "u1",
        unitLabel = "B-204, Andheri",
        description = "Leak under the sink",
        openingPhotoUrl = "memory://opening",
        status = RepairStatus.OPEN,
        openedBy = app.landlordrepair.domain.AuthorRole.TENANT,
        openedAtIso = "2026-12-04T04:30:00Z",
        statusHistory = emptyList(),
        notes = emptyList(),
    )

    override suspend fun login(phone: String, password: String) = error("unused")
    override suspend fun listUnits() = emptyList<RentalUnit>()
    override suspend fun getUnit(id: String) = UnitRecord(RentalUnit(id, "C-3, Andheri", false, null), emptyList(), emptyList())
    override suspend fun saveUnit(draft: UnitDraft): RentalUnit {
        saveCalls += 1
        lastDraft = draft
        return RentalUnit(draft.id ?: "new", draft.label, draft.occupied, null)
    }
    override suspend fun listRepairs() = listOf(
        summary("r1", RepairStatus.OPEN),
        summary("r2", RepairStatus.IN_PROGRESS),
        summary("r3", RepairStatus.CLOSED),
    )
    override suspend fun getRepair(id: String) = detail
    override suspend fun openRepair(unitId: String, description: String, photo: ByteArray): RepairDetail {
        openCalls += 1
        return detail.copy(description = description, openingPhotoUrl = "memory://opening")
    }
    override suspend fun setStatus(repairId: String, status: RepairStatus) = detail.copy(status = status)
    override suspend fun addNote(repairId: String, text: String, photo: ByteArray?): RepairDetail {
        noteCalls += 1
        return detail
    }
    override suspend fun listRent(month: String) = listOf(
        line(unitId = "u1", due = 15_000, entries = listOf(entry(15_000, "2026-12-04", "UPI", null))),
        line(unitId = "u2", due = 12_000, entries = listOf(entry(5_000, "2026-12-04", "cash", null))),
        line(unitId = "v", occupied = false),
    )
    override suspend fun recordReceipt(tenancyId: String, receipt: NewReceipt): RentLine {
        lastReceipt = receipt
        return line()
    }
}
