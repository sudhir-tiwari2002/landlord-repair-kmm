package app.landlordrepair.presentation

import app.landlordrepair.data.AppSettings
import app.landlordrepair.data.LandlordRepository
import app.landlordrepair.data.platformEngine
import app.landlordrepair.data.platformSettings
import app.landlordrepair.data.remote.KtorLandlordRepository
import app.landlordrepair.data.remote.createHttpClient
import app.landlordrepair.domain.KolkataToday
import app.landlordrepair.domain.Today
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class AppContainer(
    private val settings: AppSettings,
    private val repository: LandlordRepository,
    val today: Today,
    private val dispatcher: CoroutineDispatcher,
    private val defaultBaseUrl: String,
    private val http: HttpClient,
) {
    val session: SessionModel = SessionModel(settings, dispatcher)

    fun login(): LoginModel = LoginModel(
        repository = repository,
        settings = settings,
        defaultBaseUrl = defaultBaseUrl,
        onSignedIn = { name -> session.signedIn(name) },
        dispatcher = dispatcher,
    )

    fun repairs(): RepairsModel = RepairsModel(repository, ::expire, dispatcher)

    fun repairDetail(id: String): RepairDetailModel = RepairDetailModel(id, repository, ::expire, dispatcher)

    fun newRepair(): NewRepairModel = NewRepairModel(repository, ::expire, dispatcher)

    fun rent(): RentModel = RentModel(repository, today, ::expire, dispatcher)

    fun recordRent(tenancyId: String, month: String): RecordRentModel = RecordRentModel(
        tenancyId = tenancyId,
        repository = repository,
        month = month,
        todayIso = today.isoDate(),
        onUnauthorized = ::expire,
        dispatcher = dispatcher,
    )

    fun units(): UnitsModel = UnitsModel(repository, ::expire, dispatcher)

    fun unitEditor(id: String?): UnitEditorModel = UnitEditorModel(id, repository, ::expire, dispatcher)

    fun unitDetail(id: String): UnitDetailModel = UnitDetailModel(id, repository, ::expire, dispatcher)

    fun close() {
        session.close()
        http.close()
    }

    private fun expire() {
        session.signOut()
    }

    companion object {
        fun create(defaultBaseUrl: String): AppContainer {
            val settings = platformSettings()
            val http = createHttpClient(platformEngine())
            return AppContainer(
                settings = settings,
                repository = KtorLandlordRepository(defaultBaseUrl, settings, http),
                today = KolkataToday(),
                dispatcher = Dispatchers.Main,
                defaultBaseUrl = defaultBaseUrl,
                http = http,
            )
        }
    }
}
