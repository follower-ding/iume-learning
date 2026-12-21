package notesqa;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 固定验收用例。在进程内起两个本机服务（默认离线回答器、乱引用回答器），用 HttpClient 发真实 HTTP 请求。
 * 期望写死在这里，失败时不要改期望来过关。任何一条失败，退出码为 1。
 */
public final class AcceptanceTest {
    static int passed = 0;
    static int failed = 0;
    static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    /** 记录回答器被调用了几次，用来证明分数不够时不调用回答器。 */
    static final class CountingDrafter implements Drafter {
        final Drafter inner;
        final AtomicInteger calls = new AtomicInteger();

        CountingDrafter(Drafter inner) {
            this.inner = inner;
        }

        @Override
        public String draft(String question, List<Retriever.Hit> hits) {
            calls.incrementAndGet();
            return inner.draft(question, hits);
        }
    }

    public static void main(String[] args) throws Exception {
        Path notes = args.length > 0 ? Path.of(args[0]) : Main.findNotes();
        List<Chunk> chunks = NotesLoader.load(notes);
        System.out.println("资料=" + notes.toAbsolutePath().normalize() + " 片段数=" + chunks.size());

        CountingDrafter offline = new CountingDrafter(new OfflineDrafter());
        CountingDrafter misleading = new CountingDrafter(new MisleadingDrafter());
        Retriever retriever = new Retriever(chunks);

        try (NotesQaServer s1 = new NotesQaServer(new QaService(retriever, offline), chunks.size(), 0);
             NotesQaServer s2 = new NotesQaServer(new QaService(retriever, misleading), chunks.size(), 0)) {
            s1.start();
            s2.start();
            int p1 = s1.port();
            int p2 = s2.port();

            // 验收 1：服务能起来并响应
            Resp health = get(p1, "/health");
            check("1 服务启动，GET /health 返回 200 且 offline=true",
                    health.code == 200 && Boolean.TRUE.equals(health.json.get("offline")), health);

            // 验收 2：相关问题返回答案，引用都来自这次检索且过线的片段
            Resp rel = ask(p1, "{\"question\":\"虚拟线程适合什么\"}");
            boolean relOk = rel.code == 200 && "answered".equals(rel.json.get("status"));
            List<?> cites = (List<?>) rel.json.get("citations");
            relOk = relOk && cites != null && !cites.isEmpty();
            Set<String> passedIds = new HashSet<>();
            for (Object o : (List<?>) rel.json.get("retrieved")) {
                Map<?, ?> h = (Map<?, ?>) o;
                if (Boolean.TRUE.equals(h.get("passed"))) {
                    passedIds.add((String) h.get("id"));
                }
            }
            if (cites != null) {
                for (Object o : cites) {
                    String id = (String) ((Map<?, ?>) o).get("id");
                    if (!passedIds.contains(id)) {
                        relOk = false;
                    }
                    if (!String.valueOf(rel.json.get("answer")).contains("[" + id + "]")) {
                        relOk = false;
                    }
                }
            }
            check("2 相关问题「虚拟线程适合什么」answered，引用非空且都在 retrieved 里 passed=true", relOk, rel);

            // 验收 3：无关问题固定拒绝，且不调用回答器
            int before = offline.calls.get();
            Resp unrel = ask(p1, "{\"question\":\"红烧肉怎么做\"}");
            check("3 无关问题「红烧肉怎么做」refused，reason=low_score，固定拒绝语，回答器调用次数不变",
                    unrel.code == 200
                            && "refused".equals(unrel.json.get("status"))
                            && "low_score".equals(unrel.json.get("reason"))
                            && QaService.REFUSAL.equals(unrel.json.get("answer"))
                            && ((List<?>) unrel.json.get("citations")).isEmpty()
                            && offline.calls.get() == before,
                    unrel);

            // 验收 4：草稿引用没检索到的片段，整段拒绝
            Resp mis = ask(p2, "{\"question\":\"虚拟线程适合什么\"}");
            check("4 乱引用回答器：refused，reason=unknown_citation，不返回草稿正文，citations 为空",
                    mis.code == 200
                            && "refused".equals(mis.json.get("status"))
                            && "unknown_citation".equals(mis.json.get("reason"))
                            && !mis.body.contains("编出来的草稿")
                            && ((List<?>) mis.json.get("citations")).isEmpty()
                            && misleading.calls.get() == 1,
                    mis);

            // 验收 4 补充：引用了检索到但没过线的片段，也整段拒绝（直接调用检查器）
            CitationChecker.Check c = CitationChecker.check(
                    "草稿 [notes/a.md#过线] [notes/b.md#没过线]", Set.of("notes/a.md#过线"));
            check("4b 引用没过线的片段 → unknown_citation", "unknown_citation".equals(c.failure()), null);
            CitationChecker.Check c2 = CitationChecker.check("没有任何引用的草稿", Set.of("notes/a.md#过线"));
            check("4c 草稿没有引用 → missing_citation", "missing_citation".equals(c2.failure()), null);

            // 验收 5：空白问题拒绝，且不调用回答器
            before = offline.calls.get();
            Resp blank = ask(p1, "{\"question\":\"   \\t\"}");
            Resp empty = ask(p1, "{\"question\":\"\"}");
            check("5 空白问题 refused，reason=blank_question，回答器调用次数不变",
                    "refused".equals(blank.json.get("status"))
                            && "blank_question".equals(blank.json.get("reason"))
                            && "blank_question".equals(empty.json.get("reason"))
                            && offline.calls.get() == before,
                    blank);

            // 接口本身的边界
            Resp bad = ask(p1, "not json");
            check("补充 非法 JSON → 400 invalid_request", bad.code == 400 && "invalid_request".equals(bad.json.get("reason")), bad);
            Resp noField = ask(p1, "{\"q\":\"虚拟线程\"}");
            check("补充 缺少 question 字段 → 400", noField.code == 400, noField);
            Resp get = get(p1, "/ask");
            check("补充 GET /ask → 405", get.code == 405, get);
            Resp big = ask(p1, "{\"question\":\"" + "虚拟线程".repeat(4000) + "\"}");
            check("补充 正文超过 16 KiB → 413", big.code == 413, big);
            Resp escaped = ask(p1, "{\"question\":\"\\u865a\\u62df\\u7ebf\\u7a0b\\u9002\\u5408\\u4ec0\\u4e48\"}");
            check("补充 \\u 转义的中文问题也能解析 → answered", "answered".equals(escaped.json.get("status")), escaped);
        }

        System.out.println("合计：通过 " + passed + "，失败 " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    record Resp(int code, String body, Map<String, Object> json) {}

    @SuppressWarnings("unchecked")
    static Resp send(HttpRequest req) throws Exception {
        HttpResponse<String> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Map<String, Object> json = new HashMap<>();
        try {
            Object o = Json.parse(r.body());
            if (o instanceof Map<?, ?> m) {
                json = (Map<String, Object>) m;
            }
        } catch (RuntimeException ignored) {
            // 非 JSON 响应保留空 map
        }
        return new Resp(r.statusCode(), r.body(), json);
    }

    static Resp ask(int port, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/ask"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build());
    }

    static Resp get(int port, String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(5)).GET().build());
    }

    static void check(String name, boolean ok, Resp r) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.println((ok ? "[通过] " : "[失败] ") + name);
        if (r != null) {
            System.out.println("       HTTP " + r.code + " " + r.body);
        }
    }
}
