package notesqa;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 只读地加载 notes/*.md，按 ## 二级标题切成片段。 */
public final class NotesLoader {
    private NotesLoader() {}

    public static List<Chunk> load(Path notesDir) throws IOException {
        if (!Files.isDirectory(notesDir)) {
            throw new IOException("找不到笔记目录: " + notesDir);
        }
        List<Path> files;
        try (Stream<Path> s = Files.list(notesDir)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".md"))
                     .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                     .toList();
        }
        List<Chunk> chunks = new ArrayList<>();
        for (Path file : files) {
            String rel = "notes/" + file.getFileName();
            String content = Files.readString(file, StandardCharsets.UTF_8);
            chunks.addAll(split(rel, content));
        }
        return List.copyOf(chunks);
    }

    static List<Chunk> split(String rel, String content) {
        List<Chunk> out = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        String heading = "开头";
        StringBuilder body = new StringBuilder();
        boolean inCode = false;
        for (String line : content.split("\n", -1)) {
            if (line.strip().startsWith("```")) {
                inCode = !inCode;
            }
            if (!inCode && line.startsWith("## ")) {
                addChunk(out, seen, rel, heading, body.toString());
                heading = line.substring(3).strip();
                body.setLength(0);
            } else if (!inCode && line.startsWith("# ")) {
                // 文件标题也放进正文，帮助检索到是哪一课
                body.append(line.substring(2)).append('\n');
            } else {
                body.append(line).append('\n');
            }
        }
        addChunk(out, seen, rel, heading, body.toString());
        return out;
    }

    private static void addChunk(List<Chunk> out, Map<String, Integer> seen, String rel, String heading, String text) {
        String t = text.strip();
        if (t.isEmpty()) {
            return;
        }
        int n = seen.merge(heading, 1, Integer::sum);
        String id = rel + "#" + heading + (n > 1 ? "-" + n : "");
        out.add(new Chunk(id, rel, heading, heading + "\n" + t));
    }
}
