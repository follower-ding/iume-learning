package notesqa;

import java.util.List;

/**
 * 只用于验收第 4 条的测试回答器：故意引用一个不存在的片段，模拟「草稿引用了没检索到的片段」。
 * 默认服务不会用它；只有启动时加 --drafter misleading 才会用。
 */
public final class MisleadingDrafter implements Drafter {
    public static final String FAKE_ID = "notes/不存在的笔记.md#片段";

    @Override
    public String draft(String question, List<Retriever.Hit> passedHits) {
        return "这是一段编出来的草稿，引用了没有检索到的片段。 [" + FAKE_ID + "]";
    }
}
