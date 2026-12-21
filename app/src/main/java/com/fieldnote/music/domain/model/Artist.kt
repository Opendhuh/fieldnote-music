package com.fieldnote.music.domain.model

import kotlinx.serialization.Serializable

/** The id belongs to the source. Empty means this is a text credit, never an inferred identity. */
@Serializable
data class Artist(
    val source: SourceType,
    val artistId: String,
    val name: String,
    val avatarUrl: String = "",
    val alias: String = "",
    val biography: String = "",
    val workCount: Int? = null
)
