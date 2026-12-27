package com.library.fine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.library.fine", "com.library.common"})
public class FineServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(FineServiceApplication.class, args);
    }
}
