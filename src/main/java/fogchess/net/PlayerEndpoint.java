package fogchess.net;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** One player's XML-RPC host and listening port.
 * @param player player number from one through four
 * @param host DNS name or IP address
 * @param port local and remote XML-RPC TCP port
 */
public record PlayerEndpoint(int player, String host, int port) {
    /** Validates the endpoint's player number, host, and TCP port. */
    public PlayerEndpoint {
        if (player < 1 || player > 4 || host == null || host.isBlank() || port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid player endpoint.");
        }
    }

    /** Returns the Apache XML-RPC endpoint URL for this player. */
    public String url() {
        return "http://" + hostForUrl(host) + ":" + port + "/RPC2";
    }

    /** Loads exactly four nonblank endpoint lines in player-number order. */
    public static List<PlayerEndpoint> load(Path configPath) throws IOException {
        List<String> entries = Files.readAllLines(configPath).stream()
                .map(String::trim)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
        if (entries.size() != 4) {
            throw new IllegalArgumentException("" + configPath + " must contain exactly four peer endpoints.");
        }
        List<PlayerEndpoint> endpoints = new ArrayList<>(4);
        for (int index = 0; index < entries.size(); index++) {
            endpoints.add(parse(index + 1, entries.get(index)));
        }
        return List.copyOf(endpoints);
    }

    /** Parses a host, host-and-port, or HTTP URL and applies the player's default port. */
    private static PlayerEndpoint parse(int player, String line) {
        String endpoint = line.contains("://") ? line : "http://" + line;
        URI uri = URI.create(endpoint);
        if (!"http".equalsIgnoreCase(uri.getScheme())
                || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath()))
                || uri.getQuery() != null || uri.getFragment() != null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Player endpoints must be plain HTTP hosts with an optional port.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Invalid endpoint for player " + player + ": " + line);
        }
        int port = uri.getPort() >= 0 ? uri.getPort() : 9000 + player;
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid port for player " + player + ": " + line);
        }
        return new PlayerEndpoint(player, host, port);
    }

    /** Adds brackets around an IPv6 host when formatting a URL. */
    private static String hostForUrl(String host) {
        return host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
    }
}
