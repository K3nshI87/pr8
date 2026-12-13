package ru.mirea.contracts;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.URI;

/** Select the interface that can reach discovery, not a private DB-only interface. */
public final class NetworkIdentity {
    private NetworkIdentity() {}
    public static void configure() throws Exception {
        String configured = System.getenv("DISCOVERY_URL");
        if (configured == null) return;
        URI discovery = URI.create(configured);
        try (var socket = new DatagramSocket()) {
            // UDP connect only selects a local route; it sends no datagram.
            socket.connect(InetAddress.getByName(discovery.getHost()), discovery.getPort());
            System.setProperty("eureka.instance.ip-address", socket.getLocalAddress().getHostAddress());
        }
    }
}
