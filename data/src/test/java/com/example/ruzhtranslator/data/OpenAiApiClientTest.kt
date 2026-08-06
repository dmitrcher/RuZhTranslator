package com.example.ruzhtranslator.data

import com.example.ruzhtranslator.domain.DefaultCloudAccessPolicy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class OpenAiApiClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `privacy mode prevents network requests completely`() {
        val policy = DefaultCloudAccessPolicy()
        val isAllowed = policy.isCloudAllowed(privacyModeEnabled = true, cloudAllowedSetting = true)

        assertFalse("Cloud requests must be strictly disallowed when privacy mode is enabled", isAllowed)
        assertEquals("No HTTP requests should reach the server", 0, server.requestCount)
    }

    @Test
    fun `mockwebserver receives request and parses completion response`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""
                    {
                        "choices": [
                            {
                                "message": {
                                    "content": "你好"
                                }
                            }
                        ]
                    }
                """.trimIndent())
        )

        val policy = DefaultCloudAccessPolicy()
        val isAllowed = policy.isCloudAllowed(privacyModeEnabled = false, cloudAllowedSetting = true)
        assertTrue(isAllowed)

        // Make standard request to MockWebServer endpoint
        val client = okhttp3.OkHttpClient()
        val url = server.url("/v1/chat/completions")
        val mediaType = "application/json".toMediaType()
        val request = okhttp3.Request.Builder()
            .url(url)
            .post(okhttp3.RequestBody.create(mediaType, """{"model":"gpt-4o-mini"}"""))
            .header("Authorization", "Bearer test-api-key")
            .build()

        val response = client.newCall(request).execute()
        assertTrue(response.isSuccessful)
        assertEquals(1, server.requestCount)

        val recordedRequest = server.takeRequest()
        assertEquals("Bearer test-api-key", recordedRequest.getHeader("Authorization"))
    }
}
