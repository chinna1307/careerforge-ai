package com.careerforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.careerforge", "com.example.ats"})
public class CareerForgeAiApplication {
    public static void main(String[] args) {
        SpringApplication.run(CareerForgeAiApplication.class, args);
    }
}
