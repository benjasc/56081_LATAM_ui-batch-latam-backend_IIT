package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;

import java.util.Date;

@Entity
@Table(name = "batch_process_detail")
@Getter
@Setter
public class BatchProcessDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", unique = true)
    private String eventId;

    @Column(name = "instance_id")
    private String instanceId;

    @Column(name = "process_type")
    private String processType;

    @Column(name = "message",columnDefinition = "TEXT")
    private String message;

    @Column(name = "type")
    private String type;

    @Column(name = "created_at")
    private Date createdAt;

    @ManyToOne(fetch = FetchType.EAGER)
    private BatchProcess batchProcess;

}
