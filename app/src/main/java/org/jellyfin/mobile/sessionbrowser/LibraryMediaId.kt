@file:UseSerializers(UUIDSerializer::class)

package org.jellyfin.mobile.sessionbrowser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import java.util.UUID

internal fun String.toLibraryItemId(): LibraryMediaId.Item? = try {
    Json.decodeFromString<LibraryMediaId>(this) as? LibraryMediaId.Item
} catch (_: IllegalArgumentException) {
    null
}

@Serializable
sealed interface LibraryMediaId {
    @Serializable
    @SerialName("item")
    data class Item(val itemId: UUID, val route: LibraryRoute) : LibraryMediaId

    @Serializable
    @SerialName("route")
    data class Route(val route: LibraryRoute) : LibraryMediaId
}
