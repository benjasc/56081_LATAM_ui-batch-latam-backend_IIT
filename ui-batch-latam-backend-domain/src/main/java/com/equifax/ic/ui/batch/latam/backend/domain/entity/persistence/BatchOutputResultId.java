package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;
import java.util.Objects;

@Getter
@Setter
public class BatchOutputResultId implements Serializable {

    private Long output;
    private Long process;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BatchOutputResultId that = (BatchOutputResultId) o;
        return Objects.equals(output, that.output) && Objects.equals(process, that.process);
    }

    @Override
    public int hashCode() {
        return Objects.hash(output, process);
    }
}
