package vyshbuild.dto;

import vyshbuild.domain.Artifact;

public record ArtifactResponse(String originalFilename, long size, String checksum) {
    public static ArtifactResponse from(Artifact artifact) {
        return new ArtifactResponse(artifact.getOriginalFilename(), artifact.getSize(), artifact.getChecksum());
    }
}
