package com.raag.music

import org.junit.Assert.*
import org.junit.Test

class CryptoTest {
    @Test fun encryptedLibraryRoundTripAndWrongPassword() {
        val salt=ByteArray(16){it.toByte()}
        val key=Crypto.derive("a long test password".toCharArray(),salt)
        val plain="Hindi · हिंदी · 日本語".toByteArray()
        val encrypted=Crypto.encrypt(key,plain)
        assertFalse(plain.contentEquals(encrypted))
        assertArrayEquals(plain,Crypto.decrypt(key,encrypted))
        try {Crypto.decrypt(Crypto.derive("incorrect password".toCharArray(),salt),encrypted);fail("Wrong password must fail")}
        catch(_:java.security.GeneralSecurityException) {}
    }
    @Test fun changedCiphertextIsRejected() {
        val key=Crypto.derive("another long password".toCharArray(),ByteArray(16))
        val encrypted=Crypto.encrypt(key,"A private library entry".toByteArray())
        encrypted[encrypted.lastIndex]=(encrypted.last().toInt() xor 1).toByte()
        try {Crypto.decrypt(key,encrypted);fail("Changed ciphertext must fail")}
        catch(_:java.security.GeneralSecurityException) {}
    }
    @Test fun playbackTimeFormatting() {
        assertEquals("0:00",timeLabel(-1))
        assertEquals("3:05",timeLabel(185000))
        assertEquals("60:00",timeLabel(3600000))
    }
}
