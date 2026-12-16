package com.revocart.catalogsearch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CatalogSearchServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CatalogSearchServiceApplication.class, args);
    }
}
