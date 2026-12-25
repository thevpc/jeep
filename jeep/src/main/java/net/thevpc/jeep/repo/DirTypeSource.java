package net.thevpc.jeep.repo;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Class files under a directory, such as {@code target/classes}. Nothing is cached: the
 * directory is consulted on every call, so the source follows a build that is still running
 * (the repository layer caches, and can be invalidated).
 */
public final class DirTypeSource implements JTypeSource {
    private final Path root;

    public DirTypeSource(File dir) {
        this.root = dir.toPath();
    }

    private Path classPath(String binaryName) {
        return root.resolve(binaryName.replace('.', File.separatorChar) + ".class");
    }

    private Path packagePath(String packageName) {
        return packageName.isEmpty() ? root : root.resolve(packageName.replace('.', File.separatorChar));
    }

    @Override
    public String id() {
        return "dir:" + root;
    }

    @Override
    public boolean contains(String binaryName) {
        return Files.isRegularFile(classPath(binaryName));
    }

    @Override
    public byte[] readClass(String binaryName) throws IOException {
        try {
            return Files.readAllBytes(classPath(binaryName));
        } catch (NoSuchFileException e) {
            return null;
        }
    }

    @Override
    public boolean hasPackage(String packageName) {
        return !listPackage(packageName).isEmpty();
    }

    @Override
    public Set<String> listPackage(String packageName) {
        Path dir = packagePath(packageName);
        if (!Files.isDirectory(dir)) {
            return Collections.emptySet();
        }
        Set<String> out = new HashSet<String>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.class")) {
            for (Path p : ds) {
                String n = p.getFileName().toString();
                n = n.substring(0, n.length() - 6);
                if (!n.equals("module-info") && !n.equals("package-info")) {
                    out.add(n);
                }
            }
        } catch (IOException e) {
            return Collections.emptySet();
        }
        return out;
    }

    @Override
    public Set<String> packages() {
        final Set<String> out = new HashSet<String>();
        if (!Files.isDirectory(root)) {
            return out;
        }
        try {
            Files.walkFileTree(root, new java.nio.file.SimpleFileVisitor<Path>() {
                @Override
                public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                    String n = file.getFileName().toString();
                    if (n.endsWith(".class") && !n.equals("module-info.class") && !n.equals("package-info.class")) {
                        Path parent = root.relativize(file).getParent();
                        out.add(parent == null ? "" : parent.toString().replace(File.separatorChar, '.'));
                    }
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            // return what was found
        }
        return out;
    }

    @Override
    public void close() {
    }

    @Override
    public String toString() {
        return id();
    }
}
