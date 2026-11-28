package com.carrental.service;

import com.carrental.config.*;
import com.carrental.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

@Component
public class RazorpayClient {
    private final AppSettings settings;
    private final RestClient client;

    public RazorpayClient(AppSettings settings) {
        this.settings = settings;
        this.client = OutboundHttp.client().baseUrl("https://api.razorpay.com/v1")
            .defaultHeaders(headers -> headers.setBasicAuth(settings.razorpayKey(), settings.razorpaySecret())).build();
    }

    public boolean enabled() { return !settings.razorpayKey().isBlank() && !settings.razorpaySecret().isBlank(); }

    public JsonNode order(long booking, long amount, String currency) {
        requireEnabled();
        return call(client.post().uri("/orders").body(Map.of("amount", amount, "currency", currency, "receipt", "rental-" + booking)));
    }

    public JsonNode payment(String paymentId) {
        requireEnabled();
        return call(client.get().uri("/payments/{id}", paymentId));
    }

    public JsonNode payments(String orderId) {
        requireEnabled();
        return call(client.get().uri("/orders/{id}/payments", orderId)).path("items");
    }

    public JsonNode refund(String paymentId, long amount) {
        requireEnabled();
        var receipt = "rental-refund-" + paymentId;
        return call(client.post().uri("/payments/{id}/refund", paymentId).header("X-Refund-Idempotency", receipt)
            .body(Map.of("amount", amount, "speed", "normal", "receipt", receipt)));
    }

    public JsonNode refundStatus(String payment, String refund) {
        requireEnabled();
        return call(client.get().uri("/payments/{id}/refunds/{refund}", payment, refund));
    }

    private void requireEnabled() {
        if (!enabled()) throw ApiException.unavailable("Razorpay test payments are not configured");
    }

    private JsonNode call(RestClient.RequestHeadersSpec<?> request) {
        try {
            var body = request.retrieve().body(JsonNode.class);
            if (body != null) return body;
        } catch (RestClientException ex) {
            throw ApiException.unavailable("The payment provider could not complete the request");
        }
        throw ApiException.unavailable("The payment provider returned an empty response");
    }
}
