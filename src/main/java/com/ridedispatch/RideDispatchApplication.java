package com.ridedispatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RideDispatchApplication {

    public static void main(String[] args) {
        SpringApplication.run(RideDispatchApplication.class, args);
    }
}
