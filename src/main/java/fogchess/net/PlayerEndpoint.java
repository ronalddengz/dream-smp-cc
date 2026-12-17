package fogchess.net;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public record PlayerEndpoint(int player, String host, int port) {
    public String url() {
        return "http://" + hostForUrl(host) + ":" + port + "/RPC2";
    }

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

    private static PlayerEndpoint parse(int player, String line) {
        String endpoint = line.contains("://") ? line : "http://" + line;
        URI uri = URI.create(endpoint);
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

    private static String hostForUrl(String host) {
        return host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host;
    }
}
