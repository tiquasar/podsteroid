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
    fun `quotes shell metacharacters that could inject commands`() {
        assertEquals("'foo;reboot'", ShellQuote.quote("foo;reboot"))
        assertEquals("'foo&&reboot'", ShellQuote.quote("foo&&reboot"))
        assertEquals("'foo|reboot'", ShellQuote.quote("foo|reboot"))
        assertEquals("'foo(reboot)'", ShellQuote.quote("foo(reboot)"))
        assertEquals("'foo>bar'", ShellQuote.quote("foo>bar"))
        assertEquals("'*'", ShellQuote.quote("*"))
        assertEquals("'?'", ShellQuote.quote("?"))
        assertEquals("'[ab]'", ShellQuote.quote("[ab]"))
        assertEquals("'~'", ShellQuote.quote("~"))
        assertEquals("'#comment'", ShellQuote.quote("#comment"))
    }

    @Test
    fun `leaves shell-safe punctuation unquoted`() {
        assertEquals("my_nginx.v2:latest", ShellQuote.quote("my_nginx.v2:latest"))
        assertEquals("a/b+c,d=e", ShellQuote.quote("a/b+c,d=e"))
    }
}
