package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "batch_status")
@Getter
@Setter
public class BatchStatus {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "status_name")
    private String name;

    @Column(name = "status_code")
    private String code;

}
