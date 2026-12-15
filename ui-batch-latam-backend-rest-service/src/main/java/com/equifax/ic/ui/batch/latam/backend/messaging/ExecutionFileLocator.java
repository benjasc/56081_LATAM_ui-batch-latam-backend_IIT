package com.equifax.ic.ui.batch.latam.backend.messaging;

import java.util.List;

/**
 * Lists the files an execution received in its inbound folder.
 */
public interface ExecutionFileLocator {
    /**
     * @return the file names (without folder) directly under {@code prefix}
     */
    List<String> inboundFileNames(String bucket, String prefix);
}
