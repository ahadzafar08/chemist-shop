package com.chemistshop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ChemistShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChemistShopApplication.class, args);
    }
}
