package app.landlordrepair.presentation

import app.landlordrepair.data.ApiException
import app.landlordrepair.data.UnauthorizedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

abstract class Presenter(dispatcher: CoroutineDispatcher) {
    protected val scope = CoroutineScope(SupervisorJob() + dispatcher)

    fun close() {
        scope.cancel()
    }

    protected fun <T> StateFlow<T>.watch(callback: (T) -> Unit): CloseableSubscription {
        val job = scope.launch { collect { callback(it) } }
        return CloseableSubscription { job.cancel() }
    }
}

class CloseableSubscription(private val onClose: () -> Unit) {
    fun close() = onClose()
}

internal fun Throwable.userMessage(): String = when (this) {
    is UnauthorizedException -> message ?: "Sign in again."
    is ApiException -> message ?: "The API returned an error."
    else -> "The API could not be reached. Check the base URL."
}

internal inline fun Throwable.rethrowIfCancelled() {
    if (this is CancellationException) throw this
}

private fun CoroutineScope.cancel() {
    coroutineContext[Job]?.cancel()
}
