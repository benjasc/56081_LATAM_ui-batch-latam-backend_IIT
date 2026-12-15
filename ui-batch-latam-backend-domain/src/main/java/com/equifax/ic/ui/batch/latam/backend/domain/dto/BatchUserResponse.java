package com.equifax.ic.ui.batch.latam.backend.domain.dto;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;

/**
 * Usuario con procesos en una organización y orquestación (selector "Un usuario" de la búsqueda).
 *
 * @param userId identificador del usuario (claim UserId del token)
 * @param name   nombre del usuario (claim name del token); puede ser null
 */
public record BatchUserResponse(String userId, String name) {
    public static BatchUserResponse from(BatchUser user) {
        return new BatchUserResponse(user.getUserId(), user.getName());
    }
}
