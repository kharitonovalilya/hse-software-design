package vyshbuild.analysis;

import org.springframework.stereotype.Component;
import vyshbuild.exception.ArtifactReadException;
import vyshbuild.exception.InvalidArchiveException;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

@Component
public class ArchiveReader {
    private static final int MAX_ENTRIES = 5_000;
    private static final long MAX_UNCOMPRESSED_BYTES = 100L * 1024 * 1024;
    private static final int MAX_POM_BYTES = 1024 * 1024;
    private static final int MAX_RETAINED_POM_BYTES = 4 * MAX_POM_BYTES;
    private static final String POM_NAME = "pom.xml";

    public ProjectContext read(InputStream input) {
        Objects.requireNonNull(input, "input");
        try (ZipInputStream zip = new ZipInputStream(artifactStream(input))) {
            return readEntries(zip);
        } catch (ZipException | EOFException exception) {
            throw new InvalidArchiveException("The ZIP archive is damaged or unsupported", exception);
        } catch (IOException exception) {
            throw new ArtifactReadException(exception);
        }
    }

    private ProjectContext readEntries(ZipInputStream zip) throws IOException {
        List<ProjectFile> files = new ArrayList<>();
        Set<String> filePaths = new HashSet<>();
        Map<String, byte[]> poms = new HashMap<>();
        byte[] buffer = new byte[8192];
        int entries = 0;
        long totalBytes = 0;
        int retainedPomBytes = 0;

        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            if (++entries > MAX_ENTRIES) {
                throw new InvalidArchiveException("The ZIP archive contains more than 5000 entries");
            }
            String path = entry.getName();
            if (!entry.isDirectory() && !filePaths.add(path)) {
                throw new InvalidArchiveException("The ZIP archive contains a duplicate file path");
            }
            ByteArrayOutputStream pom = !entry.isDirectory() && isPomCandidate(path)
                    ? new ByteArrayOutputStream() : null;
            long fileBytes = 0;
            int read;
            while ((read = zip.read(buffer)) != -1) {
                fileBytes += read;
                totalBytes += read;
                if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                    throw new InvalidArchiveException("The unpacked ZIP archive exceeds 100 MiB");
                }
                if (pom != null) {
                    if (fileBytes > MAX_POM_BYTES) {
                        throw new InvalidArchiveException("A potential root pom.xml exceeds 1 MiB");
                    }
                    if (retainedPomBytes + fileBytes > MAX_RETAINED_POM_BYTES) {
                        throw new InvalidArchiveException("Potential root pom.xml files exceed 4 MiB in total");
                    }
                    pom.write(buffer, 0, read);
                }
            }

            if (!entry.isDirectory()) {
                files.add(new ProjectFile(path, fileBytes));
            }
            if (pom != null) {
                poms.put(path, pom.toByteArray());
                retainedPomBytes += pom.size();
            }
        }

        if (entries == 0) {
            throw new InvalidArchiveException("The input is not a ZIP archive with entries");
        }
        return projectContext(files, poms);
    }

    private boolean isPomCandidate(String path) {
        int slash = path.indexOf('/');
        return POM_NAME.equals(path) || (slash > 0 && path.substring(slash + 1).equals(POM_NAME));
    }

    private ProjectContext projectContext(List<ProjectFile> files, Map<String, byte[]> poms) {
        String prefix = commonDirectory(files);
        if (prefix.isEmpty()) {
            return new ProjectContext(files, poms.get(POM_NAME));
        }

        List<ProjectFile> relativeFiles = new ArrayList<>(files.size());
        for (ProjectFile file : files) {
            relativeFiles.add(new ProjectFile(file.path().substring(prefix.length()), file.size()));
        }
        return new ProjectContext(relativeFiles, poms.get(prefix + POM_NAME));
    }

    private String commonDirectory(List<ProjectFile> files) {
        if (files.isEmpty()) {
            return "";
        }
        String firstPath = files.getFirst().path();
        int slash = firstPath.indexOf('/');
        if (slash <= 0) {
            return "";
        }

        String prefix = firstPath.substring(0, slash + 1);
        for (ProjectFile file : files) {
            if (!file.path().startsWith(prefix)) {
                return "";
            }
        }
        return prefix;
    }

    private InputStream artifactStream(InputStream input) {
        return new FilterInputStream(input) {
            @Override
            public int read() {
                try {
                    return in.read();
                } catch (IOException exception) {
                    throw new ArtifactReadException(exception);
                }
            }

            @Override
            public int read(byte[] bytes, int offset, int length) {
                try {
                    return in.read(bytes, offset, length);
                } catch (IOException exception) {
                    throw new ArtifactReadException(exception);
                }
            }

            @Override
            public void close() {
                try {
                    in.close();
                } catch (IOException exception) {
                    throw new ArtifactReadException(exception);
                }
            }
        };
    }
}
