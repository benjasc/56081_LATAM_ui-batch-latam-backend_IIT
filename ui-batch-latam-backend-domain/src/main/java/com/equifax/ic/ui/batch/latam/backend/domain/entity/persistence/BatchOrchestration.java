package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "batch_orchestration")
@Getter
@Setter
public class BatchOrchestration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "orchestration_name")
    private String name;

}
