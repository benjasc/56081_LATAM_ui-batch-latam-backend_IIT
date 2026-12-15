package com.equifax.ic.ui.batch.latam.backend.service;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Organization;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;

import java.util.List;


public interface OrganizationService {
    List<Organization> processingOrganizations() throws InterconnectInternalException;
}
