package ca.devmesh.seerrtv.model

import kotlinx.serialization.Serializable

@Serializable
data class CombinedCredits(
    val cast: List<CreditItem>,
    val crew: List<CreditItem>,
    val id: Int
)

@Serializable
data class CreditItem(
    val id: Int,
    val originalLanguage: String? = null,
    val overview: String? = null,
    val voteCount: Int? = null,
    val mediaType: String,
    val popularity: Double? = null,
    val creditId: String? = null,
    val backdropPath: String? = null,
    val voteAverage: Double? = null,
    val genreIds: List<Int>? = null,
    val posterPath: String? = null,
    val originalTitle: String? = null,
    val video: Boolean? = null,
    val title: String? = null,
    val adult: Boolean? = null,
    val releaseDate: String? = null,
    val character: String? = null,
    val episodeCount: Int? = null,
    val originCountry: List<String>? = null,
    val originalName: String? = null,
    val name: String? = null,
    val firstAirDate: String? = null,
    val department: String? = null,
    val job: String? = null,
    val mediaInfo: MediaInfo? = null
)

enum class CreditsSort { MOST_VOTED, NEWEST, OLDEST }

/**
 * The credits as a person page lists them: only [type] (null for all), one entry per title with its
 * roles joined. Most voted first is Seerr's own order. Titles without a date come last in both date orders.
 */
fun CombinedCredits.shownFor(type: MediaType?, sort: CreditsSort = CreditsSort.MOST_VOTED): CombinedCredits = copy(
    cast = cast.perTitle(type, sort).map { roles -> roles.first().copy(character = roles.joinRoles { it.character }) },
    crew = crew.perTitle(type, sort).map { roles -> roles.first().copy(job = roles.joinRoles { it.job }) }
)

private fun List<CreditItem>.perTitle(type: MediaType?, sort: CreditsSort): List<List<CreditItem>> =
    filter { type == null || it.mediaType.equals(type.name, ignoreCase = true) }
        .groupBy { it.mediaType to it.id } // a movie and a series can share an id
        .values
        .sortedWith(when (sort) {
            CreditsSort.MOST_VOTED -> compareByDescending { it.first().voteCount ?: 0 }
            CreditsSort.NEWEST -> compareBy(nullsLast(reverseOrder())) { it.first().date }
            CreditsSort.OLDEST -> compareBy(nullsLast()) { it.first().date }
        })

/** ISO dates, so text order is date order. */
private val CreditItem.date: String?
    get() = (if (mediaType.equals(MediaType.TV.name, ignoreCase = true)) firstAirDate else releaseDate)?.ifBlank { null }

private fun List<CreditItem>.joinRoles(role: (CreditItem) -> String?): String =
    mapNotNull(role).filter { it.isNotBlank() }.distinct().joinToString(", ")
