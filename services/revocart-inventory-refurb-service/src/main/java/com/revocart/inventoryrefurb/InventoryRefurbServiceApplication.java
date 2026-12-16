package com.revocart.inventoryrefurb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class InventoryRefurbServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryRefurbServiceApplication.class, args);
    }
}
