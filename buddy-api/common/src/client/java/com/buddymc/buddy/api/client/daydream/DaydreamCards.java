package com.buddymc.buddy.api.client.daydream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * 白日梦待批准卡片的数据层:一次 {@code GET /api/daydreams},把每个会话的
 * {@code pending} 收成一张卡。Runtime 才持有 Idea;客户端只负责拿来显示、
 * 把「去做 / 丢弃」原样发回去——不执行、不调 MSP、不碰主 reason。
 *
 * <p>网络全在一条 daemon 线程上跑,界面调用回到 {@link Minecraft#execute}:
 * 客户端 tick 从不等待。Runtime 没起来、端口不对、JSON 坏了都只是空列表,
 * 按 Y 的人照旧拿到普通聊天。
 *
 * <p>地址默认 {@code http://127.0.0.1:8790},可用系统属性
 * {@code -Dbuddy.brain.url=...} 覆盖(末尾斜杠会被吃掉)。
 */
public final class DaydreamCards {

    /** 一张待批准的白日梦;Idea 的字段在这里只取卡片要显示的那几样。 */
    public record Card(
            String sessionId,
            String companionId,
            String name,
            String ideaId,
            String title,
            String why,
            List<String> evidence,
            String sketch,
            String risk) {

        public Card {
            evidence = List.copyOf(evidence);
        }
    }

    private static final String DEFAULT_BASE = "http://127.0.0.1:8790";
    /** 连不上 Runtime 时最多等这么久,然后退回普通聊天。 */
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "buddy-daydreams");
        thread.setDaemon(true);
        return thread;
    });

    /** 一次只让一个 Y 去问;连按时多按几下不排队、不开第二张屏。 */
    private static final AtomicBoolean FETCHING = new AtomicBoolean();

    /** 最近一次刷新拿到的 pending;失败就是空列表(不是旧数据)。 */
    private static volatile List<Card> cache = List.of();

    private DaydreamCards() {}

    /** 最近一次刷新缓存的待批准卡片;只读。 */
    public static List<Card> pending() {
        return cache;
    }

    /** Runtime 的 HTTP 根地址;系统属性优先。 */
    public static String baseUrl() {
        String url = System.getProperty("buddy.brain.url");
        if (url == null || url.isBlank()) {
            return DEFAULT_BASE;
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    /** 后台刷新缓存,完成后在客户端线程跑 {@code done}(失败也跑)。 */
    public static void refreshAsync(Runnable done) {
        IO.execute(() -> {
            cache = fetch();
            if (done != null) {
                onClient(done);
            }
        });
    }

    /**
     * Y 键的第二步:刷新一次,有 pending 就开卡片屏,没有(或 Runtime 不在)就走
     * {@code fallback}。异步;界面状态在这段等待里变了(开了别的屏、退出世界)
     * 就什么都不做,不抢屏。
     */
    public static void openIfPending(Runnable fallback) {
        if (!FETCHING.compareAndSet(false, true)) {
            return;
        }
        IO.execute(() -> {
            List<Card> cards = fetch();
            cache = cards;
            onClient(() -> {
                FETCHING.set(false);
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.screen != null) {
                    return;
                }
                if (cards.isEmpty()) {
                    if (fallback != null) {
                        fallback.run();
                    }
                    return;
                }
                mc.setScreen(new DaydreamScreen(cards));
            });
        });
    }

    /** 批准这张:Runtime 清掉 pending,并把这条 Idea 交给主 reason。成功后在客户端线程跑 {@code done}。 */
    public static void accept(Card card, Runnable done) {
        accept(card, done, ignored -> {});
    }

    public static void accept(Card card, Runnable done, Consumer<String> failed) {
        post("/api/daydreams/accept", card, done, failed);
    }

    /** 丢弃这张:Runtime 清掉 pending,主 reason 完全不会看到它。成功后跑 {@code done}。 */
    public static void reject(Card card, Runnable done) {
        reject(card, done, ignored -> {});
    }

    public static void reject(Card card, Runnable done, Consumer<String> failed) {
        post("/api/daydreams/reject", card, done, failed);
    }

    private static void post(String path, Card card, Runnable done, Consumer<String> failed) {
        IO.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("session", card.sessionId());
                body.addProperty("idea", card.ideaId());
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                        .timeout(TIMEOUT)
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = CLIENT.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() / 100 != 2) {
                    throw new IllegalStateException("HTTP " + response.statusCode());
                }
                cache = without(card);
                if (done != null) {
                    onClient(done);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                if (failed != null) {
                    onClient(() -> failed.accept("interrupted"));
                }
            } catch (Exception e) {
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                if (failed != null) {
                    onClient(() -> failed.accept(message));
                }
            }
        });
    }

    /** 拉一次 {@code GET /api/daydreams};任何失败都只是一张空列表。 */
    private static List<Card> fetch() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + "/api/daydreams"))
                    .timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = CLIENT.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                return List.of();
            }
            return parse(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Runtime 的 {@code GET /api/daydreams} JSON → 卡片;任何不对劲都只给空列表。包内可见只为测试。 */
    static List<Card> parse(String body) {
        try {
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonObject()) {
                return List.of();
            }
            JsonElement list = root.getAsJsonObject().get("daydreams");
            if (list == null || !list.isJsonArray()) {
                return List.of();
            }
            List<Card> cards = new ArrayList<>();
            for (JsonElement element : list.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject status = element.getAsJsonObject();
                JsonElement pendingElement = status.get("pending");
                if (pendingElement == null || pendingElement.isJsonNull() || !pendingElement.isJsonObject()) {
                    continue;
                }
                JsonObject pending = pendingElement.getAsJsonObject();
                String ideaId = string(pending, "id");
                if (ideaId.isBlank()) {
                    continue;
                }
                String name = string(status, "name");
                if (name.isBlank()) {
                    name = string(status, "companion_id");
                }
                cards.add(new Card(
                        string(status, "session_id"),
                        string(status, "companion_id"),
                        name,
                        ideaId,
                        string(pending, "title"),
                        string(pending, "why"),
                        strings(pending, "evidence"),
                        string(pending, "sketch"),
                        string(pending, "risk")));
            }
            return List.copyOf(cards);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() || !value.isJsonPrimitive() ? "" : value.getAsString();
    }

    private static List<String> strings(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonArray()) {
            return List.of();
        }
        JsonArray array = value.getAsJsonArray();
        List<String> out = new ArrayList<>(array.size());
        for (JsonElement item : array) {
            if (item != null && item.isJsonPrimitive()) {
                out.add(item.getAsString());
            }
        }
        return out;
    }

    private static List<Card> without(Card card) {
        List<Card> next = new ArrayList<>();
        for (Card entry : cache) {
            if (!entry.sessionId().equals(card.sessionId()) || !entry.ideaId().equals(card.ideaId())) {
                next.add(entry);
            }
        }
        return List.copyOf(next);
    }

    private static void onClient(Runnable task) {
        Minecraft.getInstance().execute(task);
    }
}
