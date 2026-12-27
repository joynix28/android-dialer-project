// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.telephony.PhoneNumberUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Sim

/** Number being dialled, with its cursor. */
@Stable
class KeypadState(open: Boolean, text: String = "") {
    var open by mutableStateOf(open)
    var value by mutableStateOf(TextFieldValue(text, TextRange(text.length)))
        private set

    /** Line forced by the user for this call; null leaves the choice to [io.github.joynix28.dialer.telecom.Placer]. */
    var line by mutableStateOf<Sim?>(null)
    /** Number of the SIM the call will use, shown on the call button when there are several. */
    var lineBadge by mutableStateOf<String?>(null)

    /** 0: docked under the list. 1: the whole screen. Follows the finger in between. */
    val rise = Animatable(0f)
    val full: Boolean get() = rise.targetValue > 0.5f

    suspend fun raise(up: Boolean) { rise.animateTo(if (up) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = 420f)) }

    val text: String get() = value.text
    val empty: Boolean get() = value.text.isEmpty()

    fun type(c: Char) {
        val s = value.selection
        put(value.text.replaceRange(s.min, s.max, c.toString()), s.min + 1)
    }

    fun erase() {
        val s = value.selection
        when {
            !s.collapsed -> put(value.text.removeRange(s.min, s.max), s.min)
            s.min > 0 -> put(value.text.removeRange(s.min - 1, s.min), s.min - 1)
        }
    }

    fun clear() { put("", 0); line = null }
    fun set(number: String) { val n = PhoneNumbers.dialable(number); put(n, n.length) }

    /** From the text field: cursor moves, cuts and pastes. Pasted text is cleaned first. */
    fun edit(v: TextFieldValue) {
        if (v.text == value.text) { value = v; return }
        val clean = PhoneNumbers.dialable(v.text)
        value = if (clean == v.text) v else TextFieldValue(clean, TextRange(clean.length))
    }

    private fun put(t: String, cursor: Int) {
        if (t.length > MAX) return
        value = TextFieldValue(t, TextRange(cursor.coerceIn(0, t.length)))
    }

    companion object {
        private const val MAX = 60
        val saver = listSaver<KeypadState, Any>(save = { listOf(it.open, it.text) }, restore = { KeypadState(it[0] as Boolean, it[1] as String) })
    }
}

@Composable
fun rememberKeypadState(open: Boolean): KeypadState = rememberSaveable(saver = KeypadState.saver) { KeypadState(open) }

/** Adds spaces for the eye only: the number underneath stays exactly what was typed. */
class NumberSpacing(private val iso: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val shown = format(raw)
        if (shown == raw) return TransformedText(text, OffsetMapping.Identity)
        // position of every raw character inside the spaced text
        val at = IntArray(raw.length + 1)
        var i = 0
        shown.forEachIndexed { pos, c -> if (i < raw.length && c == raw[i]) { at[i] = pos; i++ } }
        at[raw.length] = shown.length
        val map = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = at[offset.coerceIn(0, raw.length)]
            override fun transformedToOriginal(offset: Int): Int = at.indexOfFirst { it >= offset }.let { if (it < 0) raw.length else it }
        }
        return TransformedText(AnnotatedString(shown), map)
    }

    private fun format(raw: String): String {
        val own = PhoneNumbers.typed(raw, iso)
        if (own != raw || raw.length < 5 || PhoneNumbers.isServiceCode(raw)) return own
        val sys = PhoneNumberUtils.formatNumber(raw, iso.ifBlank { "US" }) ?: return raw
        return if (sys.filter { it in raw } == raw) sys else raw
    }

    override fun equals(other: Any?) = other is NumberSpacing && other.iso == iso
    override fun hashCode() = iso.hashCode()
}
