package com.seatrush.common.messaging;

import com.seatrush.common.events.Topics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.stream.Stream;

@Configuration
@EnableScheduling
class MessagingConfig {

    @Bean
    KafkaAdmin.NewTopics topics() {
        return new KafkaAdmin.NewTopics(Stream.of(Topics.EVENTS, Topics.BOOKINGS, Topics.PAYMENTS)
                .flatMap(topic -> Stream.of(topic, topic + "-dlt"))
                .map(name -> TopicBuilder.name(name).partitions(3).replicas(1).build())
                .toArray(org.apache.kafka.clients.admin.NewTopic[]::new));
    }

    /** Retries a failing message with backoff, then parks it on "topic-dlt" so it cannot block the partition. */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template) {
        var backOff = new ExponentialBackOffWithMaxRetries(4);
        backOff.setInitialInterval(500);
        backOff.setMultiplier(3);
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), backOff);
    }
}
