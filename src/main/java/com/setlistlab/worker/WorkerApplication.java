package com.setlistlab.worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import com.setlistlab.messaging.MessagingConfiguration;

/** Independently launched non-web process; analysis consumers come later. */
@SpringBootApplication
@Import(MessagingConfiguration.class)
public class WorkerApplication {
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(WorkerApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setAdditionalProfiles("worker");
        application.run(args);
    }
}
