package com.setlistlab.messaging;

import com.rabbitmq.client.*;
import java.io.IOException;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;

/** Dedicated consumer connection: no automatic recovery or application retry loop. */
public final class ManualMessageConsumer implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(ManualMessageConsumer.class);
    private final Connection connection;

    @FunctionalInterface
    public interface Handler { void handle(Channel channel, Delivery delivery) throws IOException; }

    public ManualMessageConsumer(RabbitProperties properties, String queue, Handler handler) throws IOException, TimeoutException {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(properties.getHost());
        factory.setPort(properties.getPort());
        factory.setUsername(properties.getUsername());
        factory.setPassword(properties.getPassword());
        if (properties.getVirtualHost() != null) factory.setVirtualHost(properties.getVirtualHost());
        factory.setConnectionTimeout(5000);
        factory.setHandshakeTimeout(5000);
        factory.setAutomaticRecoveryEnabled(false);
        factory.setTopologyRecoveryEnabled(false);
        connection = factory.newConnection("setlist-lab:" + queue);
        try {
            Channel channel = connection.createChannel();
            channel.basicQos(1);
            channel.basicConsume(queue,false,(tag,delivery) -> {
                try { handler.handle(channel,delivery); }
                catch (Exception failure) {
                    log.error("Consumer stopped on {}; unacknowledged work remains eligible for redelivery ({})",queue,failure.getClass().getSimpleName());
                    close();
                }
            },tag -> { log.warn("Consumer cancelled on {}; restart the process when broker setup is ready",queue); close(); });
        } catch (IOException | RuntimeException failure) { close(); throw failure; }
    }

    @Override public void close() { connection.abort(); }
}
