    package com.equifax.ic.ui.batch.latam.backend.service;

/**
 * Method to fetch a Pingid token
 */
public interface TokenObtainerService {

    /**
     * Fetches an Access Token.
     *
     * @return The access token as String.
     */
    String getAccessToken();

}
