package com.eliel.asistente

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NexoWebhookEndpointTest {
    private val route = "/api/webhook/Synthetic_WebHook_id-0019"

    @Test fun acceptsStructuredHttpsWithPlatformTlsTarget() {
        assertNotNull(NexoWebhookEndpoint.parse("https://automation.example$route"))
        assertNotNull(NexoWebhookEndpoint.parse("https://192.0.2.1:8443$route"))
        assertNotNull(NexoWebhookEndpoint.parse("https://[2001:db8::1]$route"))
    }

    @Test fun rejectsSchemeCredentialsQueryFragmentsAndInvalidPorts() {
        for (input in listOf(
            "http://automation.example$route",
            "https://name:secret@automation.example$route",
            "https://automation.example$route?token=fake",
            "https://automation.example$route#fragment",
            "https://automation.example:0$route",
            "https://automation.example:65536$route",
            "https://automation.example:$route"
        )) assertNull(input, NexoWebhookEndpoint.parse(input))
    }

    @Test fun rejectsOtherPathsTraversalShortIdentifiersAndEncoding() {
        for (input in listOf(
            "https://automation.example/api/services/light/turn_on",
            "https://automation.example/api/webhook/short",
            "https://automation.example/api/webhook/%2FHidden_Extra_Portion",
            "https://automation.example/api/webhook/long_random_id_more_than_enough/..",
            "https://automation.example$route/",
            "https://automation.example/webhook/Synthetic_WebHook_id-0019"
        )) assertNull(input, NexoWebhookEndpoint.parse(input))
    }
}
