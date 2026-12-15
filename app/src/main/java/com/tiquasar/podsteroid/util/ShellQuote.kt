/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 */
package com.tiquasar.podsteroid.util

object ShellQuote {
    // Characters that are inert inside an unquoted POSIX shell word. Everything
    // else — whitespace, quotes, backslashes, `$`, backticks, and the other
    // metacharacters (`; | & < > * ? ( ) [ ] { } ~ ! #`) — is wrapped in single
    // quotes. User-supplied container names and image refs reach shell commands
    // through this helper, so the allowlist (rather than a denylist) is what
    // keeps them confined to a single argument.
    private val SAFE_CHARS = (('a'..'z') + ('A'..'Z') + ('0'..'9') + "_@%+=:,./-".toList()).toSet()

    fun quote(s: String): String =
        if (s.isEmpty()) "''"
        else if (s.all { it in SAFE_CHARS }) s
        else "'" + s.replace("'", "'\\''") + "'"
}
