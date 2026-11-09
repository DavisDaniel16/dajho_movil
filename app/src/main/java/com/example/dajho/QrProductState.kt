package com.example.dajho

/**
 * The only value encoded by a product QR. It is never interpreted as a URL or
 * as a command; the active business is supplied by the authenticated session.
 */
data class QrPayload private constructor(val sku: String) {
    companion object {
        const val MAX_LENGTH = 128

        fun parse(raw: String): QrPayloadParseResult {
            if (raw.isEmpty() || raw.isBlank()) {
                return QrPayloadParseResult.Invalid(QrPayloadError.EMPTY)
            }
            if (raw != raw.trim() || raw.any(Char::isISOControl)) {
                return QrPayloadParseResult.Invalid(QrPayloadError.INVALID_WHITESPACE)
            }
            if (raw.length > MAX_LENGTH) {
                return QrPayloadParseResult.Invalid(QrPayloadError.TOO_LONG)
            }
            if (raw.startsWith("{") || raw.startsWith("[") || raw.contains("://")) {
                return QrPayloadParseResult.Invalid(QrPayloadError.UNSUPPORTED_CONTENT)
            }
            return QrPayloadParseResult.Valid(QrPayload(raw))
        }
    }
}

enum class QrPayloadError {
    EMPTY,
    INVALID_WHITESPACE,
    TOO_LONG,
    UNSUPPORTED_CONTENT
}

sealed interface QrPayloadParseResult {
    data class Valid(val payload: QrPayload) : QrPayloadParseResult
    data class Invalid(val error: QrPayloadError) : QrPayloadParseResult
}

enum class ProductDataSource {
    NETWORK,
    LOCAL_CACHE
}

sealed interface QrProductState {
    data object SearchingQr : QrProductState
    data class LookingUpProduct(
        val payload: QrPayload,
        val requestId: Long
    ) : QrProductState
    data class ProductVisible(
        val payload: QrPayload,
        val source: ProductDataSource,
        val observedAtEpochMillis: Long?
    ) : QrProductState
    data class UnknownProduct(val payload: QrPayload) : QrProductState
    data object TrackingLost : QrProductState
    data object PermissionRequired : QrProductState
    data class Error(val error: QrPayloadError) : QrProductState
}

data class QrLookupRequest(
    val payload: QrPayload,
    val requestId: Long
)

class QrProductStateMachine {
    var state: QrProductState = QrProductState.SearchingQr
        private set

    private var nextRequestId = 0L

    fun onDetection(raw: String): QrLookupRequest? {
        val payload = when (val result = QrPayload.parse(raw)) {
            is QrPayloadParseResult.Valid -> result.payload
            is QrPayloadParseResult.Invalid -> {
                state = QrProductState.Error(result.error)
                return null
            }
        }
        val request = QrLookupRequest(payload, ++nextRequestId)
        state = QrProductState.LookingUpProduct(request.payload, request.requestId)
        return request
    }

    fun onProductFound(
        requestId: Long,
        source: ProductDataSource,
        observedAtEpochMillis: Long?
    ) {
        val current = state as? QrProductState.LookingUpProduct ?: return
        if (current.requestId != requestId) return
        state = QrProductState.ProductVisible(current.payload, source, observedAtEpochMillis)
    }

    fun onProductNotFound(requestId: Long) {
        val current = state as? QrProductState.LookingUpProduct ?: return
        if (current.requestId == requestId) {
            state = QrProductState.UnknownProduct(current.payload)
        }
    }

    fun onPermissionRequired() {
        state = QrProductState.PermissionRequired
    }

    fun resumeSearching() {
        state = QrProductState.SearchingQr
    }

    fun onTrackingLost() {
        if (state is QrProductState.ProductVisible || state is QrProductState.LookingUpProduct) {
            state = QrProductState.TrackingLost
        }
    }
}
