package com.revocart.supportnotification.sms;

public interface SmsProvider {
    boolean isEnabled();
    void send(String phoneNumber, String message);
}