package app.landlordrepair.presentation

import app.landlordrepair.data.AppSettings
import app.landlordrepair.data.LandlordRepository
import app.landlordrepair.data.UnauthorizedException
import app.landlordrepair.domain.ApiConfig
import app.landlordrepair.domain.CalendarMonths
import app.landlordrepair.domain.Format
import app.landlordrepair.domain.NewReceipt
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SessionState(val signedIn: Boolean = false, val name: String = "")

class SessionModel(
    private val settings: AppSettings,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun current(): SessionState = _state.value

    fun watch(callback: (SessionState) -> Unit): CloseableSubscription = state.watch(callback)

    fun signedIn(name: String) {
        _state.value = SessionState(signedIn = true, name = name)
    }

    fun signOut() {
        settings.clearSession()
        _state.value = SessionState(signedIn = false, name = "")
    }

    private fun read(): SessionState {
        val token = settings.token()
        return if (token.isNullOrBlank()) {
            SessionState(signedIn = false, name = "")
        } else {
            SessionState(signedIn = true, name = settings.landlordName().orEmpty())
        }
    }
}

data class LoginState(
    val baseUrl: String = "",
    val phone: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
)

class LoginModel(
    private val repository: LandlordRepository,
    private val settings: AppSettings,
    defaultBaseUrl: String,
    private val onSignedIn: (String) -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(
        LoginState(baseUrl = settings.apiBaseUrl()?.takeIf { it.isNotBlank() } ?: defaultBaseUrl),
    )
    val state: StateFlow<LoginState> = _state.asStateFlow()

    fun current(): LoginState = _state.value
    fun watch(callback: (LoginState) -> Unit) = state.watch(callback)
    fun setBaseUrl(value: String) { _state.value = _state.value.copy(baseUrl = value, error = null) }
    fun setPhone(value: String) { _state.value = _state.value.copy(phone = value, error = null) }
    fun setPassword(value: String) { _state.value = _state.value.copy(password = value, error = null) }

    fun signIn() {
        val current = _state.value
        ApiConfig.validateBaseUrl(current.baseUrl)?.let { message ->
            _state.value = current.copy(error = message)
            return
        }
        if (current.phone.trim().isEmpty()) {
            _state.value = current.copy(error = "Enter the phone number.")
            return
        }
        if (current.password.isEmpty()) {
            _state.value = current.copy(error = "Enter the password.")
            return
        }
        settings.setApiBaseUrl(ApiConfig.normalizeBaseUrl(current.baseUrl))
        _state.value = current.copy(loading = true, error = null)
        scope.launch {
            try {
                val landlord = repository.login(current.phone, current.password)
                _state.value = _state.value.copy(loading = false, password = "")
                onSignedIn(landlord.name)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }
}

data class RepairsState(
    val loading: Boolean = false,
    val openWorkOnly: Boolean = false,
    val repairs: List<RepairSummary> = emptyList(),
    val error: String? = null,
)

class RepairsModel(
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private var all: List<RepairSummary> = emptyList()
    private val _state = MutableStateFlow(RepairsState())
    val state: StateFlow<RepairsState> = _state.asStateFlow()

    fun current(): RepairsState = _state.value
    fun watch(callback: (RepairsState) -> Unit) = state.watch(callback)

    fun setOpenWorkOnly(value: Boolean) {
        _state.value = _state.value.copy(openWorkOnly = value)
        publish(loading = _state.value.loading)
    }

    fun refresh() {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                all = repository.listRepairs()
                publish(loading = false)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }

    private fun publish(loading: Boolean) {
        val visible = if (_state.value.openWorkOnly) RepairRules.openWork(all) else all
        _state.value = _state.value.copy(loading = loading, repairs = visible)
    }
}

data class RepairDetailState(
    val loading: Boolean = false,
    val repair: RepairDetail? = null,
    val statuses: List<RepairStatus> = RepairRules.statuses(),
    val noteText: String = "",
    val hasNotePhoto: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
)

class RepairDetailModel(
    private val repairId: String,
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private var notePhoto: ByteArray? = null
    private val _state = MutableStateFlow(RepairDetailState())
    val state: StateFlow<RepairDetailState> = _state.asStateFlow()

    fun current(): RepairDetailState = _state.value
    fun watch(callback: (RepairDetailState) -> Unit) = state.watch(callback)
    fun setNote(value: String) { _state.value = _state.value.copy(noteText = value, error = null) }

    fun setNotePhoto(bytes: ByteArray) {
        notePhoto = bytes
        _state.value = _state.value.copy(hasNotePhoto = bytes.isNotEmpty(), error = null)
    }

    fun clearNotePhoto() {
        notePhoto = null
        _state.value = _state.value.copy(hasNotePhoto = false)
    }

    fun load() {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                val repair = repository.getRepair(repairId)
                _state.value = _state.value.copy(loading = false, repair = repair)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }

    fun setStatus(status: RepairStatus) {
        if (_state.value.saving) return
        _state.value = _state.value.copy(saving = true, error = null)
        scope.launch {
            try {
                val repair = repository.setStatus(repairId, status)
                _state.value = _state.value.copy(saving = false, repair = repair)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(saving = false, error = error.userMessage())
            }
        }
    }

    fun addNote() {
        val current = _state.value
        val message = RepairRules.validateNote(current.noteText, notePhoto)
        if (message != null) {
            _state.value = current.copy(error = message)
            return
        }
        _state.value = current.copy(saving = true, error = null)
        scope.launch {
            try {
                val repair = repository.addNote(repairId, current.noteText, notePhoto)
                notePhoto = null
                _state.value = _state.value.copy(
                    saving = false,
                    repair = repair,
                    noteText = "",
                    hasNotePhoto = false,
                )
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(saving = false, error = error.userMessage())
            }
        }
    }
}

data class NewRepairState(
    val unitId: String = "",
    val description: String = "",
    val hasPhoto: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val createdId: String? = null,
)

class NewRepairModel(
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private var photo: ByteArray? = null
    private val _state = MutableStateFlow(NewRepairState())
    val state: StateFlow<NewRepairState> = _state.asStateFlow()

    fun current(): NewRepairState = _state.value
    fun watch(callback: (NewRepairState) -> Unit) = state.watch(callback)
    fun setUnitId(value: String) { _state.value = _state.value.copy(unitId = value, error = null) }
    fun setDescription(value: String) { _state.value = _state.value.copy(description = value, error = null) }

    fun setPhoto(bytes: ByteArray) {
        photo = bytes
        _state.value = _state.value.copy(hasPhoto = bytes.isNotEmpty(), error = null)
    }

    fun clearPhoto() {
        photo = null
        _state.value = _state.value.copy(hasPhoto = false)
    }

    fun submit() {
        val current = _state.value
        if (current.saving) return
        if (current.unitId.isBlank()) {
            _state.value = current.copy(error = "Choose a unit.")
            return
        }
        val message = RepairRules.validateOpening(current.description, photo)
        if (message != null) {
            _state.value = current.copy(error = message)
            return
        }
        val bytes = photo ?: return
        _state.value = current.copy(saving = true, error = null)
        scope.launch {
            try {
                val repair = repository.openRepair(current.unitId, current.description, bytes)
                _state.value = _state.value.copy(saving = false, createdId = repair.id)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(saving = false, error = error.userMessage())
            }
        }
    }
}

data class RentState(
    val month: String,
    val monthLabel: String,
    val loading: Boolean = false,
    val unpaidOnly: Boolean = false,
    val lines: List<RentLine> = emptyList(),
    val error: String? = null,
)

class RentModel(
    private val repository: LandlordRepository,
    private val today: Today,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val month = CalendarMonths.currentMonth(today.isoDate())
    private var all: List<RentLine> = emptyList()
    private val _state = MutableStateFlow(RentState(month = month, monthLabel = Format.monthLabel(month)))
    val state: StateFlow<RentState> = _state.asStateFlow()

    fun current(): RentState = _state.value
    fun watch(callback: (RentState) -> Unit) = state.watch(callback)

    fun setUnpaidOnly(value: Boolean) {
        _state.value = _state.value.copy(unpaidOnly = value)
        publish(loading = _state.value.loading)
    }

    fun refresh() {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                all = repository.listRent(month)
                publish(loading = false)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }

    private fun publish(loading: Boolean) {
        val occupied = RentRules.occupiedOnly(all)
        val visible = if (_state.value.unpaidOnly) RentRules.unpaid(occupied) else occupied
        _state.value = _state.value.copy(loading = loading, lines = visible)
    }
}

data class RecordRentState(
    val month: String,
    val monthLabel: String,
    val amount: String = "",
    val date: String,
    val method: String = "",
    val reference: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

class RecordRentModel(
    private val tenancyId: String,
    private val repository: LandlordRepository,
    month: String,
    todayIso: String,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(
        RecordRentState(month = month, monthLabel = Format.monthLabel(month), date = todayIso),
    )
    val state: StateFlow<RecordRentState> = _state.asStateFlow()

    fun current(): RecordRentState = _state.value
    fun watch(callback: (RecordRentState) -> Unit) = state.watch(callback)
    fun setAmount(value: String) { _state.value = _state.value.copy(amount = value, error = null) }
    fun setDate(value: String) { _state.value = _state.value.copy(date = value, error = null) }
    fun setMethod(value: String) { _state.value = _state.value.copy(method = value, error = null) }
    fun setReference(value: String) { _state.value = _state.value.copy(reference = value, error = null) }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val message = RentRules.validateReceipt(current.month, current.amount, current.date, current.method)
        if (message != null) {
            _state.value = current.copy(error = message)
            return
        }
        val receipt = NewReceipt(
            month = current.month,
            amountRupees = current.amount.trim().toLong(),
            date = current.date.trim(),
            method = current.method.trim(),
            reference = RentRules.referenceOrNull(current.reference),
        )
        _state.value = current.copy(saving = true, error = null)
        scope.launch {
            try {
                repository.recordReceipt(tenancyId, receipt)
                _state.value = _state.value.copy(saving = false, saved = true)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(saving = false, error = error.userMessage())
            }
        }
    }
}

data class UnitsState(
    val loading: Boolean = false,
    val units: List<RentalUnit> = emptyList(),
    val error: String? = null,
)

class UnitsModel(
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(UnitsState())
    val state: StateFlow<UnitsState> = _state.asStateFlow()

    fun current(): UnitsState = _state.value
    fun watch(callback: (UnitsState) -> Unit) = state.watch(callback)

    fun refresh() {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                val units = repository.listUnits()
                _state.value = _state.value.copy(loading = false, units = units)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }
}

data class UnitEditorState(
    val loading: Boolean = false,
    val draft: UnitDraft = UnitDraft(),
    val saving: Boolean = false,
    val error: String? = null,
    val savedId: String? = null,
)

class UnitEditorModel(
    private val unitId: String?,
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(UnitEditorState(loading = !unitId.isNullOrBlank()))
    val state: StateFlow<UnitEditorState> = _state.asStateFlow()

    fun current(): UnitEditorState = _state.value
    fun watch(callback: (UnitEditorState) -> Unit) = state.watch(callback)

    fun setLabel(value: String) = update { it.copy(label = value) }
    fun setOccupied(value: Boolean) = update { it.copy(occupied = value) }
    fun setTenantName(value: String) = update { it.copy(tenantName = value) }
    fun setTenantPhone(value: String) = update { it.copy(tenantPhone = value) }
    fun setMonthlyRent(value: String) = update { it.copy(monthlyRentRupees = value) }
    fun setDueDay(value: String) = update { it.copy(dueDay = value) }
    fun setLeaseEnd(value: String) = update { it.copy(leaseEndDate = value) }

    fun load() {
        val id = unitId ?: return
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                val record = repository.getUnit(id)
                _state.value = _state.value.copy(loading = false, draft = record.unit.toDraft())
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val message = UnitRules.validate(current.draft)
        if (message != null) {
            _state.value = current.copy(error = message)
            return
        }
        _state.value = current.copy(saving = true, error = null)
        scope.launch {
            try {
                val saved = repository.saveUnit(current.draft)
                _state.value = _state.value.copy(saving = false, savedId = saved.id)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(saving = false, error = error.userMessage())
            }
        }
    }

    private fun update(block: (UnitDraft) -> UnitDraft) {
        _state.value = _state.value.copy(draft = block(_state.value.draft), error = null)
    }
}

data class UnitDetailState(
    val loading: Boolean = false,
    val record: UnitRecord? = null,
    val error: String? = null,
)

class UnitDetailModel(
    private val unitId: String,
    private val repository: LandlordRepository,
    private val onUnauthorized: () -> Unit,
    dispatcher: CoroutineDispatcher,
) : Presenter(dispatcher) {
    private val _state = MutableStateFlow(UnitDetailState())
    val state: StateFlow<UnitDetailState> = _state.asStateFlow()

    fun current(): UnitDetailState = _state.value
    fun watch(callback: (UnitDetailState) -> Unit) = state.watch(callback)

    fun load() {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                val record = repository.getUnit(unitId)
                _state.value = _state.value.copy(loading = false, record = record)
            } catch (error: Throwable) {
                error.rethrowIfCancelled()
                if (error is UnauthorizedException) onUnauthorized()
                _state.value = _state.value.copy(loading = false, error = error.userMessage())
            }
        }
    }
}

private fun RentalUnit.toDraft(): UnitDraft {
    val tenancy = tenancy
    return UnitDraft(
        id = id,
        label = label,
        occupied = occupied,
        tenantName = tenancy?.tenantName.orEmpty(),
        tenantPhone = tenancy?.tenantPhone.orEmpty(),
        monthlyRentRupees = tenancy?.monthlyRentRupees?.toString().orEmpty(),
        dueDay = (tenancy?.dueDay ?: 1).toString(),
        leaseEndDate = tenancy?.leaseEndDate.orEmpty(),
    )
}
