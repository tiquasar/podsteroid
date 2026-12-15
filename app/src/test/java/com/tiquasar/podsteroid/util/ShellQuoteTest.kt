/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 */
package com.tiquasar.podsteroid.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ShellQuoteTest {

    @Test
    fun `quotes strings with spaces`() {
        assertEquals("'my nginx'", ShellQuote.quote("my nginx"))
    }

    @Test
    fun `leaves simple names unquoted`() {
        assertEquals("my-nginx", ShellQuote.quote("my-nginx"))
    }

    @Test
    fun `escapes embedded single quotes`() {
        assertEquals("'it'\\''s'", ShellQuote.quote("it's"))
    }

    @Test
    fun `empty string becomes empty single quotes`() {
        assertEquals("''", ShellQuote.quote(""))
    }

    @Test
    fun `quotes shell metacharacters that could break out of the argument`() {
        assertEquals("'a;b'", ShellQuote.quote("a;b"))
        assertEquals("'a|b'", ShellQuote.quote("a|b"))
        assertEquals("'a&&b'", ShellQuote.quote("a&&b"))
        assertEquals("'a>b'", ShellQuote.quote("a>b"))
        assertEquals("'*'", ShellQuote.quote("*"))
        assertEquals("'a`id`'", ShellQuote.quote("a`id`"))
    }

    @Test
    fun `leaves image-style refs with punctuation unquoted`() {
        assertEquals("docker.io/library/nginx:latest", ShellQuote.quote("docker.io/library/nginx:latest"))
        assertEquals("my_container.v2", ShellQuote.quote("my_container.v2"))
    }
}
