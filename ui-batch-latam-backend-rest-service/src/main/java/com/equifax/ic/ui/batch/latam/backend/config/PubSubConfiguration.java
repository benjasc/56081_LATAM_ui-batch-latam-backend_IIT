package com.equifax.ic.ui.batch.latam.backend.config;

import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessService;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.cloud.spring.pubsub.integration.AckMode;
import com.google.cloud.spring.pubsub.integration.inbound.PubSubInboundChannelAdapter;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.cloud.spring.pubsub.support.GcpPubSubHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.config.EnableIntegration;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.util.Assert;

import java.nio.charset.StandardCharsets;

@Configuration
@EnableIntegration
@ConditionalOnProperty(name = "bean.pubsubConfiguration.enable", havingValue = "true")
public class PubSubConfiguration {
    private static final Logger LOGGER = LoggerFactory.getLogger(PubSubConfiguration.class);

    private final String firstSubscription;
    private final BatchProcessService processService;

    public PubSubConfiguration(@Value("${spring.cloud.gcp.firstSubscription}") String firstSubscription,
                               BatchProcessService processService) {
        Assert.hasText(firstSubscription, "spring.cloud.gcp.firstSubscription must not be blank");
        this.firstSubscription = firstSubscription;
        this.processService = processService;
    }

    @Bean
    public PubSubInboundChannelAdapter firstMessageChannelAdapter(
            @Qualifier("pubsubInputChannel") MessageChannel inputChannel, PubSubTemplate pubSubTemplate) {
        PubSubInboundChannelAdapter adapter = new PubSubInboundChannelAdapter(pubSubTemplate, firstSubscription);
        adapter.setOutputChannel(inputChannel);
        adapter.setPayloadType(byte[].class);
        adapter.setAckMode(AckMode.MANUAL);
        return adapter;
    }

    @Bean
    public MessageChannel pubsubInputChannel() {
        return new DirectChannel();
    }

    @Bean
    @ServiceActivator(inputChannel = "pubsubInputChannel")
    public MessageHandler messageReceiver() {
        return message -> {
            BasicAcknowledgeablePubsubMessage originalMessage = message.getHeaders()
                    .get(GcpPubSubHeaders.ORIGINAL_MESSAGE, BasicAcknowledgeablePubsubMessage.class);
            Assert.state(originalMessage != null, "Pub/Sub original message header is required");
            Assert.isInstanceOf(byte[].class, message.getPayload(), "Pub/Sub payload must be a byte array");
            processService.pubsubEvent(new String((byte[]) message.getPayload(), StandardCharsets.UTF_8));
            originalMessage.ack().whenComplete((unused, failure) -> {
                if (failure != null) {
                    LOGGER.error("Pub/Sub message acknowledgement failed", failure);
                }
            });
        };
    }
}
