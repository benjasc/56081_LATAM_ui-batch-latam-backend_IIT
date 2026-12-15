package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "batch_output")
@Getter
@Setter
public class BatchOutput {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "output_name")
    private String outputName;

}
