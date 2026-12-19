package com.topgames.core

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal actual fun pinSalt() = ByteArray(16).also { SecureRandom().nextBytes(it) }

internal actual fun derivePin(pin: String, salt: ByteArray, rounds: Int): ByteArray {
    val spec = PBEKeySpec(pin.toCharArray(), salt, rounds, 256)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}
