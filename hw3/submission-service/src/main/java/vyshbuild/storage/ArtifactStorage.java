package vyshbuild.storage;

import vyshbuild.domain.Artifact;

import java.io.InputStream;

public interface ArtifactStorage {
    /**
     * Stores the artifact and returns its metadata.
     * The caller is responsible for closing the input stream.
     *
     * @param content the artifact content
     * @param originalFilename the original file name
     * @return the metadata of the stored artifact
     */
    Artifact save(InputStream content, String originalFilename);

    /**
     * Opens a stream for reading the stored artifact.
     * The caller is responsible for closing the returned stream.
     *
     * @param storageKey the artifact storage key
     * @return a stream containing the artifact content
     */
    InputStream open(String storageKey);

    /**
     * Deletes the stored artifact if it exists.
     *
     * @param storageKey the artifact storage key
     */
    void delete(String storageKey);
}
