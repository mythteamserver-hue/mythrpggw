package tw.goomyth.mythrpggw.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import tw.goomyth.mythrpggw.MythRpgGwPlugin;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/**
 * Read-only JSON status API for website integration (e.g. goomyth.tw).
 * Binds to loopback by default; put it behind a reverse proxy and set
 * website.token in config.yml before exposing it publicly.
 *
 * Endpoints: GET /api/status, GET /api/war, GET /api/health
 */
public final class WebApiServer {
    private final MythRpgGwPlugin plugin;
    private HttpServer server;
    private String bindAddress;
    private int port;

    public WebApiServer(MythRpgGwPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isRunning() {
        return server != null;
    }

    public String address() {
        return bindAddress + ":" + port;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("website.enabled", true)) {
            plugin.getLogger().info("Website status API disabled in config");
            return;
        }
        bindAddress = plugin.getConfig().getString("website.bind", "127.0.0.1");
        port = plugin.getConfig().getInt("website.port", 18770);
        try {
            server = HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
            server.createContext("/api/status", exchange -> respond(exchange, statusJson()));
            server.createContext("/api/war", exchange -> respond(exchange,
                    plugin.war().warJson()));
            server.createContext("/api/health", exchange -> respond(exchange,
                    "{\"ok\":true}"));
            server.setExecutor(Executors.newCachedThreadPool(runnable -> {
                Thread thread = new Thread(runnable, "mythrpggw-web-api");
                thread.setDaemon(true);
                return thread;
            }));
            server.start();
            plugin.getLogger().info("Website status API listening on http://"
                    + address() + "/api/status");
        } catch (IOException e) {
            plugin.getLogger().warning("Website status API failed to start on "
                    + address() + ": " + e.getMessage());
            server = null;
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private String statusJson() {
        return "{"
                + "\"plugin\":\"MythRpgGw\","
                + "\"version\":" + Json.quote(plugin.getPluginMeta().getVersion()) + ","
                + "\"onlinePlayers\":" + Bukkit.getOnlinePlayers().size() + ","
                + "\"maxPlayers\":" + Bukkit.getMaxPlayers() + ","
                + "\"crates\":" + plugin.crates().all().size() + ","
                + "\"classes\":" + plugin.classes().all().size() + ","
                + "\"buildTemplates\":" + plugin.builds().all().size() + ","
                + "\"quests\":" + plugin.quests().all().size() + ","
                + "\"bosses\":" + plugin.bosses().all().size() + ","
                + "\"items\":" + plugin.items().all().size() + ","
                + "\"war\":" + plugin.war().warJson() + ","
                + "\"timestamp\":" + System.currentTimeMillis()
                + "}";
    }

    private void respond(HttpExchange exchange, String json) throws IOException {
        try {
            if (!authorized(exchange)) {
                send(exchange, 401, "{\"error\":\"unauthorized\"}");
                return;
            }
            send(exchange, 200, json);
        } finally {
            exchange.close();
        }
    }

    private boolean authorized(HttpExchange exchange) {
        String token = plugin.getConfig().getString("website.token", "");
        if (token == null || token.isBlank()) return true;
        String header = exchange.getRequestHeaders().getFirst("X-Myth-Token");
        if (token.equals(header)) return true;
        String query = exchange.getRequestURI().getRawQuery();
        return query != null && query.contains("token=" + token);
    }

    private void send(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        String cors = plugin.getConfig().getString("website.cors-origin", "");
        if (cors != null && !cors.isBlank()) {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", cors);
        }
        exchange.getResponseHeaders().set("Content-Type",
                "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
