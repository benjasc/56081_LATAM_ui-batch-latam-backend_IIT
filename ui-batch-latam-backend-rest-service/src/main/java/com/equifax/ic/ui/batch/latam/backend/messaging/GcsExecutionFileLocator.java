package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.Storage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class GcsExecutionFileLocator implements ExecutionFileLocator {
    private final ObjectProvider<Storage> storage;

    public GcsExecutionFileLocator(ObjectProvider<Storage> storage) {
        this.storage = storage;
    }

    @Override
    public List<String> inboundFileNames(String bucket, String prefix) {
        Storage client = storage.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("Google Cloud Storage is not configured");
        }
        List<String> names = new ArrayList<>();
        for (Blob blob : client.list(bucket, Storage.BlobListOption.prefix(prefix),
                Storage.BlobListOption.currentDirectory()).iterateAll()) {
            String name = blob.getName();
            if (!name.endsWith("/")) {
                names.add(name.substring(name.lastIndexOf('/') + 1));
            }
        }
        return names;
    }
}
