package notesqa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 启动笔记问答台。用法：java notesqa.Main [--notes 目录] [--port 端口] [--drafter offline|misleading] */
public final class Main {
    public static void main(String[] args) throws Exception {
        Path notes = null;
        int port = 8765;
        String drafterName = "offline";
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--notes" -> notes = Path.of(args[++i]);
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--drafter" -> drafterName = args[++i];
                default -> {
                    System.err.println("未知参数: " + args[i]);
                    System.exit(2);
                }
            }
        }
        if (notes == null) {
            notes = findNotes();
        }
        List<Chunk> chunks = NotesLoader.load(notes);
        Drafter drafter;
        switch (drafterName) {
            case "offline" -> drafter = new OfflineDrafter();
            case "misleading" -> drafter = new MisleadingDrafter();
            default -> throw new IllegalArgumentException("--drafter 只能是 offline 或 misleading: " + drafterName);
        }
        QaService service = new QaService(new Retriever(chunks), drafter);
        NotesQaServer server = new NotesQaServer(service, chunks.size(), port);
        server.start();
        System.out.println("笔记问答台已启动：http://127.0.0.1:" + server.port()
                + "  资料=" + notes.toAbsolutePath().normalize() + "  片段数=" + chunks.size()
                + "  门槛=" + Retriever.MIN_SCORE + "  回答器=" + drafterName + "  离线，不联网");
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
    }

    /** 从当前目录往上找 notes/，这样在仓根或 projects/notes-qa 下都能启动。 */
    static Path findNotes() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 4 && dir != null; i++) {
            Path candidate = dir.resolve("notes");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("找不到 notes/ 目录，请用 --notes 指定");
    }
}
