package io.biotrace.app.data.llm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock

class GeminiClientTest {

    private val client = GeminiClient(mock())

    @Test
    fun `buildRequestBody emits only camelCase schema and mimeType keys`() {
        val schema = JSONObject().put("type", "OBJECT")
        val body = JSONObject(
            client.buildRequestBody(
                prompt = "hello",
                responseSchema = schema,
                responseMimeType = "application/json",
                temperature = 0.2
            )
        )

        val generationConfig = body.getJSONObject("generationConfig")
        assertTrue(generationConfig.has("responseMimeType"))
        assertEquals("application/json", generationConfig.getString("responseMimeType"))
        assertTrue(generationConfig.has("responseSchema"))
        assertFalse(generationConfig.has("response_mime_type"))
        assertFalse(generationConfig.has("response_schema"))
    }
}
