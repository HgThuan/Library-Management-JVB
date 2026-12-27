package com.library.circulation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {"com.library.circulation", "com.library.common"})
@EnableScheduling
public class CirculationServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CirculationServiceApplication.class, args);
    }
}
