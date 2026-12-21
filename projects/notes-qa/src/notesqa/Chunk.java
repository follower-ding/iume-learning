package notesqa;

/** 笔记里的一个片段：一个 Markdown 文件中某个 ## 小节。 */
public record Chunk(String id, String file, String heading, String text) {}
