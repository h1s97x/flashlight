package com.zenkit.flashlight.data

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}
