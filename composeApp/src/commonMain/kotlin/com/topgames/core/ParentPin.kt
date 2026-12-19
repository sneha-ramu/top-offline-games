package com.topgames.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// For the local family gate only. No digits are written to the config or to a save slot.
internal expect fun pinSalt(): ByteArray
internal expect fun derivePin(pin: String, salt: ByteArray, rounds: Int): ByteArray

internal object ParentPin {
    private const val rounds = 210_000
    fun valid(value: String) = value.length in 4..8 && value.all { it in '0'..'9' }

    private fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    suspend fun encode(pin: String): String = withContext(Dispatchers.Default) {
        require(valid(pin))
        val salt = pinSalt()
        "v1." + salt.hex() + "." + derivePin(pin, salt, rounds).hex()
    }

    suspend fun matches(pin: String, encoded: String): Boolean = withContext(Dispatchers.Default) {
        val parts = encoded.split('.')
        if (!valid(pin) || parts.size != 3 || parts[0] != "v1" || parts[1].length != 32 || parts[2].length != 64) return@withContext false
        val salt = ByteArray(16) { i -> parts[1].substring(2 * i, 2 * i + 2).toIntOrNull(16)?.toByte() ?: return@withContext false }
        val actual = derivePin(pin, salt, rounds).hex()
        var difference = 0
        for (i in actual.indices) difference = difference or (actual[i].code xor parts[2][i].code)
        difference == 0
    }
}
