package net.pistonmaster.stackanvil.foundry;

import java.util.List;

/** Holds the one server that this game hosts at a time. */
public final class FoundryCompanion {

    private static volatile HostedServer hosted;
    private static volatile List<FoundryServer> knownServers = List.of();

    private FoundryCompanion() {
    }

    public static HostedServer hosted() {
        return hosted;
    }

    public static void host(final HostedServer server) {
        hosted = server;
    }

    /** The last listed servers. Foundry cannot list them again while it runs one. */
    public static List<FoundryServer> knownServers() {
        return knownServers;
    }

    public static void rememberServers(final List<FoundryServer> servers) {
        knownServers = List.copyOf(servers);
    }
}
