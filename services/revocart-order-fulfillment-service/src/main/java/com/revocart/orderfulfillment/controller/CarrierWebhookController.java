package com.revocart.orderfulfillment.controller;
import com.revocart.orderfulfillment.config.CarrierProperties;
import com.revocart.orderfulfillment.fulfillment.CarrierWebhook;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/webhooks/fulfillment")
public class CarrierWebhookController {
    private final CarrierWebhook webhook;
    private final CarrierProperties properties;
    public CarrierWebhookController(CarrierWebhook webhook,CarrierProperties properties){this.webhook=webhook;this.properties=properties;}
    @PostMapping("/{carrierCode}")
    public void receive(@PathVariable String carrierCode,HttpServletRequest request,
                        @RequestBody(required=false) String body) throws Exception {
        if(body==null)body="";
        webhook.process(carrierCode,request.getHeader(properties.getSignatureHeader()),body);
    }
}
