package com.revocart.gateway.swagger;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class OrderedSwaggerConfigController {

    private static final List<Map<String, String>> URLS = List.of(
            url("Identity", "/v3/api-docs/identity"),
            url("Catalog & Search", "/v3/api-docs/catalog"),
            url("Inventory & Refurbishment", "/v3/api-docs/inventory"),
            url("Pricing & Checkout", "/v3/api-docs/pricing"),
            url("Order & Fulfillment", "/v3/api-docs/order"),
            url("Payment", "/v3/api-docs/payment"),
            url("Operations", "/v3/api-docs/operations"),
            url("Support & Notifications", "/v3/api-docs/support"),
            url("Reporting", "/v3/api-docs/reporting")
    );

    @GetMapping(value = "/v3/api-docs/ordered-swagger-config", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> swaggerUiConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("configUrl", "/v3/api-docs/ordered-swagger-config");
        config.put("oauth2RedirectUrl", "/swagger-ui/oauth2-redirect.html");
        config.put("urls", URLS);
        return config;
    }

    private static Map<String, String> url(String name, String url) {
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put("name", name);
        entry.put("url", url);
        return entry;
    }
}