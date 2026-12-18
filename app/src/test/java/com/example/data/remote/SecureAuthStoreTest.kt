package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SecureAuthStoreTest {

    @Test
    fun normalizeApiBaseUrl_acceptsHttpsAndAppendsApiSuffix() {
        assertEquals(
            "https://fintrack.example.com/api/",
            SecureAuthStore.normalizeApiBaseUrl("https://fintrack.example.com")
        )
        assertEquals(
            "https://fintrack.example.com/api/",
            SecureAuthStore.normalizeApiBaseUrl("  https://fintrack.example.com/  ")
        )
        assertEquals(
            "https://fintrack.example.com/api/",
            SecureAuthStore.normalizeApiBaseUrl("https://fintrack.example.com/api")
        )
        assertEquals(
            "https://fintrack.example.com/api/",
            SecureAuthStore.normalizeApiBaseUrl("https://fintrack.example.com/api/")
        )
    }

    @Test
    fun normalizeApiBaseUrl_rejectsHttpAndInvalidHosts() {
        assertNull(SecureAuthStore.normalizeApiBaseUrl("http://fintrack.example.com/api"))
        assertNull(SecureAuthStore.normalizeApiBaseUrl(""))
        assertNull(SecureAuthStore.normalizeApiBaseUrl("   "))
        assertNull(SecureAuthStore.normalizeApiBaseUrl(null))
        assertNull(SecureAuthStore.normalizeApiBaseUrl("https://localhost/api"))
        assertNull(SecureAuthStore.normalizeApiBaseUrl("https:///api"))
        assertNull(SecureAuthStore.normalizeApiBaseUrl("fintrack.example.com"))
    }
}
