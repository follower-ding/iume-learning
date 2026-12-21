# 笔记问答台 · 设计（先设计，后写代码）

作者：iume。面试项目，Java 后端 + 本机 HTTP + 离线检索问答。

## 1. 要解决什么问题

我的学习笔记在本仓 `notes/`，一共 60 多个 Markdown 文件。想问「虚拟线程适合什么」，就得自己翻文件。

笔记问答台要做的事：在本机起一个 HTTP 服务，收到一个问题后，

- 在 `notes/` 里找出相关片段；
- 如果相关片段的分数够高，就根据这些片段给出一段**离线草稿**回答，并标明回答引用了哪些片段；
- 如果笔记里没有相关内容，就返回**固定拒绝**，不编答案；
- 如果草稿引用了这次没有检索到、或者没过门槛的片段，就**整段拒绝**。

和「课记引」的区别：课记引（分支 `cursor/keji-cite-bfeb`，`projects/keji-cite/`）是 Python 命令行，只摘录原文，没有生成，也没有 HTTP。本项目有本机 HTTP 接口、离线草稿和引用检查，代码从零写，没有复制课记引。

不做的事：不联网，不读密钥，不调用真实模型，不部署。默认草稿来自本地的假回答器，它只会摘录，不会推理。

## 2. 模块怎么分

所有代码在 `src/notesqa/`，包名 `notesqa`。

| 模块 | 类 | 负责什么 |
| --- | --- | --- |
| 资料加载 | `NotesLoader` | 只读 `notes/*.md`，按 `##` 二级标题切成片段。片段 id 形如 `notes/java-32-concurrency.md#卡过啥`。切完后资料不再改动。 |
| 检索 | `Retriever` | 把问题和每个片段都变成「词」：英文/数字按连续串，中文按相邻两个字（bigram）。用 BM25 给每个片段打分，按分数从高到低取前 `topK`（默认 3）。平分时按 id 排序，保证结果可复现。BM25 负责排序。 |
| 门槛 | `Retriever` 的过线条件 | 一个片段要同时满足三条才算过线：① BM25 ≥ 2.0；② 覆盖率 ≥ 0.5；③ 命中的内容词至少 2 个，或者问题的内容词至少一半在笔记里出现过。**覆盖率** = 片段命中的「笔记里出现过的内容词」的 idf 之和 ÷ 问题里「笔记里出现过的内容词」的 idf 之和。**内容词** = 去掉含「什么、怎么、的、了」等虚字的中文 bigram。一条片段都不过线，就走固定拒绝 `low_score`，**不调用回答器**。这些门槛只对本仓笔记有效，不是通用常数。为什么不只用 BM25：第一次实现只看 BM25 ≥ 2.0，「红烧肉怎么做」因为「怎么」拿到 4.66 分，被当成相关问题回答了。 |
| 草稿 | `Drafter`（接口）、`OfflineDrafter`（默认） | 根据过线片段生成草稿文本。默认实现取第一条过线片段的前两句原文，末尾加上 `[片段id]`。完全在本地，是假的回答器。测试里另有一个会乱引用的实现，用来验证引用检查。 |
| 引用检查 | `CitationChecker` | 从草稿里找出所有 `[...]`。草稿没有引用 → `missing_citation`；任何一个引用不在「这次检索且过线」的 id 集合里 → `unknown_citation`。两种都整段拒绝，草稿正文不返回。 |
| 问答流程 | `QaService` | 按顺序串起上面几步，产出 `QaResult`（是否回答、回答文本、引用列表、拒绝原因）。 |
| HTTP 接口 | `NotesQaServer` | 用 JDK 自带的 `com.sun.net.httpserver.HttpServer`，只监听 `127.0.0.1`。`POST /ask`，正文 JSON `{"question": "..."}`。`GET /health` 返回状态。方法不对回 405，正文过大回 413，JSON 不合法回 400。 |
| JSON | `Json` | 自己写的最小 JSON 读写：解析请求里的 `question` 字符串，输出响应时正确转义引号、反斜杠和控制字符。不引第三方库。 |
| 入口 | `Main` | 命令行启动服务。`--notes` 指定资料目录，`--port` 指定端口，`--port 0` 让系统选空闲端口并打印实际端口。 |
| 验收 | `test/notesqa/AcceptanceTest` | 在进程内起服务（端口 0），用 `HttpClient` 发真实 HTTP 请求，逐条检查 7 条验收。任何一个断言失败就以非 0 退出。 |

### 请求从进来到返回

```
客户端 POST /ask {"question": "虚拟线程适合什么"}
  │
  ▼
NotesQaServer：只收 POST；读正文（上限 16 KiB）；Json 解析出 question
  │  正文不是合法 JSON / 没有 question 字段 → 400 invalid_request
  ▼
QaService.ask(question)
  1. question 去掉空白后为空 → 拒绝 blank_question
  2. Retriever：对全部片段算 BM25 分，取前 topK
  3. 丢掉没过线的片段（BM25、覆盖率、命中词数三条）；一条不剩 → 拒绝 low_score（不调用 Drafter）
  4. Drafter.draft(question, 过线片段) → 草稿文本（默认 OfflineDrafter，本地摘录 + [id]）
  5. CitationChecker：草稿里的每个 [id] 必须在过线 id 集合里
       没有引用 → 拒绝 missing_citation；有不在集合里的 → 拒绝 unknown_citation
  6. 全部通过 → answered，返回草稿和它引用的片段（id、文件、分数）
  │
  ▼
NotesQaServer：把 QaResult 写成 JSON 返回
```

响应 JSON 字段：

- `status`：`answered` 或 `refused`
- `answer`：回答或固定拒绝语
- `citations`：回答引用的片段列表，每项有 `id`、`file`、`score`；拒绝时为空
- `reason`：拒绝原因，`blank_question` / `low_score` / `missing_citation` / `unknown_citation` / `invalid_request`；回答时为 `null`
- `retrieved`：这次检索到的片段和分数，以及是否过线，方便讲清楚为什么回答或拒绝

HTTP 状态码：正常处理（回答或业务拒绝）都是 200，业务结果看 `status` 和 `reason`；请求本身不合法才用 4xx。

## 3. 怎样验收

| # | 验收 | 怎么验证 |
| --- | --- | --- |
| 1 | 按 README 能在干净环境构建并运行 | 从远端重新 clone，切到本分支，`./build.sh`，`./run.sh`，`curl` 提问 |
| 2 | 相关问题返回答案，引用都来自这次检索且过线的片段 | `虚拟线程适合什么` → `answered`，引用非空，每个引用的 id 都在 `retrieved` 里且 `passed=true` |
| 3 | 无关问题走固定拒绝 | `红烧肉怎么做` → `refused`，`reason=low_score`，固定拒绝语，回答器调用次数不变。不用「游泳池几点开放」，因为这句话原样写在 `notes/ai-01-llm-api.md` 里，对本仓笔记来说它是有依据的 |
| 4 | 草稿引用了没检索到的片段时整段拒绝 | 用 `--drafter misleading` 启动乱引用回答器，它引用 `[notes/不存在的笔记.md#片段]` → `refused`，`reason=unknown_citation`，回答里没有草稿正文 |
| 5 | 空白问题拒绝 | `"   "` → `refused`，`reason=blank_question` |
| 6 | 默认离线 | 代码里没有任何网络客户端、不读环境变量和 `.env`；在断网的网络命名空间里跑测试 |
| 7 | 能讲清路径 | README 写请求路径；响应里的 `retrieved` 能对照每一步 |

失败时不改期望来过关；如果门槛或切分不合适，改的是实现，并在 README 写明原因。
