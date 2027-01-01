/*
 * Podsteroid - Rootless Podman for Android
 * Copyright (C) 2024-2026 Podsteroid contributors
 *
 * Unit tests for PortForwardRule pure logic and dedup helper.
 */
package com.tiquasar.podsteroid.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * PortForwardRule.deserialize must validate protocol and port range.
 * addRule must dedup on (hostPort, protocol) key.
 */
class PortForwardRepositoryTest {

    // ------------------------------------------------------------------
    // deserialize validation
    // ------------------------------------------------------------------

    @Test
    fun `deserialize valid tcp rule round-trips`() {
        val rule = PortForwardRule(8080, 80, "tcp")
        val result = PortForwardRule.deserialize(rule.serialize())
        assertNotNull(result)
        assertEquals(rule, result)
    }

    @Test
    fun `deserialize valid udp rule round-trips`() {
        val rule = PortForwardRule(9922, 22, "udp")
        val result = PortForwardRule.deserialize(rule.serialize())
        assertNotNull(result)
        assertEquals(rule, result)
    }

    @Test
    fun `serialize keeps the three-field format for loopback only rules`() {
        // loopbackOnly is intentionally not persisted: implicit VNC/audio rules
        // are loopback at runtime, while the on-disk format stays the legacy
        // protocol:host:guest triple. Adding a fourth field here would orphan
        // every rule saved by earlier releases.
        val rule = PortForwardRule(5922, 5900, "tcp", loopbackOnly = true)
        assertEquals("tcp:5922:5900", rule.serialize())
        assertEquals(PortForwardRule(5922, 5900, "tcp"), PortForwardRule.deserialize(rule.serialize()))
    }

    @Test
    fun `deserialize rejects unknown protocol`() {
        assertNull(PortForwardRule.deserialize("sctp:8080:80"))
    }

    @Test
    fun `deserialize rejects port zero`() {
        assertNull(PortForwardRule.deserialize("tcp:0:80"))
    }

    @Test
    fun `deserialize rejects guest port zero`() {
        assertNull(PortForwardRule.deserialize("tcp:8080:0"))
    }

    @Test
    fun `deserialize rejects port above 65535`() {
        assertNull(PortForwardRule.deserialize("tcp:65536:80"))
    }

    @Test
    fun `deserialize rejects guest port above 65535`() {
        assertNull(PortForwardRule.deserialize("tcp:8080:65536"))
    }

    @Test
    fun `deserialize rejects negative port`() {
        assertNull(PortForwardRule.deserialize("tcp:-1:80"))
    }

    @Test
    fun `deserialize rejects negative guest port`() {
        assertNull(PortForwardRule.deserialize("tcp:80:-1"))
    }

    @Test
    fun `deserialize allows boundary port 1`() {
        assertNotNull(PortForwardRule.deserialize("tcp:1:1"))
    }

    @Test
    fun `deserialize allows boundary port 65535`() {
        assertNotNull(PortForwardRule.deserialize("tcp:65535:65535"))
    }

    @Test
    fun `deserialize rejects malformed string with wrong part count`() {
        assertNull(PortForwardRule.deserialize("tcp:8080"))
        assertNull(PortForwardRule.deserialize("tcp:8080:80:extra"))
    }

    @Test
    fun `deserialize rejects empty string`() {
        assertNull(PortForwardRule.deserialize(""))
    }

    @Test
    fun `deserialize rejects non-numeric ports`() {
        assertNull(PortForwardRule.deserialize("tcp:abc:80"))
        assertNull(PortForwardRule.deserialize("tcp:8080:abc"))
    }

    @Test
    fun `deserialize rejects protocol with stray whitespace`() {
        assertNull(PortForwardRule.deserialize(" tcp:8080:80"))
    }

    // ------------------------------------------------------------------
    // (hostPort, protocol) dedup helper
    // ------------------------------------------------------------------

    @Test
    fun `deduplicateByKey removes existing entry with same hostPort and protocol`() {
        val existing = setOf(
            PortForwardRule(8080, 80, "tcp").serialize(),
            PortForwardRule(9922, 22, "tcp").serialize(),
        )
        val newRule = PortForwardRule(8080, 443, "tcp")
        val result = deduplicatePortForwards(existing, newRule)
        // Old tcp:8080:80 gone; new tcp:8080:443 present; 9922 untouched.
        assertEquals(2, result.size)
        assert(newRule.serialize() in result) { "new rule should be in result" }
        assert(PortForwardRule(9922, 22, "tcp").serialize() in result) { "unrelated rule should remain" }
        assert(PortForwardRule(8080, 80, "tcp").serialize() !in result) { "old rule should be removed" }
    }

    @Test
    fun `deduplicateByKey keeps different protocol on same host port`() {
        val existing = setOf(
            PortForwardRule(8080, 80, "tcp").serialize(),
        )
        val newRule = PortForwardRule(8080, 80, "udp")
        val result = deduplicatePortForwards(existing, newRule)
        assertEquals(2, result.size)
        assert(PortForwardRule(8080, 80, "tcp").serialize() in result)
        assert(newRule.serialize() in result)
    }

    @Test
    fun `deduplicateByKey adds new rule when no conflict`() {
        val existing = setOf(
            PortForwardRule(9922, 22, "tcp").serialize(),
        )
        val newRule = PortForwardRule(8080, 80, "tcp")
        val result = deduplicatePortForwards(existing, newRule)
        assertEquals(2, result.size)
    }

    @Test
    fun `deduplicateByKey handles empty set`() {
        val newRule = PortForwardRule(8080, 80, "tcp")
        val result = deduplicatePortForwards(emptySet<String>(), newRule)
        assertEquals(setOf(newRule.serialize()), result)
    }

    @Test
    fun `deduplicateByKey drops malformed entries while adding valid rule`() {
        val existing = setOf(
            PortForwardRule(9922, 22, "tcp").serialize(),
            "garbage",
            "tcp:not-a-port:80",
            "udp:70000:1",
        )
        val newRule = PortForwardRule(8080, 80, "tcp")
        val result = deduplicatePortForwards(existing, newRule)
        assertEquals(
            setOf(
                PortForwardRule(9922, 22, "tcp").serialize(),
                newRule.serialize(),
            ),
            result,
        )
    }

    // ------------------------------------------------------------------
    // table size limit
    //
    // Unbounded growth is how one user ended up with 1005 persisted rules,
    // which is both unusable in the UI and a thousand QMP round trips on every
    // boot. The limit is a guard rail on a scripted loop, not on human use.
    // ------------------------------------------------------------------

    private fun tableOf(n: Int): Set<String> =
        (1..n).map { PortForwardRule(20000 + it, 20000 + it, "tcp").serialize() }.toSet()

    @Test
    fun `a table below the limit accepts a new rule`() {
        val full = portForwardTableIsFull(tableOf(MAX_PORT_FORWARD_RULES - 1), PortForwardRule(9000, 9000))
        assertEquals(false, full)
    }

    @Test
    fun `a full table rejects a new host port`() {
        val full = portForwardTableIsFull(tableOf(MAX_PORT_FORWARD_RULES), PortForwardRule(9000, 9000))
        assertEquals(true, full)
    }

    @Test
    fun `a full table still accepts a rule that replaces an existing one`() {
        // Re-pointing an existing (hostPort, protocol) is not growth, and refusing
        // it would leave a user at the limit unable to correct a wrong rule.
        val existing = tableOf(MAX_PORT_FORWARD_RULES)
        val replacement = PortForwardRule(20001, 40001, "tcp")
        assertEquals(false, portForwardTableIsFull(existing, replacement))
        assertEquals(MAX_PORT_FORWARD_RULES, deduplicatePortForwards(existing, replacement).size)
    }

    @Test
    fun `a full table accepts the other protocol on a used host port`() {
        // (hostPort, protocol) is the key, so udp on a tcp port is a NEW rule and
        // must be refused at the limit rather than silently overwriting the tcp one.
        val existing = tableOf(MAX_PORT_FORWARD_RULES)
        assertEquals(true, portForwardTableIsFull(existing, PortForwardRule(20001, 20001, "udp")))
    }

    @Test
    fun `malformed entries do not count toward the table limit`() {
        val existing = tableOf(MAX_PORT_FORWARD_RULES - 1) + setOf("garbage", "tcp:bad:1")
        assertEquals(false, portForwardTableIsFull(existing, PortForwardRule(9000, 9000)))
        val result = deduplicatePortForwards(existing, PortForwardRule(9000, 9000))
        assertEquals(MAX_PORT_FORWARD_RULES, result.size)
        assert(PortForwardRule(9000, 9000).serialize() in result)
        assert("garbage" !in result)
    }
}
