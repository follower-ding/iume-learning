package notesqa;

import java.util.ArrayList;
import java.util.List;

/**
 * 离线假回答器：摘录第一条过线片段里最相关的最多两句原文，末尾加 [片段id]。
 * 不联网、不调用模型，只是摘录，不做推理。
 */
public final class OfflineDrafter implements Drafter {
    @Override
    public String draft(String question, List<Retriever.Hit> passedHits) {
        Chunk top = passedHits.get(0).chunk();
        List<String> sentences = sentences(top.text());
        List<String> q = new ArrayList<>();
        for (String t : Retriever.tokenize(question)) {
            if (!Retriever.isNoise(t)) {
                q.add(t);
            }
        }
        // 选出和问题重合词最多的句子；只在正文里选，不选标题行。
        List<Integer> order = new ArrayList<>();
        for (int i = 1; i < sentences.size(); i++) {
            order.add(i);
        }
        order.sort((a, b) -> {
            int c = Integer.compare(overlap(sentences.get(b), q), overlap(sentences.get(a), q));
            return c != 0 ? c : Integer.compare(a, b);
        });
        // 只要有和问题重合的句子，就只从这些句子里摘；一句都没有时才退回按原文顺序取。
        List<Integer> relevant = new ArrayList<>();
        for (int idx : order) {
            if (overlap(sentences.get(idx), q) > 0) {
                relevant.add(idx);
            }
        }
        List<Integer> pool = relevant.isEmpty() ? order : relevant;
        List<Integer> picked = new ArrayList<>(pool.subList(0, Math.min(2, pool.size())));
        picked.sort(Integer::compare);
        StringBuilder sb = new StringBuilder("根据笔记摘录：");
        String sep = "";
        if (picked.isEmpty()) {
            sb.append(sentences.isEmpty() ? top.heading() : sentences.get(0));
        }
        for (int idx : picked) {
            String piece = sentences.get(idx);
            sb.append(sep).append(piece);
            sep = " ";
        }
        sb.append(" [").append(top.id()).append("]");
        return sb.toString();
    }

    private static int overlap(String sentence, List<String> q) {
        List<String> st = Retriever.tokenize(sentence);
        int c = 0;
        for (String t : new java.util.HashSet<>(q)) {
            if (st.contains(t)) {
                c++;
            }
        }
        return c;
    }

    static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        boolean inCode = false;
        for (String line : text.split("\n")) {
            String l = line.strip();
            if (l.startsWith("```")) {
                inCode = !inCode;
                continue;
            }
            // 跳过代码块、表格分隔行、纯符号行
            if (inCode || l.isEmpty() || l.matches("^[\\s|:-]+$") || l.matches("^[^\\p{IsHan}a-zA-Z0-9]*$")) {
                continue;
            }
            StringBuilder cur = new StringBuilder();
            for (int i = 0; i < l.length(); i++) {
                char ch = l.charAt(i);
                cur.append(ch);
                if (ch == '。' || ch == '；' || ch == '！' || ch == '？') {
                    out.add(cur.toString().strip());
                    cur.setLength(0);
                }
            }
            if (!cur.toString().isBlank()) {
                out.add(cur.toString().strip());
            }
        }
        return out;
    }
}
