package com.revocart.orderfulfillment.config;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix="revocart.carrier")
public class CarrierProperties {
    private String webhookSecret="";
    private String signatureHeader="X-Carrier-Signature";
    private String adapterBaseUrl="";
    public String getWebhookSecret(){return webhookSecret;} public void setWebhookSecret(String v){webhookSecret=v;}
    public String getSignatureHeader(){return signatureHeader;} public void setSignatureHeader(String v){signatureHeader=v;}
    public String getAdapterBaseUrl(){return adapterBaseUrl;} public void setAdapterBaseUrl(String v){adapterBaseUrl=v;}
}
