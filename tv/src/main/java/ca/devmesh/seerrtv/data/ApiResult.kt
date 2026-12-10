package ca.devmesh.seerrtv.data

import ca.devmesh.seerrtv.R

sealed class ApiResult<out T> {
    data class Success<out T>(
        val data: T,
        val paginationInfo: PaginationInfo? = null
    ) : ApiResult<T>()
    data class Error(
        val exception: Exception, 
        val statusCode: Int? = null
    ) : ApiResult<Nothing>()
    // An object, not a class: a new instance per use never compared equal, so every
    // recomposition that built one restarted effects keyed on it (e.g. CarouselSection's
    // LaunchedEffect(apiResult), which triggers load-more).
    data object Loading : ApiResult<Nothing>()
}

data class PaginationInfo(
    val currentPage: Int,
    val totalPages: Int,
    val totalResults: Int,
    val hasMorePages: Boolean = currentPage < totalPages,
    val isPaginated: Boolean = true
)

internal data class MutablePaginationInfo(
    var currentPage: Int = 1,
    var totalPages: Int = 1,
    var totalResults: Int = 0,
    var hasMorePages: Boolean = currentPage < totalPages,
    var isPaginated: Boolean = true
) {
    internal fun toImmutable() = PaginationInfo(
        currentPage = currentPage,
        totalPages = totalPages,
        totalResults = totalResults,
        hasMorePages = hasMorePages,
        isPaginated = isPaginated
    )
}

internal fun <T, R> ApiResult<T>.mapData(transform: (T) -> R): ApiResult<R> {
    return when (this) {
        is ApiResult.Success -> ApiResult.Success(
            data = transform(data),
            paginationInfo = paginationInfo
        )
        is ApiResult.Error -> this
        is ApiResult.Loading -> this
    }
}
