package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "batch_output_result")
@IdClass(BatchOutputResultId.class)
@Getter
@Setter
public class BatchOutputResult {

    @Id
    @ManyToOne
    private BatchOutput output;

    @Id
    @ManyToOne
    private BatchProcess process;

    @Column(name = "records_quantity")
    private Integer records_quantity;

}
