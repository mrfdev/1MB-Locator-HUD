package dev.mrfdev.locatorhud.cmi;

import java.net.IDN;
import java.util.Locale;
import java.util.Optional;

/**
 * Parses the address entered by the player without resolving DNS and applies the exact
 * 1MoreBlock entry-host gate.
 */
public final class OriginalServerGate {
    public static final String ALLOWED_HOST = "1moreblock.com";

    private static final int MAX_DNS_NAME_LENGTH = 253;
    private static final int MAX_DNS_LABEL_LENGTH = 63;

    private OriginalServerGate() {
    }

    public static boolean allows(String originalEntry) {
        return normalizeHost(originalEntry).filter(ALLOWED_HOST::equals).isPresent();
    }

    /**
     * Returns a normalized DNS hostname for a syntactically safe server entry. IP literals,
     * localhost names, credentials, paths, and malformed ports are rejected.
     */
    public static Optional<String> normalizeHost(String originalEntry) {
        if (originalEntry == null) {
            return Optional.empty();
        }

        String entry = originalEntry.trim();
        if (entry.isEmpty()
            || containsAddressDecoration(entry)
            || entry.startsWith("[")
            || entry.endsWith("]")) {
            return Optional.empty();
        }

        String host = entry;
        int colon = entry.indexOf(':');
        if (colon >= 0) {
            if (colon != entry.lastIndexOf(':')) {
                return Optional.empty();
            }
            host = entry.substring(0, colon);
            if (!validPort(entry.substring(colon + 1))) {
                return Optional.empty();
            }
        }

        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (host.isEmpty() || host.endsWith(".")) {
            return Optional.empty();
        }

        final String ascii;
        try {
            ascii = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
                .toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }

        if (!validDnsName(ascii)
            || isIpLiteral(ascii)
            || ascii.equals("localhost")
            || ascii.endsWith(".localhost")) {
            return Optional.empty();
        }
        return Optional.of(ascii);
    }

    private static boolean containsAddressDecoration(String entry) {
        return entry.indexOf('@') >= 0
            || entry.indexOf('/') >= 0
            || entry.indexOf('\\') >= 0
            || entry.indexOf('?') >= 0
            || entry.indexOf('#') >= 0;
    }

    private static boolean validPort(String value) {
        if (value.isEmpty() || value.length() > 5) {
            return false;
        }
        int port = 0;
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character < '0' || character > '9') {
                return false;
            }
            port = port * 10 + character - '0';
            if (port > 65_535) {
                return false;
            }
        }
        return port > 0;
    }

    private static boolean validDnsName(String host) {
        if (host.isEmpty() || host.length() > MAX_DNS_NAME_LENGTH) {
            return false;
        }
        boolean hasLetter = false;
        for (String label : host.split("\\.", -1)) {
            if (label.isEmpty()
                || label.length() > MAX_DNS_LABEL_LENGTH
                || label.charAt(0) == '-'
                || label.charAt(label.length() - 1) == '-') {
                return false;
            }
            for (int index = 0; index < label.length(); index++) {
                char character = label.charAt(index);
                if (character >= 'a' && character <= 'z') {
                    hasLetter = true;
                } else if ((character < '0' || character > '9') && character != '-') {
                    return false;
                }
            }
        }
        return hasLetter;
    }

    private static boolean isIpLiteral(String host) {
        if (host.indexOf(':') >= 0) {
            return true;
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            int value = 0;
            for (int index = 0; index < part.length(); index++) {
                char character = part.charAt(index);
                if (character < '0' || character > '9') {
                    return false;
                }
                value = value * 10 + character - '0';
            }
            if (value > 255) {
                return false;
            }
        }
        return true;
    }
}
