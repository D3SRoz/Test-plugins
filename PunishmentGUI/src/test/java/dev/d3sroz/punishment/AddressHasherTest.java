package dev.d3sroz.punishment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import dev.d3sroz.punishment.service.AddressHasher;
import java.net.InetAddress;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AddressHasherTest {

    @Test
    void keepsItsKeyBetweenRestarts(@TempDir Path folder) throws Exception {
        InetAddress address = InetAddress.getByName("203.0.113.7");
        String first = AddressHasher.load(folder.resolve("secret.key")).fingerprint(address);
        assertEquals(first, AddressHasher.load(folder.resolve("secret.key")).fingerprint(address));
        assertNotEquals(first, AddressHasher.load(folder.resolve("other.key")).fingerprint(address));
    }

    @Test
    void treatsOneIpv6NetworkAsOneConnection() throws Exception {
        AddressHasher hasher = new AddressHasher(new byte[32]);
        String home = hasher.fingerprint(InetAddress.getByName("2001:db8:1:2::1"));
        assertEquals(home, hasher.fingerprint(InetAddress.getByName("2001:db8:1:2:ffff::9")));
        assertNotEquals(home, hasher.fingerprint(InetAddress.getByName("2001:db8:1:3::1")));
    }
}
