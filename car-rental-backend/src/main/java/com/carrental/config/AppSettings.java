package com.carrental.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppSettings(String frontend, String jwtSecret, boolean cookieSecure, String cookieSameSite,
                          ZoneId zone, int holdMinutes, String bootstrapEmail, String bootstrapPassword,
                          String razorpayKey, String razorpaySecret,
                          String razorpayWebhook, String cloudName, String cloudKey, String cloudSecret) {
    public AppSettings {
        if (razorpayKey != null && !razorpayKey.isBlank() && !razorpayKey.startsWith("rzp_test_")) {
            throw new IllegalArgumentException("Razorpay must use a test key");
        }
        if (holdMinutes < 5 || holdMinutes > 60) throw new IllegalArgumentException("Invalid booking hold duration");
    }
}
