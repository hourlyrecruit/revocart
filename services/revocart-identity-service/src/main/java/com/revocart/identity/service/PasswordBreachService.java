package com.revocart.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

@Service
public class PasswordBreachService {

    private static final Logger log = LoggerFactory.getLogger(PasswordBreachService.class);
    private static final String HIBP_URL = "https://api.pwnedpasswords.com/range/";
    private final HttpClient httpClient;

    public PasswordBreachService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * Returns true if the password appears in a known breach (HaveIBeenPwned, k-anonymity).
     * Degrades gracefully: returns false on any network/parse error.
     */
    public boolean isBreached(String password) {
        if (password == null || password.isBlank()) {
            return false;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String hex = HexFormat.of().formatHex(digest).toUpperCase();
            String prefix = hex.substring(0, 5);
            String suffix = hex.substring(5);

            HttpRequest request = HttpRequest.newBuilder(URI.create(HIBP_URL + prefix))
                    .timeout(Duration.ofSeconds(5))
                    .header("Add-Padding", "true")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("HIBP returned status {}", response.statusCode());
                return false;
            }
            for (String line : response.body().split("\\R")) {
                String[] parts = line.split(":");
                if (parts.length >= 1 && parts[0].trim().equalsIgnoreCase(suffix)) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            log.warn("Password breach check failed (degraded): {}", ex.getMessage());
            return false;
        }
    }
}