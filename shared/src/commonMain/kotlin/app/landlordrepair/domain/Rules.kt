package app.landlordrepair.domain

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

object RepairRules {
    const val MAX_PHOTO_BYTES: Int = 8 * 1024 * 1024

    fun statuses(): List<RepairStatus> = RepairStatus.entries

    fun validateOpening(description: String, photo: ByteArray?): String? {
        if (description.trim().isEmpty()) return "Describe the problem in a sentence."
        if (photo == null || photo.isEmpty()) return "Add one photo."
        if (photo.size > MAX_PHOTO_BYTES) return "Use a smaller photo."
        return null
    }

    fun validateNote(text: String, photo: ByteArray?): String? {
        if (text.trim().isEmpty()) return "Write a note."
        if (photo != null && photo.size > MAX_PHOTO_BYTES) return "Use a smaller photo."
        return null
    }

    fun openWork(repairs: List<RepairSummary>): List<RepairSummary> =
        repairs.filter { it.status == RepairStatus.OPEN || it.status == RepairStatus.IN_PROGRESS }
}

object RentRules {
    fun isUnpaid(due: Long, received: Long): Boolean = received < due

    fun unpaid(lines: List<RentLine>): List<RentLine> = lines.filter { it.unpaid }

    fun occupiedOnly(lines: List<RentLine>): List<RentLine> = lines.filter { it.occupied }

    fun referenceOrNull(raw: String): String? = raw.trim().ifEmpty { null }

    fun validateReceipt(month: String, amountRaw: String, date: String, method: String): String? {
        val amount = amountRaw.trim().toLongOrNull()
        if (amount == null || amount <= 0L) return "Enter the amount received, in rupees."
        val parsedDate = parseDate(date) ?: return "Enter the date it arrived."
        if (CalendarMonths.fromIsoDate(parsedDate.toString()) != month) {
            return "The date should fall in this calendar month."
        }
        if (method.trim().isEmpty()) {
            return "Enter how it arrived, such as UPI, bank, cash, or other."
        }
        return null
    }

    fun addEntry(line: RentLine, entry: RentEntry): RentLine {
        check(entry.date.startsWith(line.month)) { "A receipt stays on its calendar month." }
        return line.copy(entries = line.entries + entry)
    }

    private fun parseDate(raw: String): LocalDate? = try {
        LocalDate.parse(raw.trim())
    } catch (_: IllegalArgumentException) {
        null
    }
}

object UnitRules {
    fun validate(draft: UnitDraft): String? {
        if (draft.label.trim().isEmpty()) {
            return "Enter a unit label, such as B-204, Andheri."
        }
        validateLeaseEnd(draft.leaseEndDate)?.let { return it }
        if (!draft.occupied) return null
        if (draft.tenantName.trim().isEmpty() || draft.tenantPhone.trim().isEmpty()) {
            return "Enter the tenant's name and phone."
        }
        val rent = draft.monthlyRentRupees.trim().toLongOrNull()
        if (rent == null || rent <= 0L) return "Enter the monthly rent in rupees."
        return validateDueDay(draft.dueDay)
    }

    fun dueDay(raw: String): Int {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 1
        return trimmed.toInt()
    }

    fun validateDueDay(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val day = trimmed.toIntOrNull()
        if (day == null || day !in 1..31) {
            return "Due day is a day of the month, from 1 to 31."
        }
        return null
    }

    fun leaseEndOrNull(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        LocalDate.parse(trimmed)
        return trimmed
    }

    fun validateLeaseEnd(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed)
            null
        } catch (_: IllegalArgumentException) {
            "Enter the lease end as a date, or leave it empty."
        }
    }
}

object CalendarMonths {
    fun fromIsoDate(isoDate: String): String {
        val date = isoDate.trim().take(10)
        require(date.length == 10 && date[4] == '-' && date[7] == '-') { isoDate }
        return date.take(7)
    }

    fun currentMonth(todayIso: String): String = fromIsoDate(todayIso)
}

fun interface Today {
    fun isoDate(): String
}

class KolkataToday : Today {
    override fun isoDate(): String =
        kotlinx.datetime.Clock.System.now()
            .toLocalDateTime(TimeZone.of("Asia/Kolkata"))
            .date
            .toString()
}

object ApiConfig {
    fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    fun validateBaseUrl(raw: String): String? {
        val normalized = normalizeBaseUrl(raw)
        if (normalized.isEmpty()) return "Enter the API base URL."
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            return "The API base URL should start with http:// or https://."
        }
        if (' ' in normalized) return "The API base URL should not contain spaces."
        return null
    }
}

object PhotoFiles {
    fun contentType(bytes: ByteArray): String {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        return "image/jpeg"
    }

    fun filename(bytes: ByteArray): String =
        if (contentType(bytes) == "image/png") "photo.png" else "photo.jpg"
}

fun resolvePhotoUrl(baseUrl: String, raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    val path = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    return ApiConfig.normalizeBaseUrl(baseUrl) + path
}

object Format {
    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    fun rupees(amount: Long): String {
        if (amount < 0L) return "−${rupees(-amount)}"
        return "₹${groupIndianDigits(amount.toString())}"
    }

    fun longDate(isoDate: String): String = runCatching {
        val date = LocalDate.parse(isoDate.trim().take(10))
        "${date.dayOfMonth} ${monthNames[date.monthNumber - 1]} ${date.year}"
    }.getOrDefault(isoDate)

    fun monthLabel(isoMonth: String): String = runCatching {
        val parts = isoMonth.split("-")
        val month = parts[1].toInt()
        "${monthNames[month - 1]} ${parts[0]}"
    }.getOrDefault(isoMonth)

    fun whenText(isoInstant: String): String = runCatching {
        val local = Instant.parse(isoInstant).toLocalDateTime(TimeZone.of("Asia/Kolkata"))
        val hour24 = local.hour
        val suffix = if (hour24 < 12) "am" else "pm"
        val hour12 = when (val hour = hour24 % 12) {
            0 -> 12
            else -> hour
        }
        val minute = local.minute.toString().padStart(2, '0')
        "${longDate(local.date.toString())}, $hour12:$minute $suffix"
    }.getOrDefault(isoInstant)

    fun outstanding(due: Long, received: Long): Long = (due - received).coerceAtLeast(0L)

    fun rentPosition(due: Long, received: Long): String = when {
        received == 0L -> "Nothing recorded yet"
        received < due -> "${rupees(outstanding(due, received))} still outstanding"
        received == due -> "Received in full"
        else -> "Received ${rupees(received)} this month"
    }

    fun receiptLine(entry: RentEntry): String {
        val reference = entry.reference?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        return "${rupees(entry.amountRupees)} · ${longDate(entry.date)} · ${entry.method}$reference"
    }

    fun statusLine(change: StatusChange): String =
        "${change.status.label()} · ${change.authorName} · ${whenText(change.atIso)}"

    fun noteByline(note: RepairNote): String =
        "${note.authorRole.label()} · ${note.authorName} · ${whenText(note.atIso)}"

    fun isoDateFromEpochMillis(millis: Long): String =
        Instant.fromEpochMilliseconds(millis)
            .toLocalDateTime(TimeZone.UTC)
            .date
            .toString()
}

private fun groupIndianDigits(digits: String): String {
    if (digits.length <= 3) return digits
    val tail = digits.takeLast(3)
    var head = digits.dropLast(3)
    val groups = ArrayList<String>()
    while (head.isNotEmpty()) {
        val take = minOf(2, head.length)
        groups.add(head.takeLast(take))
        head = head.dropLast(take)
    }
    groups.reverse()
    return groups.joinToString(",") + "," + tail
}
