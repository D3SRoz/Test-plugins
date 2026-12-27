package dev.d3sroz.punishment.service;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Turns an IP address into a keyed fingerprint. Two logins from the same address give the same
 * fingerprint, but it cannot be turned back into an address without the server's secret key.
 */
public final class AddressHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int KEY_BYTES = 32;
    private static final int IPV6_NETWORK_BYTES = 8;

    private final SecretKeySpec key;

    public AddressHasher(byte[] key) {
        this.key = new SecretKeySpec(key, ALGORITHM);
    }

    /** Loads the key, creating it on first run. Losing the file only resets alt links. */
    public static AddressHasher load(Path keyFile) throws IOException {
        if (Files.exists(keyFile)) {
            byte[] key;
            try {
                key = HexFormat.of().parseHex(Files.readString(keyFile).strip());
            } catch (IllegalArgumentException e) {
                throw new IOException(keyFile.getFileName() + " is damaged", e);
            }
            if (key.length != KEY_BYTES) {
                throw new IOException(keyFile.getFileName() + " is damaged");
            }
            return new AddressHasher(key);
        }
        byte[] key = new byte[KEY_BYTES];
        new SecureRandom().nextBytes(key);
        Files.writeString(keyFile, HexFormat.of().formatHex(key));
        return new AddressHasher(key);
    }

    public String fingerprint(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address instanceof Inet6Address) {
            // Homes get a whole /64 and devices rotate within it, so compare only the network half.
            bytes = Arrays.copyOf(bytes, IPV6_NETWORK_BYTES);
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(bytes));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is required by every Java runtime", e);
        }
    }

    public static boolean isLocal(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isAnyLocalAddress();
    }
}
