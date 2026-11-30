package com.watchwhatwhere.app.data

import kotlinx.serialization.json.Json

/** The same Json settings as NetworkModule.provideJson(). */
val testJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    explicitNulls = false
}
