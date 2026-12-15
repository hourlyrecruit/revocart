package com.revocart.payment.gateway;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties(prefix="revocart.payment.razorpay")
public class RazorpayProperties {
 private String baseUrl="https://api.razorpay.com/v1"; private String keyId; private String keySecret; private String webhookSecret; private int automaticExpiryPeriod=12; private int manualExpiryPeriod=7200;
 public String getBaseUrl(){return baseUrl;} public void setBaseUrl(String v){baseUrl=v;} public String getKeyId(){return keyId;} public void setKeyId(String v){keyId=v;} public String getKeySecret(){return keySecret;} public void setKeySecret(String v){keySecret=v;} public String getWebhookSecret(){return webhookSecret;} public void setWebhookSecret(String v){webhookSecret=v;} public int getAutomaticExpiryPeriod(){return automaticExpiryPeriod;} public void setAutomaticExpiryPeriod(int v){automaticExpiryPeriod=v;} public int getManualExpiryPeriod(){return manualExpiryPeriod;} public void setManualExpiryPeriod(int v){manualExpiryPeriod=v;}
}
