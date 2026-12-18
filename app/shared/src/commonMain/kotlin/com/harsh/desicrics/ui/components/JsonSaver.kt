package com.harsh.desicrics.ui.components

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Keeps a `@Serializable` value across rotation and process death as a JSON string, for
 * `rememberSaveable(stateSaver = jsonSaver(...))` where the value isn't something a Bundle holds.
 */
fun <T> jsonSaver(serializer: KSerializer<T>): Saver<T, String> = Saver(
    save = { Json.encodeToString(serializer, it) },
    restore = { Json.decodeFromString(serializer, it) },
)
