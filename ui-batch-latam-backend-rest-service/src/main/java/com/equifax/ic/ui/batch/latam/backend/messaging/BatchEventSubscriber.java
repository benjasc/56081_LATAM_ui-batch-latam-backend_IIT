package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.google.cloud.pubsub.v1.Subscriber;
import com.google.cloud.spring.pubsub.core.subscriber.PubSubSubscriberTemplate;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.pubsub.v1.PubsubMessage;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.cloud.gcp.pubsub.enabled", havingValue = "true", matchIfMissing = true)
public class BatchEventSubscriber {

    private static final Logger LOGGER = LoggerFactory.getLogger(BatchEventSubscriber.class);

    private final PubSubSubscriberTemplate subscriberTemplate;
    private final BatchEventParser parser;
    private final BatchEventProcessor processor;
    private final String subscription;
    private Subscriber subscriber;

    public BatchEventSubscriber(PubSubSubscriberTemplate subscriberTemplate, BatchEventParser parser,
                                BatchEventProcessor processor,
                                @Value("${spring.cloud.gcp.first-subscription}") String subscription) {
        this.subscriberTemplate = subscriberTemplate;
        this.parser = parser;
        this.processor = processor;
        this.subscription = subscription;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void subscribe() {
        LOGGER.info("Subscribing to Pub/Sub subscription {}", subscription);
        subscriber = subscriberTemplate.subscribe(subscription, this::handleMessage);
    }

    void handleMessage(BasicAcknowledgeablePubsubMessage message) {
        PubsubMessage pubsubMessage = message.getPubsubMessage();
        String messageId = pubsubMessage.getMessageId();
        BatchEvent event;
        try {
            event = parser.parse(messageId, pubsubMessage.getAttributesMap(), pubsubMessage.getData().toStringUtf8());
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("Discarding Pub/Sub message {}: {}", messageId, exception.getMessage());
            message.ack();
            return;
        }
        try {
            BatchEventProcessor.Outcome outcome = processor.process(event);
            LOGGER.info("Pub/Sub message {} ({}, {}, instance {}) -> {}", messageId, event.type(),
                    event.processType(), event.instanceId(), outcome);
            message.ack();
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to process Pub/Sub message {} ({}); it will be redelivered", messageId,
                    event.type(), exception);
            message.nack();
        }
    }

    @PreDestroy
    public void stop() {
        if (subscriber != null) {
            subscriber.stopAsync();
        }
    }
}
