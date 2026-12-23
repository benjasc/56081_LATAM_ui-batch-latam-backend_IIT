package com.equifax.ic.ui.batch.latam.backend.config;

import com.netflix.appinfo.EurekaInstanceConfig;
import com.netflix.discovery.EurekaClient;
import com.netflix.discovery.EurekaClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.application.name=ui-batch-latam-backend",
        "eureka.client.enabled=true",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false",
        "eureka.client.serviceUrl.defaultZone=https://eureka.example.test/eureka-server-war/eureka/",
        "eureka.instance.hostname=backend.example.test",
        "eureka.instance.secure-port=443",
        "eureka.instance.secure-port-enabled=true",
        "eureka.instance.non-secure-port-enabled=false"
})
class EurekaConfigurationTest {

    @Autowired
    private EurekaClient client;

    @Autowired
    private EurekaClientConfig clientConfig;

    @Autowired
    private EurekaInstanceConfig instanceConfig;

    @Test
    void externalEnablementCreatesClientAndLoadsDefaultZone() {
        assertThat(client).isNotNull();
        assertThat(clientConfig.getEurekaServerServiceUrls("defaultZone"))
                .containsExactly("https://eureka.example.test/eureka-server-war/eureka/");
        assertThat(clientConfig.shouldRegisterWithEureka()).isFalse();
        assertThat(clientConfig.shouldFetchRegistry()).isFalse();
    }

    @Test
    void advertisesConfiguredHttpsIngressInsteadOfContainerPort() {
        assertThat(instanceConfig.getAppname()).isEqualTo("ui-batch-latam-backend");
        assertThat(instanceConfig.getHostName(false)).isEqualTo("backend.example.test");
        assertThat(instanceConfig.getSecurePort()).isEqualTo(443);
        assertThat(instanceConfig.getSecurePortEnabled()).isTrue();
        assertThat(instanceConfig.isNonSecurePortEnabled()).isFalse();
    }
}
