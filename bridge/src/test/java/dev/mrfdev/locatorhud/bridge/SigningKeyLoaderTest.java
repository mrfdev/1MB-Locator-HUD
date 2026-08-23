package dev.mrfdev.locatorhud.bridge;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SigningKeyLoaderTest {
    @TempDir
    private Path tempDirectory;

    @Test
    void acceptsOnlyLocationsExternalToServersRepositoriesAndBuildTrees() throws Exception {
        Path serverRoot = Files.createDirectories(tempDirectory.resolve("server"));
        Path externalKey = createKey(tempDirectory.resolve("secrets/key.pk8"));
        assertDoesNotThrow(() -> SigningKeyLoader.validateExternalLocation(externalKey, serverRoot));

        Path serverKey = createKey(serverRoot.resolve("plugins/key.pk8"));
        assertThrows(
                SigningKeyLoader.KeyLoadException.class,
                () -> SigningKeyLoader.validateExternalLocation(serverKey, serverRoot));

        try {
            Path physicalServerRoot = Files.createDirectories(
                    tempDirectory.resolve("physical-server"));
            Path linkedServerRoot = tempDirectory.resolve("linked-server");
            Files.createSymbolicLink(linkedServerRoot, physicalServerRoot);
            Path keyBehindServerSymlink = createKey(physicalServerRoot.resolve("key.pk8"));
            assertThrows(
                    SigningKeyLoader.KeyLoadException.class,
                    () -> SigningKeyLoader.validateExternalLocation(
                            keyBehindServerSymlink,
                            linkedServerRoot));
        } catch (UnsupportedOperationException | IOException | SecurityException ignored) {
            // Some Windows and sandboxed filesystems do not permit test-created symlinks.
        }

        Path repository = Files.createDirectories(tempDirectory.resolve("repository"));
        Files.createDirectory(repository.resolve(".git"));
        Path repositoryKey = createKey(repository.resolve("secrets/key.pk8"));
        assertThrows(
                SigningKeyLoader.KeyLoadException.class,
                () -> SigningKeyLoader.validateExternalLocation(repositoryKey, serverRoot));

        Path buildKey = createKey(tempDirectory.resolve("project/build/key.pk8"));
        assertThrows(
                SigningKeyLoader.KeyLoadException.class,
                () -> SigningKeyLoader.validateExternalLocation(buildKey, serverRoot));

        Path otherInstanceKey = createKey(tempDirectory.resolve("instances/other/key.pk8"));
        assertThrows(
                SigningKeyLoader.KeyLoadException.class,
                () -> SigningKeyLoader.validateExternalLocation(otherInstanceKey, serverRoot));
    }

    @Test
    void rejectsGroupOrWorldReadableKeyFilesOnPosix() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path key = createKey(tempDirectory.resolve("secrets/key.pk8"));
        Files.setPosixFilePermissions(key, Set.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE));
        assertDoesNotThrow(() -> SigningKeyLoader.validateOwnerOnlyPermissions(key));

        Files.setPosixFilePermissions(key, Set.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.GROUP_READ));
        assertThrows(
                SigningKeyLoader.KeyLoadException.class,
                () -> SigningKeyLoader.validateOwnerOnlyPermissions(key));
    }

    private static Path createKey(Path path) throws Exception {
        Files.createDirectories(path.getParent());
        return Files.write(path, new byte[] {1});
    }
}
