package app.landlordrepair.data.remote

import app.landlordrepair.data.ApiException
import app.landlordrepair.data.AppSettings
import app.landlordrepair.data.LandlordRepository
import app.landlordrepair.data.UnauthorizedException
import app.landlordrepair.domain.ApiConfig
import app.landlordrepair.domain.Landlord
import app.landlordrepair.domain.NewReceipt
import app.landlordrepair.domain.PhotoFiles
import app.landlordrepair.domain.RentLine
import app.landlordrepair.domain.RepairDetail
import app.landlordrepair.domain.RepairStatus
import app.landlordrepair.domain.RepairSummary
import app.landlordrepair.domain.RentalUnit
import app.landlordrepair.domain.UnitDraft
import app.landlordrepair.domain.UnitRecord
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

fun createHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(HttpTimeout) {
        requestTimeoutMillis = 60_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 60_000
    }
    expectSuccess = false
}

class KtorLandlordRepository(
    private val defaultBaseUrl: String,
    private val settings: AppSettings,
    private val http: HttpClient,
) : LandlordRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = true
        encodeDefaults = true
    }

    override suspend fun login(phone: String, password: String): Landlord {
        val (status, text) = call(HttpMethod.Post, ApiPaths.LOGIN, authorized = false) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LoginRequest(phone.trim(), password)))
        }
        val parsed = decode<LoginResponse>(status, text)
        settings.setSession(parsed.token, parsed.landlord.name)
        return parsed.landlord.toDomain()
    }

    override suspend fun listUnits(): List<RentalUnit> {
        val (status, text) = call(HttpMethod.Get, ApiPaths.UNITS)
        return decode<UnitsResponse>(status, text).units.map { it.toDomain() }
    }

    override suspend fun getUnit(id: String): UnitRecord {
        val (status, text) = call(HttpMethod.Get, ApiPaths.unit(id))
        return decode<UnitRecordResponse>(status, text).toDomain(baseUrl())
    }

    override suspend fun saveUnit(draft: UnitDraft): RentalUnit {
        val creating = draft.id.isNullOrBlank()
        val (status, text) = call(
            method = if (creating) HttpMethod.Post else HttpMethod.Patch,
            path = if (creating) ApiPaths.UNITS else ApiPaths.unit(draft.id),
        ) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(draft.toRequestBody()))
        }
        return decode<UnitDto>(status, text).toDomain()
    }

    override suspend fun listRepairs(): List<RepairSummary> {
        val (status, text) = call(HttpMethod.Get, ApiPaths.REPAIRS)
        return decode<RepairsResponse>(status, text).repairs.map { it.toDomain(baseUrl()) }
    }

    override suspend fun getRepair(id: String): RepairDetail {
        val (status, text) = call(HttpMethod.Get, ApiPaths.repair(id))
        return decode<RepairDetailDto>(status, text).toDomain(baseUrl())
    }

    override suspend fun openRepair(unitId: String, description: String, photo: ByteArray): RepairDetail {
        val (status, text) = call(HttpMethod.Post, ApiPaths.REPAIRS) {
            setBody(photoForm(photo) {
                append("unitId", unitId)
                append("description", description.trim())
            })
        }
        return decode<RepairDetailDto>(status, text).toDomain(baseUrl())
    }

    override suspend fun setStatus(repairId: String, status: RepairStatus): RepairDetail {
        val (httpStatus, text) = call(HttpMethod.Post, ApiPaths.repairStatus(repairId)) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StatusBody(status.wire())))
        }
        return decode<RepairDetailDto>(httpStatus, text).toDomain(baseUrl())
    }

    override suspend fun addNote(repairId: String, text: String, photo: ByteArray?): RepairDetail {
        val (status, body) = call(HttpMethod.Post, ApiPaths.repairNotes(repairId)) {
            setBody(photoForm(photo) { append("text", text.trim()) })
        }
        return decode<RepairDetailDto>(status, body).toDomain(baseUrl())
    }

    override suspend fun listRent(month: String): List<RentLine> {
        val (status, text) = call(HttpMethod.Get, ApiPaths.RENT) {
            parameter("month", month)
        }
        return decode<RentResponse>(status, text).lines.map { it.toDomain() }
    }

    override suspend fun recordReceipt(tenancyId: String, receipt: NewReceipt): RentLine {
        val (status, text) = call(HttpMethod.Post, ApiPaths.rentEntries(tenancyId)) {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    NewReceiptDto(
                        month = receipt.month,
                        amountRupees = receipt.amountRupees,
                        date = receipt.date,
                        method = receipt.method,
                        reference = receipt.reference,
                    ),
                ),
            )
        }
        return decode<RentLineDto>(status, text).toDomain()
    }

    private fun baseUrl(): String = ApiConfig.normalizeBaseUrl(settings.apiBaseUrl() ?: defaultBaseUrl)

    private fun url(path: String): String = baseUrl() + "/" + path.trimStart('/')

    private suspend fun call(
        method: HttpMethod,
        path: String,
        authorized: Boolean = true,
        block: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): Pair<HttpStatusCode, String> {
        val response = http.request(url(path)) {
            this.method = method
            accept(ContentType.Application.Json)
            if (authorized) bearer()
            block()
        }
        return response.status to response.bodyAsText()
    }

    private fun io.ktor.client.request.HttpRequestBuilder.bearer() {
        val token = settings.token()
        if (!token.isNullOrBlank()) {
            header(HttpHeaders.Authorization, "Bearer $token")
        }
    }

    private fun photoForm(
        photo: ByteArray?,
        extra: io.ktor.client.request.forms.FormBuilder.() -> Unit,
    ): MultiPartFormDataContent = MultiPartFormDataContent(
        formData {
            extra()
            if (photo != null && photo.isNotEmpty()) {
                append(
                    "photo",
                    photo,
                    Headers.build {
                        append(HttpHeaders.ContentType, PhotoFiles.contentType(photo))
                        append(HttpHeaders.ContentDisposition, "filename=\"${PhotoFiles.filename(photo)}\"")
                    },
                )
            }
        },
    )

    private inline fun <reified T> decode(status: HttpStatusCode, text: String): T {
        if (status.value !in 200..299) throw errorFor(status, text)
        return json.decodeFromString(text)
    }

    private fun errorFor(status: HttpStatusCode, text: String): Exception {
        val message = runCatching { json.decodeFromString<ErrorDto>(text).message }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (status == HttpStatusCode.Unauthorized) {
            val hadToken = !settings.token().isNullOrBlank()
            if (hadToken) settings.clearSession()
            return UnauthorizedException(
                message ?: if (hadToken) "Sign in again." else "That phone or password was not accepted.",
            )
        }
        return ApiException(message ?: "The API returned ${status.value}.")
    }
}
