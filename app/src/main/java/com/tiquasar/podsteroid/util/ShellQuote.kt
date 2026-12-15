/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 */
package com.tiquasar.podsteroid.util

object ShellQuote {
    // Characters with no special meaning to a POSIX shell inside a command
    // argument (the same safe set used by Python's shlex.quote). Anything not
    // in this set - including glob chars (* ? [ ]), control operators (; & |),
    // redirections (< >), tilde expansion (~) and quoting chars - must be
    // single-quoted so the guest shell treats it as a literal argument.
    private const val SAFE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_@%+=:,./-"

    fun quote(s: String): String =
        if (s.isEmpty()) "''"
        else if (s.all { it in SAFE }) s
        else "'" + s.replace("'", "'\\''") + "'"
}
