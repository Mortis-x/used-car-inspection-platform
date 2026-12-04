package com.usedcar.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CarVerifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(CarVerifyApplication.class, args);
    }
}
