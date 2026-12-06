package vyshbuild.exception;

import java.io.IOException;

public class ArtifactReadException extends RuntimeException {
    public ArtifactReadException(IOException cause) {
        super("Could not read the artifact stream", cause);
    }
}
