package com.equifax.ic.ui.batch.latam.backend.messaging;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Where the processing platform stores the files of each execution.
 */
@Component
@ConfigurationProperties(prefix = "batch.events")
@Getter
@Setter
public class BatchEventProperties {
    private String bucketTemplate = "ca-gbp-{buCode}-input-beta";
    private String inboundPathTemplate =
            "softbackup/internal/{organization}/{orchestration}/execution/{instanceId}/inbound/";
    private String inputValidationSuffix = "-iv";

    public String bucket(String buCode) {
        return bucketTemplate.replace("{buCode}", buCode);
    }

    public String inboundPath(String organization, String orchestration, String instanceId) {
        return inboundPathTemplate.replace("{organization}", organization)
                .replace("{orchestration}", orchestration)
                .replace("{instanceId}", instanceId);
    }
}
