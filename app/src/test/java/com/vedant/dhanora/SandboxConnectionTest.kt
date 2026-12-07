package com.vedant.dhanora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SandboxConnectionTest {
    @Test
    fun acceptsAnOriginOrExistingApiBase() {
        assertEquals("https://sandbox.example/api/v1", billEndpoint(" https://sandbox.example/ "))
        assertEquals("https://sandbox.example/sub/api/v1", billEndpoint("https://sandbox.example/sub/api/v1/"))
    }

    @Test
    fun rejectsAddressFormsThatShouldNotReceiveAnOwnerToken() {
        listOf(
            "http://sandbox.example",
            "https://user@sandbox.example",
            "https://sandbox.example/path?another=server",
            "https://sandbox.example/#route",
        ).forEach { address ->
            assertThrows(IllegalArgumentException::class.java) { billEndpoint(address) }
        }
    }
}
