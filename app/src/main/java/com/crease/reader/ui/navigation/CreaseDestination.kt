package com.crease.reader.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation destinations for Crease.
 */
sealed interface CreaseDestination {
    @Serializable
    data object Bookshelf : CreaseDestination

    @Serializable
    data class Reader(val bookId: String) : CreaseDestination

    @Serializable
    data object Settings : CreaseDestination

    @Serializable
    data object Guide : CreaseDestination
}
