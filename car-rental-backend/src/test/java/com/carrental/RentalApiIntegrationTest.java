package com.carrental;

import com.carrental.entity.CarImage;
import com.carrental.repository.Store;
import com.carrental.service.*;
import com.carrental.util.RentalDates;
import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:rental;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${TEST_DB_USER:sa}", "spring.datasource.password=${TEST_DB_PASSWORD:}",
    "app.jwt-secret=integration-test-signing-key-with-more-than-32-bytes",
    "app.bootstrap-email=admin@rental.test", "app.bootstrap-password=company-admin-passphrase-test",
    "app.razorpay-key=rzp_test_integration",
    "app.razorpay-secret=integration-payment-secret", "app.razorpay-webhook=integration-webhook-secret"
})
@AutoConfigureMockMvc
class RentalApiIntegrationTest {
    private static final String PASSWORD = "customer-passphrase-test";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired AdminProvisioning provisioning;
    @Autowired BookingService bookings;
    @Autowired PaymentService payments;
    @Autowired RentalDates dates;
    @Autowired Store store;
    @Autowired TransactionTemplate transactions;
    @MockitoBean RazorpayClient provider;
    @MockitoBean CloudinaryClient cloud;

    @Test
    void registrationAlwaysCreatesCustomerAndRefreshTokensRotate() throws Exception {
        String email = email();
        var result = mvc.perform(post("/api/auth/register").header("X-Requested-With", "CarRental")
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                "name", "Sample Customer", "email", email, "password", PASSWORD, "role", "ADMIN"))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("CUSTOMER"))
            .andExpect(jsonPath("$.user.passwordHash").doesNotExist()).andReturn();
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(passwords.matches(PASSWORD, hash)).isTrue();
        String token = parse(result).path("accessToken").asText();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", bearer(token))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me").header("Authorization", bearer(token)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        String cookie = result.getResponse().getHeader("Set-Cookie");
        assertThat(cookie).contains("HttpOnly", "Secure", "SameSite=Lax");
        var old = new Cookie("rental_refresh", cookie.split("[=;]", 3)[1]);
        var refreshed = mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "CarRental").cookie(old))
            .andExpect(status().isOk()).andReturn();
        var replacement = new Cookie("rental_refresh", refreshed.getResponse().getHeader("Set-Cookie").split("[=;]", 3)[1]);
        assertThat(replacement.getValue()).isNotEqualTo(old.getValue());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "CarRental").cookie(old)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").header("X-Requested-With", "CarRental").cookie(replacement)).andExpect(status().isUnauthorized());
        assertThat(signIn(email, PASSWORD).path("user").path("role").asText()).isEqualTo("CUSTOMER");
    }

    @Test
    void corsProtectsCookieEndpointsAndAllowsConfiguredOrigin() throws Exception {
        mvc.perform(options("/api/auth/refresh").header("Origin", "http://localhost:5173")
            .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "X-Requested-With"))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(post("/api/auth/logout").header("Origin", "https://other.example")
            .header("X-Requested-With", "CarRental")).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout")).andExpect(status().isForbidden());
    }

    @Test
    void operatorCanGrantAndRevokeAdminAccessAndInvalidateSessions() throws Exception {
        String email = email();
        var customer = register(email);
        var token = customer.path("accessToken").asText();
        long user = customer.path("user").path("id").asLong();

        postJson("/api/admin-requests", token, Map.of("reason", "Operate the company fleet"), 403);
        mvc.perform(patch("/api/developer/admin-requests/1/approve").header("Authorization", bearer(admin())))
            .andExpect(status().isForbidden());
        assertThat(provisioning.setAdmin(email, true)).isTrue();
        assertThat(provisioning.setAdmin(email, true)).isFalse();
        mvc.perform(get("/api/users/me").header("Authorization", bearer(token))).andExpect(status().isUnauthorized());

        var promoted = signIn(email, PASSWORD);
        assertThat(promoted.path("user").path("role").asText()).isEqualTo("ADMIN");
        var adminToken = promoted.path("accessToken").asText();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", bearer(adminToken))).andExpect(status().isOk());

        assertThat(provisioning.setAdmin(email, false)).isTrue();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", bearer(adminToken))).andExpect(status().isUnauthorized());
        var demoted = signIn(email, PASSWORD);
        assertThat(demoted.path("user").path("role").asText()).isEqualTo("CUSTOMER");
        mvc.perform(get("/api/admin/dashboard").header("Authorization", bearer(demoted.path("accessToken").asText())))
            .andExpect(status().isForbidden());
        assertThat(jdbc.queryForList("SELECT action FROM audit_log WHERE actor = 'local-operator' AND target_id = ? ORDER BY id",
            String.class, user)).containsExactly("ADMIN_ACCESS_GRANTED", "ADMIN_ACCESS_REVOKED");
    }

    @Test
    void carCrudSearchImageAndArchiveUseRealPersistence() throws Exception {
        var token = admin();
        String brand = "Fleet" + UUID.randomUUID().toString().substring(0, 6);
        long id = createCar(token, brand);
        mvc.perform(get("/api/cars/" + id)).andExpect(status().isNotFound());
        byte[] photo;
        try (var data = new java.io.ByteArrayOutputStream()) {
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(3, 3, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", data);
            photo = data.toByteArray();
        }
        when(cloud.upload(any(), eq("png"), anyString())).thenReturn("https://res.cloudinary.com/demo/image/upload/test.png");
        var file = new org.springframework.mock.web.MockMultipartFile("files", "vehicle.png", "image/png", photo);
        mvc.perform(multipart("/api/admin/cars/" + id + "/images").file(file).param("primary", "0")
            .header("Authorization", bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.images[0].primaryImage").value(true));
        setCarStatus(token, id, "ACTIVE", 200);
        mvc.perform(get("/api/cars").param("q", brand).param("minPrice", "1000").param("seats", "4"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(put("/api/admin/cars/" + id).header("Authorization", bearer(token))
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(carInput(brand + " Updated"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.brand").value(brand + " Updated"));
        mvc.perform(delete("/api/admin/cars/" + id).header("Authorization", bearer(token)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARCHIVED"));
        mvc.perform(get("/api/cars/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void validatesDatesAndEnforcesOwnershipAndHalfOpenAvailability() throws Exception {
        long car = activeCar();
        var customer = register(email()).path("accessToken").asText();
        var outsider = register(email()).path("accessToken").asText();
        LocalDate pickup = dates.today().plusDays(2);
        postJson("/api/bookings", customer, rental(car, pickup, pickup), 400);
        postJson("/api/bookings", customer, rental(car, dates.today().minusDays(1), pickup), 400);
        long id = postJson("/api/bookings", customer, rental(car, pickup, pickup.plusDays(2)), 201).path("id").asLong();
        mvc.perform(get("/api/bookings/" + id).header("Authorization", bearer(outsider))).andExpect(status().isNotFound());
        mvc.perform(patch("/api/bookings/" + id + "/cancel").header("Authorization", bearer(outsider))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cars/" + car + "/availability").param("pickupDate", pickup.toString())
            .param("returnDate", pickup.plusDays(2).toString())).andExpect(status().isOk())
            .andExpect(jsonPath("$.available").value(false)).andExpect(jsonPath("$.total").value(5000));
        postJson("/api/bookings", outsider, rental(car, pickup.plusDays(1), pickup.plusDays(3)), 409);
        postJson("/api/bookings", outsider, rental(car, pickup.plusDays(2), pickup.plusDays(3)), 201);
        setCarStatus(admin(), car, "MAINTENANCE", 409);
    }

    @Test
    void concurrentRequestsCannotBothReserveSameVehicleAndDates() throws Exception {
        long car = activeCar();
        String first = register(email()).path("accessToken").asText();
        String second = register(email()).path("accessToken").asText();
        LocalDate pickup = dates.today().plusDays(5);
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> firstRequest = competing(car, pickup, first, latch);
            Callable<Integer> secondRequest = competing(car, pickup, second, latch);
            var a = executor.submit(firstRequest);
            var b = executor.submit(secondRequest);
            latch.countDown();
            assertThat(java.util.List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(201, 409);
        }
    }

    @Test
    void verifiesPaymentAndDeduplicatesWebhookThenProcessesFullRefund() throws Exception {
        long car = activeCar();
        String customer = register(email()).path("accessToken").asText();
        LocalDate pickup = dates.today().plusDays(4);
        long id = postJson("/api/bookings", customer, rental(car, pickup, pickup.plusDays(1)), 201).path("id").asLong();
        String reference = "order_Test" + id;
        String payment = "pay_Test" + id;
        var orderResponse = json.valueToTree(Map.of("id", reference, "amount", 250000, "currency", "INR"));
        when(provider.order(id, 250000, "INR")).thenReturn(orderResponse);
        var checkout = postJson("/api/payments/create-order", customer, Map.of("bookingId", id), 200);
        assertThat(checkout.path("key").asText()).startsWith("rzp_test_");
        postJson("/api/payments/create-order", customer, Map.of("bookingId", id), 200);
        verify(provider, times(1)).order(id, 250000, "INR");
        var invalid = Map.of("bookingId", id, "paymentId", payment, "orderId", reference, "signature", "0".repeat(64));
        postJson("/api/payments/verify", customer, invalid, 400);
        var captured = Map.of("id", payment, "order_id", reference, "amount", 250000, "currency", "INR",
            "captured", true, "status", "captured", "method", "card");
        when(provider.payment(payment)).thenReturn(json.valueToTree(captured));
        var valid = Map.of("bookingId", id, "paymentId", payment, "orderId", reference,
            "signature", sign("integration-payment-secret", (reference + "|" + payment).getBytes(StandardCharsets.UTF_8)));
        assertThat(postJson("/api/payments/verify", customer, valid, 200).path("status").asText()).isEqualTo("PAID");
        var event = json.writeValueAsBytes(Map.of("event", "payment.captured",
            "payload", Map.of("payment", Map.of("entity", captured))));
        String eventId = "event_" + id;
        hook(event, eventId, "1".repeat(64), 400);
        var signature = sign("integration-webhook-secret", event);
        hook(event, eventId, signature, 204);
        hook(event, eventId, signature, 204);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM webhook_events WHERE event_id = ?", Long.class, eventId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking_status_history WHERE booking_id = ? AND status = 'CONFIRMED'",
            Long.class, id)).isEqualTo(1);
        mvc.perform(patch("/api/bookings/" + id + "/cancel").header("Authorization", bearer(customer)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
            .andExpect(jsonPath("$.payment.refundRequired").value(true));
        var queued = Map.of("id", "rfnd_Test" + id, "payment_id", payment, "amount", 250000, "status", "pending");
        var completed = Map.of("id", "rfnd_Test" + id, "payment_id", payment, "amount", 250000, "status", "processed");
        when(provider.refund(payment, 250000)).thenReturn(json.valueToTree(queued));
        when(provider.refundStatus(payment, "rfnd_Test" + id)).thenReturn(json.valueToTree(completed));
        payments.reconcile(id);
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE booking_id = ?", String.class, id)).isEqualTo("PAID");
        payments.reconcile(id);
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE booking_id = ?", String.class, id)).isEqualTo("REFUNDED");
        verify(provider, times(1)).refund(payment, 250000);
    }

    @Test
    void lateCaptureReleasesOrPreservesNewReservationAndQueuesRefund() throws Exception {
        long car = activeCar();
        var customer = register(email());
        var token = customer.path("accessToken").asText();
        LocalDate start = dates.today().plusDays(8);
        long id = postJson("/api/bookings", token, rental(car, start, start.plusDays(1)), 201).path("id").asLong();
        String order = "order_Late" + id;
        jdbc.update("UPDATE payments SET gateway_order_id = ?, status = 'PENDING' WHERE booking_id = ?", order, id);
        jdbc.update("UPDATE bookings SET expires_at = '2020-01-01 00:00:00' WHERE id = ?", id);
        postJson("/api/bookings", token, rental(car, start, start.plusDays(1)), 201);
        var payload = Map.of("id", "pay_Late" + id, "order_id", order, "amount", 250000, "currency", "INR",
            "status", "captured", "captured", true, "method", "card");
        var event = json.writeValueAsBytes(Map.of("event", "payment.captured",
            "payload", Map.of("payment", Map.of("entity", payload))));
        hook(event, "late_" + id, sign("integration-webhook-secret", event), 204);
        long user = customer.path("user").path("id").asLong();
        assertThat(bookings.get(user, id, false).status().name()).isEqualTo("CANCELLED");
        assertThat(bookings.get(user, id, false).payment().refundRequired()).isTrue();
    }

    private Callable<Integer> competing(long car, LocalDate pickup, String token, CountDownLatch latch) {
        return () -> {
            latch.await();
            return mvc.perform(jsonRequest(post("/api/bookings"), token, rental(car, pickup, pickup.plusDays(1))))
                .andReturn().getResponse().getStatus();
        };
    }

    private long activeCar() throws Exception {
        String token = admin();
        long id = createCar(token, "Rental " + UUID.randomUUID().toString().substring(0, 8));
        transactions.executeWithoutResult(ignored -> {
            var image = new CarImage();
            image.carId = id;
            image.url = "https://example.test/cars/" + id + ".jpg";
            image.publicId = "test-image-" + id;
            image.mimeType = "image/jpeg";
            image.sizeBytes = 10;
            image.primaryImage = true;
            store.add(image);
        });
        setCarStatus(token, id, "ACTIVE", 200);
        return id;
    }

    private long createCar(String token, String brand) throws Exception {
        return postJson("/api/admin/cars", token, carInput(brand), 201).path("id").asLong();
    }

    private void setCarStatus(String token, long id, String state, int code) throws Exception {
        mvc.perform(jsonRequest(patch("/api/admin/cars/" + id + "/status"), token, Map.of("status", state)))
            .andExpect(status().is(code));
    }

    private Map<String, Object> rental(long car, LocalDate start, LocalDate end) {
        return Map.of("carId", car, "pickupDate", start, "returnDate", end, "total", "1.00");
    }

    private Map<String, Object> carInput(String brand) {
        return Map.of("brand", brand, "model", "Roadster", "manufactureYear", 2024, "dailyPrice", new BigDecimal("2500.00"),
            "category", "Sedan", "transmission", "Automatic", "fuelType", "Petrol", "seats", 5,
            "location", "Bengaluru", "description", "Navigation and climate control");
    }

    private JsonNode register(String email) throws Exception {
        return postJson("/api/auth/register", null, Map.of("name", "Customer", "email", email, "password", PASSWORD), 201);
    }

    private JsonNode signIn(String email, String password) throws Exception {
        return postJson("/api/auth/login", null, Map.of("email", email, "password", password), 200);
    }

    private String admin() throws Exception { return signIn("admin@rental.test", "company-admin-passphrase-test").path("accessToken").asText(); }
    private String email() { return UUID.randomUUID() + "@rental.test"; }
    private String bearer(String token) { return "Bearer " + token; }

    private JsonNode postJson(String path, String token, Object body, int code) throws Exception {
        return parse(mvc.perform(jsonRequest(post(path), token, body)).andExpect(status().is(code)).andReturn());
    }

    private MockHttpServletRequestBuilder jsonRequest(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) request.header("Authorization", bearer(token));
        return request.with(mock -> { mock.setRemoteAddr("test-" + UUID.randomUUID()); return mock; })
            .header("X-Requested-With", "CarRental").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(body));
    }

    private JsonNode parse(MvcResult result) throws Exception {
        var bytes = result.getResponse().getContentAsByteArray();
        return bytes.length == 0 ? json.nullNode() : json.readTree(bytes);
    }

    private void hook(byte[] bytes, String id, String signature, int code) throws Exception {
        mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(bytes)
            .header("X-Razorpay-Signature", signature).header("X-Razorpay-Event-Id", id)).andExpect(status().is(code));
    }

    private String sign(String secret, byte[] data) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data));
    }
}
