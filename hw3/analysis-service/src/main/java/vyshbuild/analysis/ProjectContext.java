package vyshbuild.analysis;

import java.util.List;

public record ProjectContext(List<ProjectFile> files, byte[] pomContent) {
    public ProjectContext {
        files = List.copyOf(files);
        pomContent = pomContent == null ? null : pomContent.clone();
    }

    @Override
    public byte[] pomContent() {
        return pomContent == null ? null : pomContent.clone();
    }

    public boolean isMavenProject() {
        return pomContent != null;
    }
}
