package com.sharpchf.idc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class IdcApplication {
    public static void main(String[] args) {
        SpringApplication.run(IdcApplication.class, args);
    }
}
