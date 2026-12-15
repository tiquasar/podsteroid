/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 */
package com.tiquasar.podsteroid.util

object ShellQuote {
    // Characters safe to leave unquoted in a POSIX shell *argument*. Everything
    // else — whitespace, ; & | < > ( ) $ ` \ * ? [ ] { } ~ # ! and quotes — is a
    // metacharacter or subject to expansion and must be single-quoted.
    //
    // An allowlist (rather than a denylist) is deliberate: these values are
    // container names and image refs interpolated into guest shell commands, so
    // a single missed metacharacter is command injection. Unknown characters
    // default to quoted, which is always safe.
    private val SAFE_UNQUOTED: Set<Char> =
        (('a'..'z') + ('A'..'Z') + ('0'..'9') + "-_./:@+=".toList()).toSet()

    fun quote(s: String): String =
        if (s.isEmpty()) "''"
        else if (s.all { it in SAFE_UNQUOTED }) s
        else "'" + s.replace("'", "'\\''") + "'"
}
