package com.setlistlab.rest;

import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** REST declares both queues before it can accept future submissions. */
@Configuration(proxyBeanMethods = false)
public class BrokerTopologyConfiguration {
    @Bean
    Queue analysisRequests() {
        return QueueBuilder.durable("analysis.requests").build();
    }

    @Bean
    Queue analysisEvents() {
        return QueueBuilder.durable("analysis.events").build();
    }

    @Bean
    ApplicationRunner declareQueues(AmqpAdmin amqpAdmin) {
        return args -> amqpAdmin.initialize();
    }
}
