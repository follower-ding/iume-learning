package notesqa;

import java.util.List;

/** 一次问答的结果。 */
public record QaResult(
        String status,
        String answer,
        List<Citation> citations,
        String reason,
        List<Retrieved> retrieved) {

    public record Citation(String id, String file, double score) {}

    public record Retrieved(String id, double score, double coverage, boolean passed) {}

    public boolean answered() {
        return "answered".equals(status);
    }
}
