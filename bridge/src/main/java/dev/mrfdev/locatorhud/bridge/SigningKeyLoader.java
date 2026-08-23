package dev.mrfdev.locatorhud.bridge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import org.bukkit.plugin.java.JavaPlugin;

final class SigningKeyLoader {
    static final String SYSTEM_PROPERTY = "locatorhud.cmiSpeed.privateKeyFile";
    static final String ENVIRONMENT_VARIABLE = "LOCATORHUD_CMI_SPEED_PRIVATE_KEY_FILE";

    private static final int MAX_KEY_FILE_BYTES = 16 * 1024;
    private static final String PEM_BEGIN = "-----BEGIN PRIVATE KEY-----";
    private static final String PEM_END = "-----END PRIVATE KEY-----";

    private SigningKeyLoader() {
    }

    static LoadedKey load(JavaPlugin plugin) throws KeyLoadException {
        KeyPath keyPath = resolvePath(plugin);
        Path configuredPath;
        try {
            configuredPath = Path.of(keyPath.value());
        } catch (RuntimeException exception) {
            throw new KeyLoadException("The configured private-key-file path is invalid", exception);
        }
        if (!configuredPath.isAbsolute()) {
            throw new KeyLoadException("The signing key path must be absolute");
        }
        configuredPath = configuredPath.normalize();
        if (Files.isSymbolicLink(configuredPath)) {
            throw new KeyLoadException("The signing key path must not be a symbolic link");
        }
        Path path;
        try {
            path = configuredPath.toRealPath();
        } catch (IOException exception) {
            throw new KeyLoadException("The signing key path could not be resolved", exception);
        }
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new KeyLoadException("The signing key path is not a readable regular file");
        }
        validateExternalLocation(path, plugin.getServer().getWorldContainer().toPath());
        validateOwnerOnlyPermissions(path);

        byte[] fileBytes;
        try {
            long size = Files.size(path);
            if (size <= 0 || size > MAX_KEY_FILE_BYTES) {
                throw new KeyLoadException("The signing key file size is outside the allowed bound");
            }
            fileBytes = Files.readAllBytes(path);
        } catch (IOException exception) {
            throw new KeyLoadException("The signing key file could not be read", exception);
        }
        if (fileBytes.length == 0 || fileBytes.length > MAX_KEY_FILE_BYTES) {
            throw new KeyLoadException("The signing key file size changed while it was read");
        }

        byte[] der = decodePkcs8(fileBytes);
        try {
            PrivateKey privateKey = KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
            Signature verificationProbe = Signature.getInstance("Ed25519");
            verificationProbe.initSign(privateKey);
            verificationProbe.update(new byte[] {0x4c, 0x48, 0x43, 0x53});
            if (verificationProbe.sign().length != 64) {
                throw new KeyLoadException("The configured key is not a usable Ed25519 signing key");
            }
            return new LoadedKey(privateKey, keyPath.source());
        } catch (GeneralSecurityException exception) {
            throw new KeyLoadException("The configured file is not an Ed25519 PKCS#8 private key", exception);
        }
    }

    private static KeyPath resolvePath(JavaPlugin plugin) throws KeyLoadException {
        String systemProperty = trimToNull(System.getProperty(SYSTEM_PROPERTY));
        if (systemProperty != null) {
            return new KeyPath(systemProperty, "JVM system property");
        }
        String environment = trimToNull(System.getenv(ENVIRONMENT_VARIABLE));
        if (environment != null) {
            return new KeyPath(environment, "environment variable");
        }
        String config = trimToNull(plugin.getConfig().getString("private-key-file"));
        if (config != null) {
            return new KeyPath(config, "plugin configuration");
        }
        throw new KeyLoadException(
                "No signing key was configured through the JVM property, environment variable, or config.yml");
    }

    static void validateExternalLocation(Path keyPath, Path serverRoot) throws KeyLoadException {
        final Path normalizedKey;
        final Path normalizedServerRoot;
        try {
            normalizedKey = keyPath.toAbsolutePath().normalize().toRealPath();
            normalizedServerRoot = serverRoot.toAbsolutePath().normalize().toRealPath();
        } catch (IOException exception) {
            throw new KeyLoadException(
                    "The signing key and server root could not be resolved for isolation checks",
                    exception);
        }
        if (normalizedKey.startsWith(normalizedServerRoot)) {
            throw new KeyLoadException(
                    "The signing key must remain outside the server and plugin directories");
        }

        Set<String> unsafeSegments = Set.of(
                ".git",
                ".gradle",
                "build",
                "out",
                "target",
                "plugins",
                "instances",
                "src",
                "test-instance");
        for (Path segment : normalizedKey) {
            if (unsafeSegments.contains(segment.toString().toLowerCase(Locale.ROOT))) {
                throw new KeyLoadException(
                        "The signing key path is inside a source, build, plugin, or instance directory");
            }
        }

        for (Path ancestor = normalizedKey.getParent(); ancestor != null; ancestor = ancestor.getParent()) {
            if (Files.exists(ancestor.resolve(".git"))) {
                throw new KeyLoadException("The signing key must remain outside every source repository");
            }
        }
    }

    static void validateOwnerOnlyPermissions(Path keyPath) throws KeyLoadException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        final Set<PosixFilePermission> permissions;
        try {
            permissions = Files.getPosixFilePermissions(keyPath);
        } catch (IOException exception) {
            throw new KeyLoadException("The signing key permissions could not be inspected", exception);
        }
        if (permissions.contains(PosixFilePermission.GROUP_READ)
                || permissions.contains(PosixFilePermission.GROUP_WRITE)
                || permissions.contains(PosixFilePermission.GROUP_EXECUTE)
                || permissions.contains(PosixFilePermission.OTHERS_READ)
                || permissions.contains(PosixFilePermission.OTHERS_WRITE)
                || permissions.contains(PosixFilePermission.OTHERS_EXECUTE)) {
            throw new KeyLoadException("The signing key must have owner-only filesystem permissions");
        }
    }

    private static byte[] decodePkcs8(byte[] fileBytes) throws KeyLoadException {
        String text = new String(fileBytes, StandardCharsets.US_ASCII).trim();
        if (!text.startsWith("-----BEGIN")) {
            return fileBytes.clone();
        }
        if (!text.startsWith(PEM_BEGIN) || !text.endsWith(PEM_END)) {
            throw new KeyLoadException("PEM signing keys must use an unencrypted PKCS#8 PRIVATE KEY block");
        }

        String base64 = text.substring(PEM_BEGIN.length(), text.length() - PEM_END.length())
                .replaceAll("\\s", "");
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException exception) {
            throw new KeyLoadException("The PKCS#8 PEM body is not valid Base64", exception);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    record LoadedKey(PrivateKey privateKey, String source) {
    }

    private record KeyPath(String value, String source) {
    }

    static final class KeyLoadException extends Exception {
        private static final long serialVersionUID = 1L;

        KeyLoadException(String message) {
            super(message);
        }

        KeyLoadException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
