package com.revocart.supportnotification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SupportNotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SupportNotificationServiceApplication.class, args);
    }
}
