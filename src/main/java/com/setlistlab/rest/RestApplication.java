package com.setlistlab.rest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** HTTP process; component scanning stays inside the REST package. */
@SpringBootApplication
public class RestApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(RestApplication.class);
        application.setAdditionalProfiles("rest");
        application.run(args);
    }
}
