package com.jason.npcs;

import com.google.gson.*;
import net.minecraftforge.fml.loading.FMLPaths;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** IA local opcional (Ollama ou LM Studio). Sem ela, o chat usa as regras de Conversa. */
public class IA {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build();

    /** msgs: {papel, texto}. Devolve null se nao houver IA ou der erro. */
    static CompletableFuture<String> perguntar(List<String[]> msgs) {
        return CompletableFuture.supplyAsync(() -> {
            String url = "", modelo = "";
            try {
                Path cfg = FMLPaths.CONFIGDIR.get().resolve("npcs_ia.txt");
                if (!Files.exists(cfg)) Files.writeString(cfg, "ativo=true\nurl=\nmodelo=\n");
                for (String l : Files.readAllLines(cfg)) {
                    if (l.trim().equals("ativo=false")) return null;
                    if (l.startsWith("url=")) url = l.substring(4).trim();
                    if (l.startsWith("modelo=")) modelo = l.substring(7).trim();
                }
            } catch (Exception ignored) {}
            String[] bases = url.isEmpty() ? new String[]{"http://127.0.0.1:11434", "http://127.0.0.1:1234"} : new String[]{url};
            for (String base : bases) {
                try {
                    String m = modelo;
                    if (m.isEmpty()) {
                        var r = HTTP.send(HttpRequest.newBuilder(URI.create(base + "/v1/models"))
                                .timeout(Duration.ofSeconds(4)).build(), HttpResponse.BodyHandlers.ofString());
                        for (JsonElement e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("data")) {
                            String id = e.getAsJsonObject().get("id").getAsString();
                            if (!id.contains("embed")) { m = id; break; }
                        }
                    }
                    JsonArray lista = new JsonArray();
                    for (String[] msg : msgs) {
                        JsonObject o = new JsonObject();
                        o.addProperty("role", msg[0]);
                        o.addProperty("content", msg[1]);
                        lista.add(o);
                    }
                    JsonObject corpo = new JsonObject();
                    corpo.addProperty("model", m);
                    corpo.add("messages", lista);
                    corpo.addProperty("max_tokens", 600);
                    corpo.addProperty("temperature", 0.7);
                    corpo.addProperty("stream", false);
                    var r = HTTP.send(HttpRequest.newBuilder(URI.create(base + "/v1/chat/completions"))
                            .timeout(Duration.ofSeconds(90)).header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(corpo.toString())).build(), HttpResponse.BodyHandlers.ofString());
                    String texto = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("choices").get(0)
                            .getAsJsonObject().getAsJsonObject("message").get("content").getAsString()
                            .replaceAll("(?s)<think>.*?</think>", "").replace('\n', ' ').trim();
                    if (!texto.isEmpty()) return texto.length() > 300 ? texto.substring(0, 297) + "..." : texto;
                } catch (Exception ignored) {}
            }
            return null;
        });
    }
}
