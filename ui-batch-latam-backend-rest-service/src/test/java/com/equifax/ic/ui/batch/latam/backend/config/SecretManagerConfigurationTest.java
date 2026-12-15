package com.equifax.ic.ui.batch.latam.backend.config;

import com.equifax.ic.ui.batch.latam.backend.controller.MftController;
import com.google.api.gax.core.CredentialsProvider;
import com.google.api.gax.core.NoCredentialsProvider;
import com.google.cloud.secretmanager.v1.AccessSecretVersionResponse;
import com.google.cloud.secretmanager.v1.SecretManagerServiceClient;
import com.google.cloud.secretmanager.v1.SecretPayload;
import com.google.cloud.secretmanager.v1.SecretVersionName;
import com.google.cloud.spring.autoconfigure.secretmanager.GcpSecretManagerAutoConfiguration;
import com.google.cloud.spring.core.GcpProjectIdProvider;
import com.google.cloud.spring.secretmanager.SecretManagerPropertySource;
import com.google.cloud.spring.secretmanager.SecretManagerServiceClientFactory;
import com.google.cloud.spring.secretmanager.SecretManagerTemplate;
import com.google.protobuf.ByteString;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.oauth2.jwt.Jwt;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SecretManagerConfigurationTest {
    @Test
    void optInProfileEnablesRequiredConfigDataImportWithoutSecretMappings() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = new ClassPathResource("application-secretmanager.properties").getInputStream()) {
            properties.load(input);
        }
        assertThat(properties.getProperty("spring.config.import")).isEqualTo("sm@");
        assertThat(properties.getProperty("spring.cloud.gcp.core.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("spring.cloud.gcp.secretmanager.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("spring.cloud.gcp.secretmanager.allow-default-secret")).isEqualTo("false");
        assertThat(properties.getProperty("spring.cloud.gcp.secretmanager.project-id")).isNotBlank();
        assertThat(properties).doesNotContainKey("service.ic.files.api_key");
    }

    @Test
    void enabledIntegrationProvidesTemplateWithoutNeedingRealCredentialsInTests() {
        SecretManagerServiceClient client = mock(SecretManagerServiceClient.class);
        SecretManagerServiceClientFactory factory = mock(SecretManagerServiceClientFactory.class);
        when(factory.getClient(SecretManagerTemplate.GLOBAL_LOCATION)).thenReturn(client);
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(GcpSecretManagerAutoConfiguration.class))
                .withPropertyValues("spring.cloud.gcp.secretmanager.enabled=true",
                        "spring.cloud.gcp.secretmanager.project-id=test-project")
                .withBean(CredentialsProvider.class, NoCredentialsProvider::create)
                .withBean(GcpProjectIdProvider.class, () -> () -> "core-test-project")
                .withBean(SecretManagerServiceClient.class, () -> client)
                .withBean(SecretManagerServiceClientFactory.class, () -> factory)
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(SecretManagerTemplate.class);
                    assertThat(context.getBean(SecretManagerTemplate.class).getProjectId()).isEqualTo("test-project");
                });
    }

    @Test
    void existingValueConsumerResolvesSecretReference() {
        SecretManagerServiceClient client = mock(SecretManagerServiceClient.class);
        SecretVersionName version = SecretVersionName.of("test-project", "mft-test-key", "latest");
        when(client.accessSecretVersion(version)).thenReturn(AccessSecretVersionResponse.newBuilder()
                .setPayload(SecretPayload.newBuilder().setData(ByteString.copyFromUtf8("fake-test-key")))
                .build());
        SecretManagerTemplate template = new SecretManagerTemplate(client, () -> "test-project");
        new ApplicationContextRunner()
                .withUserConfiguration(MftController.class)
                .withPropertyValues("service.ic.files.api_key=${sm@mft-test-key}")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SecretManagerPropertySource("test-secret-manager", template, () -> "test-project")))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").claim("sub", "test").build();
                    assertThat(context.getBean(MftController.class).getApiKey(jwt).getBody()).isEqualTo("fake-test-key");
                    verify(client).accessSecretVersion(version);
                });
    }

    @Test
    void unavailableSecretFailsPropertyResolutionInsteadOfReturningDefaultKey() {
        SecretManagerServiceClient client = mock(SecretManagerServiceClient.class);
        SecretVersionName version = SecretVersionName.of("test-project", "mft-test-key", "latest");
        when(client.accessSecretVersion(version)).thenThrow(new IllegalStateException("Secret access failed"));
        SecretManagerTemplate template = new SecretManagerTemplate(client, () -> "test-project");
        new ApplicationContextRunner()
                .withUserConfiguration(MftController.class)
                .withPropertyValues("service.ic.files.api_key=${sm@mft-test-key}")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SecretManagerPropertySource("test-secret-manager", template, () -> "test-project")))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalStateException.class);
                    assertThat(context.getStartupFailure()).hasRootCauseMessage("Secret access failed");
                });
    }
}
