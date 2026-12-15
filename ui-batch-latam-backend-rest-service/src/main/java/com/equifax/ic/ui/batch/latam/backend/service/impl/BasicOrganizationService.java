package com.equifax.ic.ui.batch.latam.backend.service.impl;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Organization;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.equifax.ic.ui.batch.latam.backend.client.ConfiguratorClient;
import com.equifax.ic.ui.batch.latam.backend.security.InfoAuthExtractor;
import com.equifax.ic.ui.batch.latam.backend.service.OrganizationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class BasicOrganizationService implements OrganizationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BasicOrganizationService.class);

    private final InfoAuthExtractor infoAuthExtractor;
    private final ConfiguratorClient configuratorClient;

    public BasicOrganizationService(InfoAuthExtractor infoAuthExtractor, ConfiguratorClient configuratorClient) {
        this.infoAuthExtractor = infoAuthExtractor;
        this.configuratorClient = configuratorClient;
    }

    @Override
    public List<Organization> processingOrganizations() throws InterconnectInternalException {
        LOGGER.info("[ORGANIZATIONS] Getting the organizations.");
        List<Organization> organizations = infoAuthExtractor.getOrganizations().stream()
                .map(Organization::new)
                .collect(Collectors.toList());
        if (!organizations.isEmpty()) {
            String accessToken = configuratorClient.getAccessToken();
            for (Organization organization : organizations) {
                organization.setOrchestrations(configuratorClient.getOrchestrations(organization.getName(), accessToken));
            }
        }
        return organizations;
    }
}
