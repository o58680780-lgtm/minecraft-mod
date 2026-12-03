package com.sparbot;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

/**
 * Tiny local HTTP API so a Discord bot running on the same machine can control the coach.
 * Listens on 127.0.0.1 only, and every request needs the token from config/sparbot_token.txt.
 *
 *   GET /status
 *   GET /join?host=play.example.com:25565&target=Steve&level=dream&token=...
 *   GET /start?target=Steve&level=pro&token=...
 *   GET /level?name=morolo&token=...
 *   GET /stop?token=...
 *   GET /leave?token=...
 */
public final class ControlServer {
    public static final int PORT = 25599;
    private static String token = "";
    private static HttpServer server;

    private ControlServer() {}

    public static String token() {
        return token;
    }

    public static void start() {
        try {
            Path tp = FabricLoader.getInstance().getConfigDir().resolve("sparbot_token.txt");
            if (Files.exists(tp)) {
                token = Files.readString(tp).trim();
            }
            if (token.isEmpty()) {
                token = UUID.randomUUID().toString().replace("-", "");
                Files.writeString(tp, token);
            }
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 0);
            server.createContext("/", ControlServer::handle);
            server.setExecutor(null);
            server.start();
            SparBotMod.LOGGER.info("SparBot control API on 127.0.0.1:{}", PORT);
        } catch (Exception e) {
            SparBotMod.LOGGER.error("Could not start control API", e);
        }
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) return m;
        for (String part : q.split("&")) {
            int i = part.indexOf('=');
            if (i < 0) continue;
            m.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    private static void reply(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(b);
        }
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void handle(HttpExchange ex) throws IOException {
        Map<String, String> q = query(ex);
        if (!token.equals(q.get("token"))) {
            reply(ex, 403, "{\"ok\":false,\"error\":\"bad token\"}");
            return;
        }
        String path = ex.getRequestURI().getPath();
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (path) {
            case "/status" -> reply(ex, 200, "{\"ok\":true,\"active\":" + CoachBrain.active
                    + ",\"warningSecondsLeft\":" + CoachBrain.secondsLeft()
                    + ",\"level\":\"" + esc(CoachBrain.level)
                    + "\",\"target\":\"" + esc(CoachBrain.targetName)
                    + "\",\"inWorld\":" + (mc.world != null)
                    + ",\"levels\":\"" + esc(String.join(",", ConfigManager.names())) + "\"}");
            case "/start" -> {
                String level = q.getOrDefault("level", CoachBrain.level);
                if (!ConfigManager.has(level)) {
                    reply(ex, 400, "{\"ok\":false,\"error\":\"unknown level\"}");
                    return;
                }
                CoachBrain.start(q.getOrDefault("target", ""), level);
                reply(ex, 200, "{\"ok\":" + CoachBrain.active + "}");
            }
            case "/level" -> {
                String n = q.getOrDefault("name", "");
                if (!ConfigManager.has(n)) {
                    reply(ex, 400, "{\"ok\":false,\"error\":\"unknown level\"}");
                    return;
                }
                CoachBrain.level = n.toLowerCase();
                reply(ex, 200, "{\"ok\":true}");
            }
            case "/stop" -> {
                mc.execute(CoachBrain::stop);
                reply(ex, 200, "{\"ok\":true}");
            }
            case "/join" -> {
                String host = q.getOrDefault("host", "");
                if (host.isEmpty() || !ServerAddress.isValid(host)) {
                    reply(ex, 400, "{\"ok\":false,\"error\":\"bad host\"}");
                    return;
                }
                String target = q.getOrDefault("target", "");
                String level = q.getOrDefault("level", "pro");
                mc.execute(() -> {
                    ServerAddress addr = ServerAddress.parse(host);
                    ServerInfo info = new ServerInfo("SparBot", host, ServerInfo.ServerType.OTHER);
                    ConnectScreen.connect(new TitleScreen(), mc, addr, info, false, null);
                    CoachBrain.start(target, level);
                });
                reply(ex, 200, "{\"ok\":true}");
            }
            case "/leave" -> {
                mc.execute(() -> {
                    CoachBrain.stop();
                    if (mc.getNetworkHandler() != null) {
                        mc.getNetworkHandler().getConnection().disconnect(Text.literal("SparBot left"));
                    }
                });
                reply(ex, 200, "{\"ok\":true}");
            }
            default -> reply(ex, 404, "{\"ok\":false,\"error\":\"unknown route\"}");
        }
    }
}
