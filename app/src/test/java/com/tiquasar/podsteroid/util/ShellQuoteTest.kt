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
    fun `quotes glob metacharacters`() {
        assertEquals("'nginx*'", ShellQuote.quote("nginx*"))
        assertEquals("'a?b[c]'", ShellQuote.quote("a?b[c]"))
    }

    @Test
    fun `quotes shell control operators and redirections`() {
        assertEquals("'a;b|c&d'", ShellQuote.quote("a;b|c&d"))
        assertEquals("'>out<in'", ShellQuote.quote(">out<in"))
    }

    @Test
    fun `quotes tilde so it is not expanded`() {
        assertEquals("'~/backup'", ShellQuote.quote("~/backup"))
    }

    @Test
    fun `leaves image refs with colon and slash unquoted`() {
        assertEquals("ghcr.io/acme/app:1.2", ShellQuote.quote("ghcr.io/acme/app:1.2"))
    }
}
