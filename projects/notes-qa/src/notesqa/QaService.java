package notesqa;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 串起：空白检查 → 检索 → 门槛 → 草稿 → 引用检查。 */
public final class QaService {
    public static final String REFUSAL = "笔记里没有足够依据，我不能回答。";
    public static final String BLANK_REFUSAL = "问题是空的，请输入一个问题。";
    public static final String BAD_CITATION_REFUSAL = "回答草稿引用了这次没有检索到或没过线的片段，整段作废。";

    private final Retriever retriever;
    private final Drafter drafter;
    private final double minScore;
    private final int topK;

    public QaService(Retriever retriever, Drafter drafter) {
        this(retriever, drafter, Retriever.MIN_SCORE, Retriever.TOP_K);
    }

    public QaService(Retriever retriever, Drafter drafter, double minScore, int topK) {
        this.retriever = retriever;
        this.drafter = drafter;
        this.minScore = minScore;
        this.topK = topK;
    }

    public QaResult ask(String question) {
        if (question == null || question.strip().isEmpty()) {
            return refused(BLANK_REFUSAL, "blank_question", List.of());
        }
        List<Retriever.Hit> hits = retriever.search(question, topK, minScore);
        List<QaResult.Retrieved> retrieved = new ArrayList<>();
        List<Retriever.Hit> passed = new ArrayList<>();
        for (Retriever.Hit h : hits) {
            retrieved.add(new QaResult.Retrieved(h.chunk().id(), round(h.score()), round(h.coverage()), h.passed()));
            if (h.passed()) {
                passed.add(h);
            }
        }
        if (passed.isEmpty()) {
            return refused(REFUSAL, "low_score", retrieved);
        }

        String draft = drafter.draft(question, passed);

        Set<String> allowed = new LinkedHashSet<>();
        Map<String, Retriever.Hit> byId = new HashMap<>();
        for (Retriever.Hit h : passed) {
            allowed.add(h.chunk().id());
            byId.put(h.chunk().id(), h);
        }
        CitationChecker.Check check = CitationChecker.check(draft, allowed);
        if (check.failure() != null) {
            return refused(BAD_CITATION_REFUSAL, check.failure(), retrieved);
        }
        List<QaResult.Citation> citations = new ArrayList<>();
        for (String id : check.cited()) {
            Retriever.Hit h = byId.get(id);
            citations.add(new QaResult.Citation(id, h.chunk().file(), round(h.score())));
        }
        return new QaResult("answered", draft, citations, null, retrieved);
    }

    private static QaResult refused(String text, String reason, List<QaResult.Retrieved> retrieved) {
        return new QaResult("refused", text, List.of(), reason, retrieved);
    }

    static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
