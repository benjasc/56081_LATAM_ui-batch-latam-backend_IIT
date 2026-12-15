package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.google.cloud.spring.pubsub.core.subscriber.PubSubSubscriberTemplate;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BatchEventSubscriberTest {
    private static final String PAYLOAD = """
            {"id":"e1","type":"gbp.core.event.email.job.start","data":{"instanceId":"1-a",
            "metadata":{"dagName":"org_orch_dag","processType":"batchProcess"}}}""";

    private final BatchEventProcessor processor = mock(BatchEventProcessor.class);
    private final BatchEventSubscriber subscriber = new BatchEventSubscriber(mock(PubSubSubscriberTemplate.class),
            new BatchEventParser(), processor, "subscription");

    @Test
    void acknowledgesProcessedMessages() {
        when(processor.process(any())).thenReturn(BatchEventProcessor.Outcome.APPLIED);
        BasicAcknowledgeablePubsubMessage message = message(PAYLOAD);
        subscriber.handleMessage(message);
        verify(message).ack();
    }

    @Test
    void acknowledgesAndDiscardsMalformedMessages() {
        BasicAcknowledgeablePubsubMessage message = message("not json");
        subscriber.handleMessage(message);
        verify(message).ack();
        verify(processor, never()).process(any());
    }

    @Test
    void nacksMessagesThatFailToProcess() {
        when(processor.process(any())).thenThrow(new IllegalStateException("bucket unavailable"));
        BasicAcknowledgeablePubsubMessage message = message(PAYLOAD);
        subscriber.handleMessage(message);
        verify(message).nack();
        verify(message, never()).ack();
    }

    private static BasicAcknowledgeablePubsubMessage message(String payload) {
        BasicAcknowledgeablePubsubMessage message = mock(BasicAcknowledgeablePubsubMessage.class);
        when(message.getPubsubMessage()).thenReturn(PubsubMessage.newBuilder().setMessageId("m1")
                .setData(ByteString.copyFromUtf8(payload)).build());
        return message;
    }
}
