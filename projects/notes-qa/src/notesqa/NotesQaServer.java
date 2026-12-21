package notesqa;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/** 本机 HTTP 接口：POST /ask，GET /health。只监听 127.0.0.1。 */
public final class NotesQaServer implements AutoCloseable {
    public static final int MAX_BODY_BYTES = 16 * 1024;

    private final HttpServer server;
    private final QaService service;
    private final int chunkCount;

    public NotesQaServer(QaService service, int chunkCount, int port) throws IOException {
        this.service = service;
        this.chunkCount = chunkCount;
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        this.server.createContext("/ask", this::handleAsk);
        this.server.createContext("/health", this::handleHealth);
        this.server.setExecutor(Executors.newFixedThreadPool(4));
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
        if (server.getExecutor() instanceof java.util.concurrent.ExecutorService es) {
            es.shutdownNow();
        }
    }

    private void handleHealth(HttpExchange ex) throws IOException {
        try {
            if (!"GET".equals(ex.getRequestMethod())) {
                ex.getResponseHeaders().set("Allow", "GET");
                send(ex, 405, error("method_not_allowed", "只支持 GET"));
                return;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", "ok");
            m.put("offline", true);
            m.put("chunks", chunkCount);
            send(ex, 200, m);
        } finally {
            ex.close();
        }
    }

    private void handleAsk(HttpExchange ex) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) {
                ex.getResponseHeaders().set("Allow", "POST");
                send(ex, 405, error("method_not_allowed", "只支持 POST"));
                return;
            }
            byte[] body = readLimited(ex.getRequestBody(), MAX_BODY_BYTES);
            if (body == null) {
                send(ex, 413, error("body_too_large", "正文超过 " + MAX_BODY_BYTES + " 字节"));
                return;
            }
            Object parsed;
            try {
                parsed = Json.parse(new String(body, StandardCharsets.UTF_8));
            } catch (Json.JsonException e) {
                send(ex, 400, error("invalid_request", "正文不是合法 JSON"));
                return;
            }
            if (!(parsed instanceof Map<?, ?> obj) || !(obj.get("question") instanceof String question)) {
                send(ex, 400, error("invalid_request", "需要 JSON 对象，字段 question 为字符串"));
                return;
            }
            QaResult r = service.ask(question);
            send(ex, 200, toJson(r));
        } catch (RuntimeException e) {
            send(ex, 500, error("internal_error", "服务内部错误"));
        } finally {
            ex.close();
        }
    }

    /** 最多读 limit 字节；超过返回 null。 */
    static byte[] readLimited(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > limit) {
                return null;
            }
        }
        return out.toByteArray();
    }

    static Map<String, Object> error(String reason, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "refused");
        m.put("answer", message);
        m.put("citations", List.of());
        m.put("reason", reason);
        m.put("retrieved", List.of());
        return m;
    }

    static Map<String, Object> toJson(QaResult r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", r.status());
        m.put("answer", r.answer());
        List<Object> cites = new ArrayList<>();
        for (QaResult.Citation c : r.citations()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("id", c.id());
            cm.put("file", c.file());
            cm.put("score", c.score());
            cites.add(cm);
        }
        m.put("citations", cites);
        m.put("reason", r.reason());
        List<Object> ret = new ArrayList<>();
        for (QaResult.Retrieved h : r.retrieved()) {
            Map<String, Object> hm = new LinkedHashMap<>();
            hm.put("id", h.id());
            hm.put("score", h.score());
            hm.put("coverage", h.coverage());
            hm.put("passed", h.passed());
            ret.add(hm);
        }
        m.put("retrieved", ret);
        return m;
    }

    private static void send(HttpExchange ex, int code, Object body) throws IOException {
        byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        ex.getResponseBody().write(bytes);
    }
}
