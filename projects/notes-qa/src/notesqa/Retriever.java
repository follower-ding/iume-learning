package notesqa;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 本地 BM25 检索。
 * 分词：英文/数字按连续串；中文按相邻两个字（bigram），单个汉字单独成词。
 * BM25 负责排序；是否「过线」还要看覆盖率和命中词数，见 search。
 */
public final class Retriever {
    public static final double MIN_SCORE = 2.0;
    public static final int TOP_K = 3;
    public static final double MIN_COVERAGE = 0.5;
    /** 虚字：含这些字的中文 bigram 不作为内容词。 */
    static final String STOP = "的了是在和与就都也要会把被这那个什么怎么怎样如何哪些吗呢吧啊请问一下我你他它有没不为之用能可以区别";
    private static final double K1 = 1.2;
    private static final double B = 0.75;

    public record Hit(Chunk chunk, double score, double coverage, boolean passed) {}

    private final List<Chunk> chunks;
    private final List<Map<String, Integer>> termFreqs = new ArrayList<>();
    private final int[] lengths;
    private final Map<String, Integer> docFreq = new HashMap<>();
    private final double avgLength;

    public Retriever(List<Chunk> chunks) {
        this.chunks = List.copyOf(chunks);
        this.lengths = new int[chunks.size()];
        long total = 0;
        for (int i = 0; i < chunks.size(); i++) {
            Map<String, Integer> tf = new HashMap<>();
            List<String> terms = tokenize(chunks.get(i).text());
            for (String t : terms) {
                tf.merge(t, 1, Integer::sum);
            }
            termFreqs.add(tf);
            lengths[i] = terms.size();
            total += terms.size();
            for (String t : tf.keySet()) {
                docFreq.merge(t, 1, Integer::sum);
            }
        }
        this.avgLength = chunks.isEmpty() ? 0 : (double) total / chunks.size();
    }

    public int size() {
        return chunks.size();
    }

    public List<Hit> search(String question, int topK, double minScore) {
        return search(question, topK, minScore, MIN_COVERAGE);
    }

    /**
     * 返回前 topK 个片段，按 BM25 降序；平分按 id 升序。BM25 为 0 的不返回。
     *
     * 过线条件（三条同时满足）：
     * 1. BM25 >= minScore；
     * 2. 覆盖率 coverage >= minCoverage。覆盖率 = 片段命中的「笔记里出现过的内容词」的 idf 之和
     *    / 问题里「笔记里出现过的内容词」的 idf 之和。内容词 = 去掉含虚字（什么、怎么、的、了……）的中文 bigram。
     * 3. 命中的内容词至少 2 个，或者问题的内容词至少一半在笔记里出现过（knownRatio >= 0.5）。
     *    这一条挡掉「只有一个常见词碰巧出现在笔记里」的无关问题，例如「附近有什么好吃的」只命中「附近」。
     */
    public List<Hit> search(String question, int topK, double minScore, double minCoverage) {
        Set<String> query = new HashSet<>(tokenize(question));
        Set<String> content = new HashSet<>();
        for (String t : query) {
            if (!isNoise(t)) {
                content.add(t);
            }
        }
        Set<String> known = new HashSet<>();
        double knownIdf = 0;
        for (String t : content) {
            if (docFreq.getOrDefault(t, 0) > 0) {
                known.add(t);
                knownIdf += idf(t);
            }
        }
        double knownRatio = content.isEmpty() ? 0 : (double) known.size() / content.size();

        List<Hit> hits = new ArrayList<>();
        int n = chunks.size();
        for (int i = 0; i < n; i++) {
            double score = 0;
            Map<String, Integer> tf = termFreqs.get(i);
            for (String t : query) {
                Integer f = tf.get(t);
                if (f == null) {
                    continue;
                }
                double norm = f * (K1 + 1) / (f + K1 * (1 - B + B * lengths[i] / avgLength));
                score += idf(t) * norm;
            }
            if (score <= 0) {
                continue;
            }
            double matchedIdf = 0;
            int matched = 0;
            for (String t : known) {
                if (tf.containsKey(t)) {
                    matchedIdf += idf(t);
                    matched++;
                }
            }
            double coverage = knownIdf == 0 ? 0 : matchedIdf / knownIdf;
            boolean passed = score >= minScore
                    && coverage >= minCoverage
                    && (matched >= 2 || knownRatio >= 0.5);
            hits.add(new Hit(chunks.get(i), score, coverage, passed));
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed()
                .thenComparing(h -> h.chunk().id()));
        return List.copyOf(hits.subList(0, Math.min(topK, hits.size())));
    }

    private double idf(String t) {
        int n = chunks.size();
        int df = docFreq.getOrDefault(t, 0);
        return Math.log(1 + (n - df + 0.5) / (df + 0.5));
    }

    /** 中文 bigram 里只要有一个虚字就算虚词；英文/数字词不算虚词。 */
    static boolean isNoise(String t) {
        if (t.chars().allMatch(c -> c < 128)) {
            return false;
        }
        return t.codePoints().anyMatch(c -> STOP.indexOf(c) >= 0);
    }

    static List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        String s = text.toLowerCase(Locale.ROOT);
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (isAsciiWord(c)) {
                int j = i;
                while (j < s.length() && (isAsciiWord(s.charAt(j)) || s.charAt(j) == '_' || s.charAt(j) == '.')) {
                    j++;
                }
                String w = s.substring(i, j);
                while (w.endsWith(".")) {
                    w = w.substring(0, w.length() - 1);
                }
                if (!w.isEmpty()) {
                    out.add(w);
                }
                i = j;
            } else if (isCjk(c)) {
                int j = i;
                while (j < s.length() && isCjk(s.charAt(j))) {
                    j++;
                }
                if (j - i == 1) {
                    out.add(s.substring(i, j));
                } else {
                    for (int k = i; k + 1 < j; k++) {
                        out.add(s.substring(k, k + 2));
                    }
                }
                i = j;
            } else {
                i++;
            }
        }
        return out;
    }

    private static boolean isAsciiWord(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    private static boolean isCjk(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN;
    }
}
