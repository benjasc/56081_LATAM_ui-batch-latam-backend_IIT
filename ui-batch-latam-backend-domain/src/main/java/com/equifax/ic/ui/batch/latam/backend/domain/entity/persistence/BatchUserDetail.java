package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "batch_user_detail", uniqueConstraints = {@UniqueConstraint(columnNames = {"batch_user_id",
        "batch_organization_id", "batch_orchestration_id"})})
@Getter
@Setter
public class BatchUserDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private BatchUser batchUser;

    @ManyToOne(fetch = FetchType.LAZY)
    private BatchOrganization batchOrganization;

    @ManyToOne(fetch = FetchType.LAZY)
    private BatchOrchestration batchOrchestration;

}
