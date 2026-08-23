package dev.mrfdev.locatorhud.cmi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

final class OriginalServerGateTest {
    @Test
    void acceptsOnlyTheExactNormalizedOriginalEntryHost() {
        assertTrue(OriginalServerGate.allows("1moreblock.com"));
        assertTrue(OriginalServerGate.allows("1MOREBLOCK.COM."));
        assertTrue(OriginalServerGate.allows("1moreblock.com:25565"));

        assertFalse(OriginalServerGate.allows("play.1moreblock.com"));
        assertFalse(OriginalServerGate.allows("evil1moreblock.com"));
        assertFalse(OriginalServerGate.allows("1moreblock.com.example"));
    }

    @Test
    void normalizesIdnWithoutTreatingItAsAnAllowedAlias() {
        assertEquals(
            Optional.of("xn--bcher-kva.example"),
            OriginalServerGate.normalizeHost("BÜCHER.example:25565")
        );
        assertFalse(OriginalServerGate.allows("BÜCHER.example"));
    }

    @Test
    void rejectsAddressesThatAreNotPlainDnsServerEntries() {
        String[] rejected = {
            null,
            "",
            "localhost",
            "server.localhost",
            "127.0.0.1",
            "127.0.0.1:25565",
            "[2001:db8::1]",
            "[2001:db8::1]:25565",
            "2001:db8::1",
            "user@1moreblock.com",
            "https://1moreblock.com",
            "1moreblock.com/path",
            "1moreblock.com?query",
            "1moreblock.com#fragment",
            "1moreblock.com:",
            "1moreblock.com:0",
            "1moreblock.com:65536",
            "1moreblock.com:999999999999999999999999999999999999999999",
            "1moreblock.com:not-a-port",
            "1moreblock.com..",
            "[1moreblock.com]:25565"
        };

        for (String entry : rejected) {
            assertFalse(
                OriginalServerGate.normalizeHost(entry).isPresent(),
                () -> "Expected rejection for " + entry
            );
        }
    }
}
