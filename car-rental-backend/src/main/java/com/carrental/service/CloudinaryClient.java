package com.carrental.service;

import com.carrental.config.*;
import com.carrental.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.*;

@Component
public class CloudinaryClient {
    private final AppSettings settings;
    private final RestClient client = OutboundHttp.client().baseUrl("https://api.cloudinary.com/v1_1").build();

    public CloudinaryClient(AppSettings settings) { this.settings = settings; }

    public String upload(byte[] bytes, String extension, String publicId) {
        var timestamp = Long.toString(Instant.now().getEpochSecond());
        var form = signed(publicId, timestamp);
        form.add("file", new ByteArrayResource(bytes) {
            @Override public String getFilename() { return "vehicle." + extension; }
        });
        var response = call("upload", form);
        String url = response.path("secure_url").asText();
        if (!url.startsWith("https://") || url.length() > 600) throw ApiException.unavailable("Image provider returned an invalid URL");
        return url;
    }

    public void delete(String publicId) {
        var result = call("destroy", signed(publicId, Long.toString(Instant.now().getEpochSecond()))).path("result").asText();
        if (!result.equals("ok") && !result.equals("not found")) throw ApiException.unavailable("Image deletion will be retried");
    }

    private LinkedMultiValueMap<String, Object> signed(String publicId, String timestamp) {
        if (settings.cloudName().isBlank() || settings.cloudKey().isBlank() || settings.cloudSecret().isBlank()) {
            throw ApiException.unavailable("Image storage is not configured");
        }
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("public_id", publicId);
        form.add("timestamp", timestamp);
        form.add("api_key", settings.cloudKey());
        try {
            var signature = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                ("public_id=" + publicId + "&timestamp=" + timestamp + settings.cloudSecret()).getBytes(StandardCharsets.UTF_8)));
            form.add("signature", signature);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
        return form;
    }

    private JsonNode call(String action, LinkedMultiValueMap<String, Object> form) {
        try {
            var result = client.post().uri("/{cloud}/image/{action}", settings.cloudName(), action)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(JsonNode.class);
            if (result != null) return result;
        } catch (RestClientException ex) {
            throw ApiException.unavailable("Image storage could not complete the request");
        }
        throw ApiException.unavailable("Image provider returned an empty response");
    }
}
