package com.revocart.supportnotification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "revocart.notifications")
public class NotificationProperties {

    private int maxRetries = 5;
    private long retryIntervalSeconds = 300;
    private double backoffMultiplier = 2.0;
    private long retryScanMs = 60000;
    private String emailGatewayUrl;
    private String smsGatewayUrl;
    private String gatewayApiKey;
    private String fromEmail = "no-reply@revocart.local";
    private String fromSms = "REVOCART";
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 8000;

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = maxRetries;
    }

    public long getRetryIntervalSeconds() {
        return retryIntervalSeconds;
    }

    public void setRetryIntervalSeconds(long retryIntervalSeconds) {
        this.retryIntervalSeconds = retryIntervalSeconds;
    }

    public double getBackoffMultiplier() {
        return backoffMultiplier;
    }

    public void setBackoffMultiplier(double backoffMultiplier) {
        this.backoffMultiplier = backoffMultiplier;
    }

    public long getRetryScanMs() {
        return retryScanMs;
    }

    public void setRetryScanMs(long retryScanMs) {
        this.retryScanMs = retryScanMs;
    }

    public String getEmailGatewayUrl() {
        return emailGatewayUrl;
    }

    public void setEmailGatewayUrl(String emailGatewayUrl) {
        this.emailGatewayUrl = emailGatewayUrl;
    }

    public String getSmsGatewayUrl() {
        return smsGatewayUrl;
    }

    public void setSmsGatewayUrl(String smsGatewayUrl) {
        this.smsGatewayUrl = smsGatewayUrl;
    }

    public String getGatewayApiKey() {
        return gatewayApiKey;
    }

    public void setGatewayApiKey(String gatewayApiKey) {
        this.gatewayApiKey = gatewayApiKey;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }

    public String getFromSms() {
        return fromSms;
    }

    public void setFromSms(String fromSms) {
        this.fromSms = fromSms;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
