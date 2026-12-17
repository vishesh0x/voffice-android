package `in`.visheshraghuvanshi.voffice.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class SignIdentityStoreTest {
    @Test fun passwordBoxRoundTripsAndRejectsWrongPassword() {
        val key = ByteArray(64) { it.toByte() }
        val blob = PasswordBox.encrypt(key, "correct horse battery staple")
        assertFalse(blob.contentEquals(key))
        assertArrayEquals(key, PasswordBox.decrypt(blob, "correct horse battery staple"))
        assertThrows(Exception::class.java) { PasswordBox.decrypt(blob, "wrong") }
        // Two encryptions of the same key differ (random salt and IV).
        assertFalse(blob.contentEquals(PasswordBox.encrypt(key, "correct horse battery staple")))
    }
}
