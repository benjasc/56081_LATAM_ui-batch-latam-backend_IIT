package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Entity
@Table(name = "batch_process")
@Getter
@Setter
public class BatchProcess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_process")
    private String fileProcess;

    @Column(name = "process_date")
    @JsonFormat(pattern = "dd-MM-yyyy hh:mm:ss", timezone = "UTC")
    private Date processDate;

    @Column(name = "created_at")
    @JsonFormat(pattern = "dd-MM-yyyy hh:mm:ss", timezone = "UTC")
    private Date createdAt;

    @Column(name = "records_quantity")
    private Integer recordsQuantity;

    @Column(name = "unique_file_name", unique = true)
    private String uniqueFileName;

    @Column(name = "input_validation_instance_id", unique = true)
    private String inputValidationInstanceId;

    @Column(name = "batch_instance_id", unique = true)
    private String batchInstanceId;

    @Column(name = "status_updated_at")
    private Date statusUpdatedAt;

    @ManyToOne(fetch = FetchType.EAGER)
    private BatchStatus batchStatus;

    @OneToMany(mappedBy = "process")
    private List<BatchOutputResult> batchOutputResults;

    @ManyToOne(fetch = FetchType.LAZY)
    private BatchUserDetail batchUserDetail;

    @Column(name = "has_errors")
    private Boolean hasErrors;

    @Column(name = "error_filename")
    private String errorFilename;

    @Column(name = "has_success")
    private Boolean hasSuccess;

    @Column(name = "success_filename")
    private String successFilename;

    @Column(name = "process_end_date")
    @JsonFormat(pattern = "dd-MM-yyyy hh:mm:ss", timezone = "UTC")
    private Date processEndDate;

    public BatchProcess() {
        this.batchOutputResults = new ArrayList<>();
    }

}
