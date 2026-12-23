package com.equifax.ic.ui.batch.latam.backend.config;

import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessService;
import com.google.cloud.pubsub.v1.Subscriber;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.google.cloud.spring.pubsub.integration.AckMode;
import com.google.cloud.spring.pubsub.integration.inbound.PubSubInboundChannelAdapter;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.cloud.spring.pubsub.support.GcpPubSubHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class PubSubConfigurationTest {
    private final BatchProcessService service = mock(BatchProcessService.class);
    private final PubSubTemplate template = mock(PubSubTemplate.class);
    private final BasicAcknowledgeablePubsubMessage original = mock(BasicAcknowledgeablePubsubMessage.class);

    @Test
    void disabledListenerDoesNotRequireSubscriptionOrCloudBeans() {
        new ApplicationContextRunner().withUserConfiguration(PubSubConfiguration.class).run(context -> {
            assertThat(context).hasNotFailed().doesNotHaveBean(PubSubConfiguration.class)
                    .doesNotHaveBean(PubSubInboundChannelAdapter.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", ""})
    void listenerRequiresExplicitEnablement(String enabled) {
        new ApplicationContextRunner().withUserConfiguration(PubSubConfiguration.class)
                .withPropertyValues("bean.pubsubConfiguration.enable=" + enabled)
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(PubSubConfiguration.class)
                        .doesNotHaveBean(PubSubInboundChannelAdapter.class));
    }

    @Test
    void enabledListenerLogsUtf8PayloadThenAcknowledges(CapturedOutput output) {
        String payload = "{\n\"value\":\"ma\u00f1ana\", \"path\":\"a\\\\b\"\r\n}";
        doCallRealMethod().when(service).pubsubEvent(any());
        when(original.ack()).thenReturn(CompletableFuture.completedFuture(null));
        enabledContext().run(context -> {
            assertThat(context).hasNotFailed();
            PubSubInboundChannelAdapter adapter = context.getBean(PubSubInboundChannelAdapter.class);
            assertThat(adapter.getAckMode()).isEqualTo(AckMode.MANUAL);
            assertThat(adapter.getPayloadType()).isEqualTo(byte[].class);
            verify(template).subscribeAndConvert(eq("inspection"), any(), eq(byte[].class));

            context.getBean("pubsubInputChannel", MessageChannel.class).send(MessageBuilder
                    .withPayload(payload.getBytes(StandardCharsets.UTF_8))
                    .setHeader(GcpPubSubHeaders.ORIGINAL_MESSAGE, original).build());

            var order = inOrder(service, original);
            order.verify(service).pubsubEvent(payload);
            order.verify(original).ack();
            verify(original, never()).nack();
            assertThat(output.getOut()).contains("Pub/Sub message received. Payload: "
                    + payload.replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n"));
        });
    }

    @Test
    void handlerFailureDoesNotAcknowledgeMessage() {
        doThrow(new IllegalStateException("Inspection failed")).when(service).pubsubEvent(any());
        enabledContext().run(context -> {
            assertThat(context).hasNotFailed();
            assertThatThrownBy(() -> context.getBean("pubsubInputChannel", MessageChannel.class)
                    .send(MessageBuilder.withPayload("test".getBytes(StandardCharsets.UTF_8))
                            .setHeader(GcpPubSubHeaders.ORIGINAL_MESSAGE, original).build()))
                    .hasRootCauseMessage("Inspection failed");
            verify(original, never()).ack();
        });
    }

    @Test
    void missingOriginalHeaderDoesNotInvokeService() {
        enabledContext().run(context -> {
            assertThat(context).hasNotFailed();
            assertThatThrownBy(() -> context.getBean("pubsubInputChannel", MessageChannel.class)
                    .send(MessageBuilder.withPayload(new byte[0]).build()))
                    .hasRootCauseMessage("Pub/Sub original message header is required");
            verifyNoInteractions(service);
        });
    }

    @Test
    void acknowledgementFailuresAreReported(CapturedOutput output) {
        when(original.ack()).thenReturn(CompletableFuture.failedFuture(
                new IllegalStateException("Acknowledgement unavailable")));
        enabledContext().run(context -> {
            assertThat(context).hasNotFailed();
            context.getBean("pubsubInputChannel", MessageChannel.class)
                    .send(MessageBuilder.withPayload("test".getBytes(StandardCharsets.UTF_8))
                            .setHeader(GcpPubSubHeaders.ORIGINAL_MESSAGE, original).build());
            assertThat(output.getOut()).contains("Pub/Sub message acknowledgement failed")
                    .contains("Acknowledgement unavailable");
        });
    }

    @Test
    void blankSubscriptionFailsStartup() {
        new ApplicationContextRunner().withUserConfiguration(PubSubConfiguration.class)
                .withPropertyValues("bean.pubsubConfiguration.enable=true",
                        "spring.cloud.gcp.pubsub.projectId=test-project",
                        "spring.cloud.gcp.firstSubscription= ")
                .withBean(BatchProcessService.class, () -> service)
                .withBean(PubSubTemplate.class, () -> template)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("spring.cloud.gcp.firstSubscription must not be blank");
                    verifyNoInteractions(template);
                });
    }

    @Test
    void listenerStartsWithExplicitTestProjectAndSubscription() {
        enabledContext().run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(PubSubInboundChannelAdapter.class);
            assertThat(context.getEnvironment().getProperty("spring.cloud.gcp.pubsub.projectId"))
                    .isEqualTo("test-project");
            assertThat(context.getEnvironment().getProperty("spring.cloud.gcp.firstSubscription"))
                    .isEqualTo("inspection");
            verify(template).subscribeAndConvert(eq("inspection"), any(), eq(byte[].class));
        });
    }

    private ApplicationContextRunner enabledContext() {
        when(template.subscribeAndConvert(eq("inspection"), any(), eq(byte[].class)))
                .thenReturn(mock(Subscriber.class));
        return new ApplicationContextRunner().withUserConfiguration(PubSubConfiguration.class)
                .withPropertyValues("bean.pubsubConfiguration.enable=true",
                        "spring.cloud.gcp.pubsub.projectId=test-project",
                        "spring.cloud.gcp.firstSubscription=inspection")
                .withBean(BatchProcessService.class, () -> service)
                .withBean(PubSubTemplate.class, () -> template);
    }
}
