package dev.d3sroz.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.d3sroz.punishment.service.ProofValidator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ProofValidatorTest {

    @Test
    void acceptsWebLinks() {
        assertEquals("https://imgur.com/a/abc?x=1",
                ProofValidator.validate(" https://imgur.com/a/abc?x=1 ", List.of()).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"imgur.com/a", "javascript:alert(1)", "file:///etc/passwd", "https://", "not a link",
        "https://youtube.com@evil.com/x"})
    void rejectsEverythingElse(String input) {
        assertTrue(ProofValidator.validate(input, List.of()).isEmpty());
    }

    @Test
    void limitsSitesWhenConfigured() {
        List<String> hosts = List.of("imgur.com");
        assertTrue(ProofValidator.validate("https://i.imgur.com/x.png", hosts).isPresent());
        assertTrue(ProofValidator.validate("https://notimgur.com/x.png", hosts).isEmpty());
        assertTrue(ProofValidator.validate("https://imgur.com.evil.com/x", hosts).isEmpty());
    }
}
