package dev.d3sroz.punishment.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Decides which proof links are accepted. */
public final class ProofValidator {

    private static final int MAX_LENGTH = 500;

    private ProofValidator() {
    }

    /**
     * Returns the cleaned link, or empty if it is not an http(s) link to an allowed site.
     *
     * @param allowedHosts accepted sites including their subdomains; empty accepts any site
     */
    public static Optional<String> validate(String input, List<String> allowedHosts) {
        String text = input.strip();
        if (text.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme();
        boolean isWebLink = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        // User info ("https://youtube.com@evil.com") only serves to disguise the real site.
        if (!isWebLink || uri.getHost() == null || uri.getRawUserInfo() != null) {
            return Optional.empty();
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        boolean allowed = allowedHosts.isEmpty()
                || allowedHosts.stream().anyMatch(site -> host.equals(site) || host.endsWith("." + site));
        return allowed ? Optional.of(text) : Optional.empty();
    }
}
