package notesqa;

import java.util.List;

/** 根据过线片段生成回答草稿。默认实现必须是本地、离线的。 */
public interface Drafter {
    String draft(String question, List<Retriever.Hit> passedHits);
}
