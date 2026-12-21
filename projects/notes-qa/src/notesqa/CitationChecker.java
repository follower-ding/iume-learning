package notesqa;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 检查草稿里的 [引用] 是否都落在「这次检索且过线」的片段上。 */
public final class CitationChecker {
    private static final Pattern CITE = Pattern.compile("\\[([^\\[\\]\\n]+)");

    public record Check(List<String> cited, String failure) {}

    private CitationChecker() {}

    public static Check check(String draft, Set<String> allowedIds) {
        LinkedHashSet<String> cited = new LinkedHashSet<>();
        Matcher m = CITE.matcher(draft == null ? "" : draft);
        while (m.find()) {
            cited.add(m.group(1).strip());
        }
        if (cited.isEmpty()) {
            return new Check(List.of(), "missing_citation");
        }
        for (String id : cited) {
            if (!allowedIds.contains(id)) {
                return new Check(new ArrayList<>(cited), "unknown_citation");
            }
        }
        return new Check(new ArrayList<>(cited), null);
    }
}
