package com.example.gemini.data.agent.octomind

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small, flat settings for the Octomind agent. The binary and models live on the bridge, not here. */
class OctomindPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _model = MutableStateFlow(prefs.getString(KEY_MODEL, "").orEmpty())
    /** `provider:model` override sent with `--model`; empty means Octomind's own `auto` selection. */
    val model: StateFlow<String> = _model.asStateFlow()

    fun setModel(id: String) {
        val next = id.trim()
        prefs.edit().putString(KEY_MODEL, next).apply()
        _model.value = next
    }

    companion object {
        private const val PREFS = "octomind_prefs"
        private const val KEY_MODEL = "model"
    }
}
