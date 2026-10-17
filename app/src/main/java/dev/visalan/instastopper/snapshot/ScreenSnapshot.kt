package dev.visalan.instastopper.snapshot

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SnapshotNode(
    val viewId: String? = null,
    val className: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val isSelected: Boolean = false,
    val isVisibleToUser: Boolean = true,
    val children: List<SnapshotNode> = emptyList(),
)

@Serializable
data class ScreenSnapshot(
    val packageName: String? = null,
    val root: SnapshotNode,
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json {
            prettyPrint = true
            encodeDefaults = true
        }

        fun fromJson(text: String): ScreenSnapshot = json.decodeFromString(serializer(), text)
    }
}
