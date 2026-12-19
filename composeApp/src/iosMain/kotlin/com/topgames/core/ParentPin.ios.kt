@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.topgames.core

import kotlinx.cinterop.*
import platform.CommonCrypto.*
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault

internal actual fun pinSalt() = ByteArray(16).also { salt ->
    salt.usePinned { check(SecRandomCopyBytes(kSecRandomDefault, 16uL, it.addressOf(0)) == 0) }
}

internal actual fun derivePin(pin: String, salt: ByteArray, rounds: Int) = ByteArray(32).also { out ->
    salt.usePinned { input ->
        out.usePinned { result ->
            check(CCKeyDerivationPBKDF(kCCPBKDF2, pin, pin.length.toULong(), input.addressOf(0).reinterpret(),
                salt.size.toULong(), kCCPRFHmacAlgSHA256, rounds.toUInt(), result.addressOf(0).reinterpret(), out.size.toULong()) == 0)
        }
    }
}
