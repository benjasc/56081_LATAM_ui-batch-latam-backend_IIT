package com.equifax.ic.ui.batch.latam.backend.domain.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class Organization {
    private String name;
    private List<Orchestration> orchestrations = new ArrayList<>();

    public Organization(String name) {
        this.name = name;
    }
}
