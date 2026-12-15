package com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;
import lombok.AccessLevel;

import java.util.Date;

@Entity
@Table(name = "batch_user")
@Getter
@Setter
public class BatchUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_name")
    private String name;

    @Column(name = "last_access")
    private Date lastAccess;

    @Column(name = "is_admin")
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private Boolean isAdmin;

    @Column(name = "userId")
    private String userId;

    public Boolean getAdmin() {
        return isAdmin;
    }

    public void setAdmin(Boolean admin) {
        isAdmin = admin;
    }

}
