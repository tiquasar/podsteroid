package com.tiquasar.podsteroid.engine.hostbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.tiquasar.podsteroid.data.repository.AddRuleResult
import com.tiquasar.podsteroid.data.repository.PortForwardRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue

class HostProtocolTest {
    @Test fun base64RoundTripsUtf8() {
        // Non-ASCII (accented) + spaces + newline must survive.
        val original = "crème brûlée build done\nline2"
        assertEquals(original, HostProtocol.dec(HostProtocol.enc(original)))
    }

    @Test fun decReturnsNullOnGarbage() {
        assertNull(HostProtocol.dec("!!!not base64!!!"))
    }
}

private class FakePoster(var permitted: Boolean = true) : NotificationPoster {
    data class Posted(val title: String?, val body: String, val priority: String, val id: Int?)
    val posts = mutableListOf<Posted>()
    override fun notificationsPermitted() = permitted
    override fun post(title: String?, body: String, priority: String, id: Int?): Int {
        posts.add(Posted(title, body, priority, id))
        return id ?: 7000
    }
}

private fun dispatcher(
    poster: NotificationPoster = FakePoster(),
    rules: MutableList<PortForwardRule> = mutableListOf(),
    openUrl: suspend (String) -> String = { HostProtocol.ok() },
    power: suspend (String) -> String = { HostProtocol.ok() },
    setHeadless: suspend (String) -> String = { HostProtocol.ok() },
    addResult: AddRuleResult = AddRuleResult.ADDED,
    onNetInfo: (HostProtocol.NetInfo) -> Unit = { _ -> },
) = HostRequestDispatcher(
    notifications = poster,
    addForward = { r ->
        if (addResult == AddRuleResult.ADDED) {
            rules.removeAll { it.hostPort == r.hostPort && it.protocol == r.protocol }
            rules.add(r)
        }
        addResult
    },
    removeForward = { r -> rules.removeAll { it.hostPort == r.hostPort && it.protocol == r.protocol } },
    listForwards = { rules.toList() },
    openUrl = openUrl,
    power = power,
    setHeadless = setHeadless,
    onNetInfo = onNetInfo,
)

class HostRequestDispatcherTest {
    @Test fun notifyPostsAndReturnsId() = runBlocking {
        val poster = FakePoster()
        val d = dispatcher(poster)
        val resp = d.handle("NOTIFY high 42 ${HostProtocol.enc("Podsteroid")} ${HostProtocol.enc("done")}")
        assertEquals("OK 42", resp)
        assertEquals(1, poster.posts.size)
        assertEquals("Podsteroid", poster.posts[0].title)
        assertEquals("done", poster.posts[0].body)
        assertEquals(HostProtocol.PRIO_HIGH, poster.posts[0].priority)
        assertEquals(42, poster.posts[0].id)
    }

    @Test fun notifyWithNoTitleAndNoId() = runBlocking {
        val poster = FakePoster()
        val d = dispatcher(poster)
        val resp = d.handle("NOTIFY normal - - ${HostProtocol.enc("hi")}")
        assertEquals("OK 7000", resp)
        assertEquals(null, poster.posts[0].title)
        assertEquals(null, poster.posts[0].id)
    }

    @Test fun notifyDeniedWhenNotPermitted() = runBlocking {
        val d = dispatcher(FakePoster(permitted = false))
        val resp = d.handle("NOTIFY normal - - ${HostProtocol.enc("hi")}")
        assertTrue(resp.startsWith("ERR "))
        assertEquals("notifications not permitted", HostProtocol.dec(resp.removePrefix("ERR ")))
    }

    @Test fun notifyRejectsBadPriority() = runBlocking {
        val d = dispatcher()
        assertTrue(d.handle("NOTIFY urgent - - ${HostProtocol.enc("hi")}").startsWith("ERR "))
    }

    @Test fun fwdAddStoresRule() = runBlocking {
        val rules = mutableListOf<PortForwardRule>()
        val d = dispatcher(rules = rules)
        assertEquals("OK", d.handle("FWD-ADD 8080 80 tcp"))
        assertEquals(listOf(PortForwardRule(8080, 80, "tcp")), rules)
    }

    @Test fun fwdAddAcceptsExplicitTcpLine() = runBlocking {
        // The dispatcher takes a fully-formed line; the tcp-defaulting sugar lives
        // in the CLI, so this checks we accept the exact line `podsteroid-forward 8080 80` emits.
        val rules = mutableListOf<PortForwardRule>()
        assertEquals("OK", dispatcher(rules = rules).handle("FWD-ADD 8080 80 tcp"))
        assertEquals("tcp", rules.single().protocol)
    }

    @Test fun fwdAddReportsARefusedRuleInsteadOfOk() = runBlocking {
        // The CLI printing OK for a rule the repository dropped is how a user ends
        // up believing a thousand forwards exist when the table stopped taking them.
        val rules = mutableListOf<PortForwardRule>()
        val resp = dispatcher(rules = rules, addResult = AddRuleResult.TABLE_FULL)
            .handle("FWD-ADD 8080 80 tcp")
        assertTrue(resp.startsWith("ERR "))
        // The reason rides base64 like every other free-text field on this wire.
        assertTrue(HostProtocol.dec(resp.removePrefix("ERR "))!!.contains("full"))
        assertEquals(0, rules.size)
    }

    @Test fun fwdAddReportsAReservedPort() = runBlocking {
        val resp = dispatcher(addResult = AddRuleResult.RESERVED).handle("FWD-ADD 5900 5900 tcp")
        assertTrue(resp.startsWith("ERR "))
    }

    @Test fun fwdAddRejectsBadPort() = runBlocking {
        assertTrue(dispatcher().handle("FWD-ADD 0 80 tcp").startsWith("ERR "))
        assertTrue(dispatcher().handle("FWD-ADD 70000 80 tcp").startsWith("ERR "))
        assertTrue(dispatcher().handle("FWD-ADD 8080 80 sctp").startsWith("ERR "))
    }

    @Test fun fwdAddRejectsPrivilegedPort() = runBlocking {
        val rules = mutableListOf<PortForwardRule>()
        val d = dispatcher(rules = rules)

        val resp = d.handle("FWD-ADD 80 80 tcp")
        assertTrue(resp.startsWith("ERR "))
        assertEquals(
            "host port must be >= 1024 (Android apps can't bind privileged ports)",
            HostProtocol.dec(resp.removePrefix("ERR "))
        )
        assertEquals(emptyList<PortForwardRule>(), rules)
    }

    @Test fun fwdRemoveByHostPortAndProto() = runBlocking {
        val rules = mutableListOf(PortForwardRule(8080, 80, "tcp"), PortForwardRule(9000, 90, "udp"))
        val d = dispatcher(rules = rules)
        assertEquals("OK", d.handle("FWD-REMOVE 8080 tcp"))
        assertEquals(listOf(PortForwardRule(9000, 90, "udp")), rules)
    }

    @Test fun fwdRemoveUnknownIsError() = runBlocking {
        val d = dispatcher(rules = mutableListOf())
        assertTrue(d.handle("FWD-REMOVE 8080 tcp").startsWith("ERR "))
    }

    @Test fun fwdRemoveRejectsMalformedRuleBeforeLookup() = runBlocking {
        // A malformed removal must say why it was rejected, not fall through to a
        // misleading "no such forward" for a rule that could never have been added.
        val rules = mutableListOf(PortForwardRule(8080, 80, "tcp"))
        val d = dispatcher(rules = rules)

        val badPort = d.handle("FWD-REMOVE 70000 tcp")
        assertTrue(badPort.startsWith("ERR "))
        assertEquals("port out of range", HostProtocol.dec(badPort.removePrefix("ERR ")))

        val badProto = d.handle("FWD-REMOVE 8080 sctp")
        assertTrue(badProto.startsWith("ERR "))
        assertEquals("bad protocol", HostProtocol.dec(badProto.removePrefix("ERR ")))

        assertEquals(listOf(PortForwardRule(8080, 80, "tcp")), rules)
    }

    @Test fun fwdRemoveRejectsPrivilegedPort() = runBlocking {
        val rules = mutableListOf(PortForwardRule(8080, 80, "tcp"))
        val d = dispatcher(rules = rules)

        val resp = d.handle("FWD-REMOVE 80 tcp")
        assertTrue(resp.startsWith("ERR "))
        assertEquals(
            "host port must be >= 1024 (Android apps can't bind privileged ports)",
            HostProtocol.dec(resp.removePrefix("ERR "))
        )
        assertEquals(listOf(PortForwardRule(8080, 80, "tcp")), rules)
    }

    @Test fun fwdListReturnsBase64Table() = runBlocking {
        val rules = mutableListOf(PortForwardRule(8080, 80, "tcp"), PortForwardRule(9000, 90, "udp"))
        val resp = dispatcher(rules = rules).handle("FWD-LIST")
        assertTrue(resp.startsWith("OK "))
        val table = HostProtocol.dec(resp.removePrefix("OK "))
        assertEquals("8080 80 tcp\n9000 90 udp", table)
    }

    @Test fun pingPongs() = runBlocking {
        assertEquals("PONG", dispatcher().handle("PING"))
    }

    @Test fun unknownIsBadRequest() = runBlocking {
        assertTrue(dispatcher().handle("FROBNICATE x").startsWith("ERR "))
        assertTrue(dispatcher().handle("").startsWith("ERR "))
    }

    @Test fun whitespaceAroundTokensIsTolerated() = runBlocking {
        val rules = mutableListOf<PortForwardRule>()
        val d = dispatcher(rules = rules)
        assertEquals("OK", d.handle("  FWD-ADD   8080   80   tcp  "))
        assertEquals(listOf(PortForwardRule(8080, 80, "tcp")), rules)
    }

    @Test fun fwdListReturnsEmptyTableWhenNoRules() = runBlocking {
        val resp = dispatcher().handle("FWD-LIST")
        assertEquals("OK ", resp)
        val table = HostProtocol.dec(resp.removePrefix("OK "))
        assertEquals("", table)
    }

    @Test fun openDecodesUrlAndDelegates() = runBlocking {
        var seen: String? = null
        val d = dispatcher(openUrl = { seen = it; HostProtocol.ok() })
        val resp = d.handle("OPEN ${HostProtocol.enc("https://example.com")}")
        assertEquals("OK", resp)
        assertEquals("https://example.com", seen)
    }

    @Test fun openRejectsBadEncoding() = runBlocking {
        val resp = dispatcher().handle("OPEN !!!notbase64!!!")
        assertTrue(resp.startsWith("ERR "))
    }

    @Test fun powerValidatesActionAndDelegates() = runBlocking {
        var seen: String? = null
        val d = dispatcher(power = { seen = it; HostProtocol.ok("Running") })
        assertEquals("OK Running", d.handle("POWER status"))
        assertEquals("status", seen)
        assertTrue(d.handle("POWER explode").startsWith("ERR "))
    }

    @Test fun headlessValidatesActionAndDelegates() = runBlocking {
        var seen: String? = null
        val d = dispatcher(setHeadless = { seen = it; HostProtocol.ok() })
        assertEquals("OK", d.handle("HEADLESS on"))
        assertEquals("on", seen)
        assertTrue(d.handle("HEADLESS sideways").startsWith("ERR "))
    }

    @Test fun pingRequiresNoExtraTokens() = runBlocking {
        assertEquals("PONG", dispatcher().handle("PING"))
        assertTrue(dispatcher().handle("PING junk").startsWith("ERR "))
    }

    @Test fun fwdListRequiresNoExtraTokens() = runBlocking {
        assertTrue(dispatcher().handle("FWD-LIST junk").startsWith("ERR "))
    }

    @Test fun netinfoRequiresExactlyVmIdAndJson() = runBlocking {
        val d = dispatcher()
        assertTrue(d.handle("NETINFO").startsWith("ERR "))
        assertTrue(d.handle("NETINFO vmId").startsWith("ERR "))
        val extra = d.handle("NETINFO vmId ${HostProtocol.enc("{}")} junk")
        assertTrue(extra.startsWith("ERR "))
        assertEquals("bad request", HostProtocol.dec(extra.removePrefix("ERR ")))
    }

    @Test fun netinfoAcceptsVmIdAndJsonOnly() = runBlocking {
        var seen: HostProtocol.NetInfo? = null
        val d = dispatcher(onNetInfo = { info -> seen = info })
        val resp = d.handle("NETINFO local ${HostProtocol.enc("{\"tailscaleIp\":\"100.64.0.1\"}")}")
        assertEquals("OK", resp)
        assertEquals("local", seen?.vmId)
        assertEquals("100.64.0.1", seen?.tailscaleIp)
    }
}
