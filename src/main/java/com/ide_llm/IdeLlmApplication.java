package com.ide_llm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.ide_llm")
public class IdeLlmApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdeLlmApplication.class, args);
    }
}
