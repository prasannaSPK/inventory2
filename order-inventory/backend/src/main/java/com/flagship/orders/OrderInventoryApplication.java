package com.flagship.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OrderInventoryApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderInventoryApplication.class, args);
    }
}
