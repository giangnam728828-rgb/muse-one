package com.giangnam728828.museone.domain.result

/**
 * 领域层统一结果类型，避免业务契约向外泄漏平台异常。
 */
sealed interface DomainResult<out T> {
    data class Success<T>(val value: T) : DomainResult<T>
    data class Failure(val error: DomainError) : DomainResult<Nothing>
}

inline fun <T, R> DomainResult<T>.map(transform: (T) -> R): DomainResult<R> = when (this) {
    is DomainResult.Success -> DomainResult.Success(transform(value))
    is DomainResult.Failure -> this
}

inline fun <T> DomainResult<T>.onSuccess(action: (T) -> Unit): DomainResult<T> {
    if (this is DomainResult.Success) action(value)
    return this
}

inline fun <T> DomainResult<T>.onFailure(action: (DomainError) -> Unit): DomainResult<T> {
    if (this is DomainResult.Failure) action(error)
    return this
}

sealed interface DomainError {
    val message: String

    data class InvalidInput(override val message: String) : DomainError
    data class NotFound(override val message: String) : DomainError
    data class Unauthorized(override val message: String = "Unauthorized") : DomainError
    data class Unavailable(
        override val message: String = "Service unavailable",
        val cause: Throwable? = null,
    ) : DomainError

    data class Unknown(
        override val message: String = "Unknown error",
        val cause: Throwable? = null,
    ) : DomainError
}
