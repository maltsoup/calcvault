package io.github.maltsoup.calcvault.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VaultCryptoTest {

    private val salt = ByteArray(16) { (it * 7 + 3).toByte() }

    @Test
    fun deriveKekReturnsUsableKeyBytes() {
        val kek = VaultCrypto.deriveKek("1234", salt, 1_000)
        assertTrue("derived key is all zeros", kek.any { it != 0.toByte() })
        assertTrue("derived key is too short", kek.size >= 32)
        VaultCrypto.wipe(kek)
    }

    @Test
    fun deriveKekIsDeterministicButPinDependent() {
        val a = VaultCrypto.deriveKek("1234", salt, 1_000)
        val b = VaultCrypto.deriveKek("1234", salt, 1_000)
        val otherPin = VaultCrypto.deriveKek("1235", salt, 1_000)
        val otherSalt = VaultCrypto.deriveKek("1234", ByteArray(16), 1_000)
        try {
            assertArrayEquals(a, b)
            assertNotEquals(a.toList(), otherPin.toList())
            assertNotEquals(a.toList(), otherSalt.toList())
        } finally {
            VaultCrypto.wipe(a)
            VaultCrypto.wipe(b)
            VaultCrypto.wipe(otherPin)
            VaultCrypto.wipe(otherSalt)
        }
    }

    @Test
    fun wrongPinDerivedKekCannotDecryptWrappedMasterKey() {
        val master = ByteArray(32) { (it + 1).toByte() }
        val rightKek = VaultCrypto.deriveKek("1234", salt, 1_000)
        val wrongKek = VaultCrypto.deriveKek("1235", salt, 1_000)
        try {
            val wrapped = VaultCrypto.encryptBytes(master, rightKek)
            assertArrayEquals(master, VaultCrypto.decryptBytes(wrapped, rightKek))
            try {
                VaultCrypto.decryptBytes(wrapped, wrongKek)
                fail("wrong PIN key must not decrypt the wrapped master key")
            } catch (expected: Exception) {
                // AEADBadTagException (or a provider-specific authentication failure).
            }
        } finally {
            VaultCrypto.wipe(rightKek)
            VaultCrypto.wipe(wrongKek)
        }
    }

    @Test
    fun blobRoundTripAndTamperDetection() {
        val key = ByteArray(32) { (it * 3).toByte() }
        val plain = ByteArray(200_000) { (it % 251).toByte() }
        try {
            val blob = VaultCrypto.encryptBytes(plain, key)
            assertArrayEquals(plain, VaultCrypto.decryptBytes(blob, key))

            val tampered = blob.copyOf()
            tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 1).toByte()
            try {
                VaultCrypto.decryptBytes(tampered, key)
                fail("tampered blob must fail authentication")
            } catch (expected: Exception) {
                // AEADBadTagException expected.
            }
        } finally {
            VaultCrypto.wipe(key)
        }
    }

    @Test
    fun pinRules() {
        assertTrue(VaultCrypto.isValidPin("1221"))
        assertTrue(VaultCrypto.isValidPin("12345678"))
        assertFalse(VaultCrypto.isValidPin("123"))
        assertFalse(VaultCrypto.isValidPin("123456789"))
        assertFalse(VaultCrypto.isValidPin("0123"))
        assertFalse(VaultCrypto.isValidPin("12a4"))
    }
}
