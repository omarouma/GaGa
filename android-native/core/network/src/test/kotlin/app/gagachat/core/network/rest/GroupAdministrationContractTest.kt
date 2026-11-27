package app.gagachat.core.network.rest

import app.gagachat.core.network.config.SupabaseConfig
import app.gagachat.core.network.session.AuthSession
import app.gagachat.core.network.session.SessionStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.client.request.HttpRequestData
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupAdministrationContractTest {
    private val store = object : SessionStore {
        override fun save(session: AuthSession) = Unit
        override fun load(): AuthSession? = null
        override fun updateTokens(accessToken: String, refreshToken: String, expiresAtMillis: Long) = Unit
        override fun clear() = Unit
        override fun accessToken() = "test-session"
        override fun userId() = "owner"
    }

    @Test fun createInviteCallsAuthenticatedRpcAndReturnsOpaqueToken() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/rest/v1/rpc/gaga_group_create_invite", request.url.encodedPath)
            assertEquals("Bearer test-session", request.headers[HttpHeaders.Authorization])
            val body = (request.body as? TextContent)?.text
            assertTrue(body?.contains("\"p_group_id\":\"group-1\"") == true)
            respond("\"invite-token-opaque\"", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) { install(ContentNegotiation) { json() } }
        try {
            val token = SupabaseRestApi(client, SupabaseConfig("https://example.test", "key", "media"), store)
                .createGroupInvite("group-1")
            assertTrue(token.isNotBlank())
            assertFalse(token == "group-1")
            assertEquals("invite-token-opaque", token)
        } finally { client.close() }
    }

    @Test fun transferOwnershipUsesDedicatedAuthenticatedRpc() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/rest/v1/rpc/gaga_group_transfer_ownership", request.url.encodedPath)
            assertEquals("Bearer test-session", request.headers[HttpHeaders.Authorization])
            respond("", HttpStatusCode.NoContent)
        }
        val client = HttpClient(engine) { install(ContentNegotiation) { json() } }
        try {
            SupabaseRestApi(client, SupabaseConfig("https://example.test", "key", "media"), store)
                .transferGroupOwnership("group-1", "member-2")
        } finally { client.close() }
    }
}
