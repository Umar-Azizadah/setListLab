package com.setlistlab.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class MessagingConfiguration {
    @Bean WireCodec wireCodec() { return new WireCodec(); }
    @Bean ConfirmedMessagePublisher confirmedMessagePublisher(RabbitTemplate template,
            @Value("${setlistlab.broker.confirmation-timeout-ms:5000}") long timeout) {
        return new ConfirmedMessagePublisher(template,timeout);
    }
}
