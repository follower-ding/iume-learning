# AI 第 12 课笔记：流式输出

- 课程来源：follower-ding/ai-learning-lab 的 main，commit `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`（用 GitHub 只读接口按这个 SHA 读取）
- 读了：`lessons/12-streaming-output/README.md`、`lessons/12-streaming-output/exercise.py`，以及运行要用到的已学依赖 `src/ailab/` 下的 `streaming.py`、`rag.py`、`messages.py`、`chunking.py`、`corpus.py`、`embeddings.py`、`vectorstore.py`、`client.py`、`indexing.py`、`errors.py`、`tokens.py`、`redact.py`、`mock_front_desk.py`、`json_prompt.py`、`__init__.py`、`data/hotel_faq.json`
- 没看参考答案，没读 `tests/`，没读第 13 课及以后
- 状态：已本地跑通。笔记和作业已提交到 iume-learning 的独立分支 `cursor/ai-12-streaming-output`，**已提交，待知微验收**。未开第 13 课。

## 1. 复述：这一课在做什么

第 05 课的引用检查要看到完整的 `[faq-...]`，才能决定这段草稿是留下还是扔掉。可是真实接口可以一段一段地返回文字，半句假话常常比它后面的方括号先到。

这一课拿**同一段草稿**，并排走两种办法：

| 办法 | 中途屏幕 | 最终回答 |
| --- | --- | --- |
| 先收齐再检查（`buffer_then_check`） | 没有字，作废的半句不会出现 | 检查留下的草稿，或那句拒绝 |
| 边打印边检查（`print_while_checking`） | 每一段先推上屏幕，作废的半句会先出现 | 和上一行相同，半句不留 |

要分清两件事：**中途屏幕上有没有那半句**，和**最终回答里留不留下那半句**。两种办法只在「中途」不同，最终回答都是第 05 课检查的结果：该扔的整段换成「知识库里没有足够依据，不能回答。」，不会把半句和拒绝语拼在一起。

几条规矩：

- 边打印不是「全印完再说」。未知引用的 `]` 一闭合，后面的段就不再推。
- 还没看到完整引用时，不能拿前面的半句去做「缺少引用」的拒绝。第一段往往只有「……14:00。」，方括号还在后面，提前拒绝会把本来能留下的回答扔掉。缺引用要等流结束，再对整段做第 05 课的检查。
- 方括号没闭合（比如 `[faq-pool`）时，它还不是一条 `[faq-...]`。
- 一条未知引用让整段作废，连前面写对的半句也不留。
- 检索分数低于阈值时，两种办法都不调用模型，中途没有草稿，原因是 `low_score`。
- 第 05 课的 `RagPipeline.answer` 不改；第 06～08 课的工具协议不改。

## 2. 我是怎么把练习放好的（敲）

练习开头有：

```python
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "src"))
```

所以它要在「根目录/lessons/12-streaming-output/exercise.py」这种结构下跑，并从「根目录/src」找 `ailab`。本地 `_refs/ai-learning-lab` 还停在 5d7bf41（只有第 01～09 课），没有第 12 课。我没有 pull 覆盖它，而是按 main 的 SHA 把文件读下来，放进独立目录（这个目录不是 git 仓库，开始前不存在）：

```
/workspace/iume-learning/ai/12-streaming-output/
├── 课程README.md                         main 上第 12 课 README 的副本
├── _course_main/                         从 GitHub 读下来的原件（课程文件 + 依赖）
├── lessons/12-streaming-output/exercise.py   官方练习，原样复制（sha256 与下载件一致）
├── src/ailab/                            main 上运行所需的依赖模块副本
├── probes/                               改动实验的副本（A、B）和自写探针
├── 笔记草稿.md
└── 卡点与验收.md
```

## 3. 实际运行

### 3.1 官方练习

README 写的命令：

```bash
python lessons/12-streaming-output/exercise.py
```

结果：`python: command not found`，退出码 **127**。这台机器只有 `python3`（Python 3.13.5）。这不是练习本身失败。

改用（去掉 `OPENAI_API_KEY`，保证离线）：

```bash
env -u OPENAI_API_KEY python3 lessons/12-streaming-output/exercise.py
```

原始输出：

```
第 12 课 · 流式输出
同一段草稿并排走两种办法：先收齐再检查，以及边打印边检查。
引用检查要看到完整的 [faq-...] 才决定留还是扔。最终回答不保留被作废的半句。
入住问题。Mock 会带上 [faq-checkin]，这半句该留下。
先收齐再检查
  中途：（无）
  最终回答：入住时间：标准入住时间是下午 14:00。如果早到，前台可以免费寄存行李，房间需等到打扫完成才能进入。 来源：[faq-checkin]
  原因：ok
边打印边检查
  中途：入住时间：标准入住时间是下午 14:00。
  中途：如果早到，前台可以免费寄存行李，房间需等到打扫完成才能进入。
  中途： 来源：
  中途：[faq-checkin]
  最终回答：入住时间：标准入住时间是下午 14:00。如果早到，前台可以免费寄存行李，房间需等到打扫完成才能进入。 来源：[faq-checkin]
  原因：ok
模型写了 [faq-pool]，后面还多了一句「而且免费」。第 05 课会整段作废。
下面只印每种办法真正推到屏幕上的字。
先收齐再检查
  中途：（无）
  最终回答：知识库里没有足够依据，不能回答。
  原因：unknown_citation
边打印边检查
  中途：游泳池全天开放。
  中途：来源：
  中途：[faq-pool]
  最终回答：知识库里没有足够依据，不能回答。
  原因：unknown_citation
模型没写引用。检查要等到流结束才知道该扔。
先收齐再检查
  中途：（无）
  最终回答：知识库里没有足够依据，不能回答。
  原因：missing_citation
边打印边检查
  中途：下午 14:00 可以入住，不用看来源。
  最终回答：知识库里没有足够依据，不能回答。
  原因：missing_citation
游泳池几点开放？分数不够，两种办法都不调用模型，中途也没有草稿。
先收齐再检查
  中途：（无）
  最终回答：知识库里没有足够依据，不能回答。
  原因：low_score
边打印边检查
  中途：（无）
  最终回答：知识库里没有足够依据，不能回答。
  原因：low_score
```

退出码 **0**。对照 README「应当看到」：

- 入住问题：两种办法原因都是 `ok`，最终回答有 `14:00` 和 `[faq-checkin]`；先收齐中途「（无）」；边打印第一段「入住时间：标准入住时间是下午 14:00。」里没有 `[faq-`。✓
- `[faq-pool]` 草稿：先收齐中途「（无）」，最终回答是拒绝；边打印中途有「游泳池全天开放。」，没有「而且免费」；两种最终回答相同，都没有这半句。✓
- 没写引用的草稿：边打印中途有「14:00」和「不用看来源」，最终回答里没有，原因 `missing_citation`。✓
- 「游泳池几点开放？」：两种办法都是 `low_score`，中途没有字。✓

### 3.2 README 建议改一处：边打印的 `final_answer` 改成中途各段拼起来

在副本 `probes/A_final_is_streamed/src/ailab/streaming.py` 改，原件不动。diff 只有一行：

```diff
-        final_answer=policy.answer,
+        final_answer=("".join(streamed) if strategy == PRINT_WHILE_CHECKING else policy.answer),
```

关键输出：

```
边打印边检查
  中途：游泳池全天开放。
  中途：来源：
  中途：[faq-pool]
  最终回答：游泳池全天开放。来源：[faq-pool]
  原因：unknown_citation
边打印边检查时，最终回答必须清掉作废的半句。
```

退出码 **1**。和 README 说的一样：最终回答留下了「游泳池全天开放」。注意原因仍写着 `unknown_citation`，但回答内容已经不是拒绝语——原因字段和回答内容可以对不上。

### 3.3 README 再改一处：先收齐时把 `split_draft` 的每一段放进 `streamed`

在副本 `probes/B_buffer_streams/src/ailab/streaming.py` 改，diff：

```diff
     if strategy == PRINT_WHILE_CHECKING:
         streamed = _stream_until_unknown(draft, strong, hits)
+    else:
+        streamed = split_draft(draft)
```

练习输出在第一个场景就停了：

```
先收齐再检查
  中途：入住时间：标准入住时间是下午 14:00。
  中途：如果早到，前台可以免费寄存行李，房间需等到打扫完成才能进入。
  中途： 来源：
  中途：[faq-checkin]
  ...
先收齐再检查时，中途不该有字。整段要等检查完再给。
```

退出码 **1**。因为第一个场景（入住问题）先检查「先收齐中途不该有字」，就失败返回了，所以练习输出里**没有**走到 `[faq-pool]` 那个场景。我另外直接调用副本 B 的函数，看那个场景：

```
副本B 先收齐 streamed: ['游泳池全天开放。', '来源：', '[faq-pool]', ' 而且免费。'] | final: 知识库里没有足够依据，不能回答。 | reason: unknown_citation
```

这样先收齐的中途确实会出现作废的半句。

### 3.4 恢复与复跑

把 `src/ailab/streaming.py` 用 `_course_main` 的原件覆盖回去，`diff -r src/ailab _course_main/src/ailab` 显示一致；练习文件 sha256 仍是 `a7488444…d281`。复跑官方练习，退出码 **0**（写笔记后又复跑一次，仍是 0）。

### 3.5 自写探针 `probes/probe_streaming.py`（退出码 0）

```
ailab.streaming -> /workspace/iume-learning/ai/12-streaming-output/src/ailab/streaming.py
ailab.rag -> /workspace/iume-learning/ai/12-streaming-output/src/ailab/rag.py
ailab.client -> /workspace/iume-learning/ai/12-streaming-output/src/ailab/client.py
ailab.vectorstore -> /workspace/iume-learning/ai/12-streaming-output/src/ailab/vectorstore.py

'游泳池全天开放。来源：[faq-pool] 而且免费。' -> ['游泳池全天开放。', '来源：', '[faq-pool]', ' 而且免费。']
'下午 14:00 可以入住，不用看来源。' -> ['下午 14:00 可以入住，不用看来源。']
'14:00 可以入住。来源：[faq-check' -> ['14:00 可以入住。', '来源：', '[faq-check']
'' -> []
'English period. next.' -> ['English period. next.']

入住问题检索: faq-checkin 0.3957 strong / faq-checkout 0.1443 weak / faq-breakfast 0.1329 weak；min_score 0.2

前缀上做引用检查：
'入住时间：标准入住时间是下午 14:00。' -> missing_citation | 流中判未知引用闭合? False
'游泳池全天开放。来源：[faq-pool' -> missing_citation | 流中判未知引用闭合? False
'游泳池全天开放。来源：[faq-pool]' -> unknown_citation | 流中判未知引用闭合? True
'入住时间是下午 14:00。[faq-checkin]' -> ok

方括号没闭合：
'14:00 可以入住。来源：[faq-checkin' print_while_checking streamed ['14:00 可以入住。', '来源：', '[faq-checkin'] | final '知识库里没有足够依据，不能回答。' | reason missing_citation
'14:00 可以入住。来源：[faq-checkin]' print_while_checking ... | reason ok

游泳池几点开放？ [('faq-breakfast', 0.0), ('faq-cancel', 0.0), ('faq-checkin', 0.0)] strong: []

与第 05 课 RagPipeline.answer 对比：所试的 6 组，两种办法的最终回答都和第 05 课相同（True）

未知引用在开头：print_while_checking streamed ['[faq-pool]'] | final 拒绝 | reason unknown_citation

不认识的 strategy -> ValueError: strategy 只能是 buffer_then_check 或 print_while_checking
```

## 4. 为什么能跑（原理）

### 4.1 解释器和模块从哪来

- 终端执行 `python3 文件.py`，操作系统启动 Python 3.13.5 解释器，从上到下执行这个文件。
- 练习先把 `parents[2]/src` 插到 `sys.path` 最前面，之后 `from ailab.streaming import ...` 就去 `src/ailab/streaming.py` 找。探针打印了实际加载路径，确认是本目录的副本，不是别处装的包。
- `streaming.py` 又导入 `ailab.rag`，`rag.py` 再导入 `client`、`embeddings`、`indexing`、`vectorstore` 等，所以整个依赖链都要放在同一个 `src/ailab/` 里。
- `if __name__ == "__main__": raise SystemExit(main())`：直接运行时执行 `main()`，它返回的 0 或 1 就是进程退出码。

### 4.2 流式和一次返回的差别

- 一次返回：`pipeline.client.complete(...)` 一次把整段草稿给回来。离线练习没有打开流式接口，`complete` 仍然一次返回整段。
- 流式：真实接口会把回答切成小块陆续送来，先到的块里可能还没有引用。
- 这一课用 `split_draft(draft)` 把已经拿到的整段切开，**当作**逐段到达。所以它是「逐段返回的替身」，不是第二条网络连接。程序其实早就拿到了整段，只是假装一段段看。

### 4.3 分片怎么切

`split_draft` 一个字一个字往后看：

- 遇到 `。`，把前面攒的字连同句号作为一段。
- 遇到 `[`，先把前面攒的字作为一段，再从 `[` 找到 `]`，把 `[...]` 单独作为一段；找不到 `]`，就从 `[` 到结尾单独作为一段，而且不当成写完的引用。
- 只认中文句号 `。`，英文句点 `.` 不切（探针里 `'English period. next.'` 没被切）。

所以「游泳池全天开放。来源：[faq-pool] 而且免费。」切成 4 段：`游泳池全天开放。`、`来源：`、`[faq-pool]`、` 而且免费。`。

### 4.4 一次 `answer_streaming` 怎么走

1. `strategy` 不是两种之一就报 `ValueError`。
2. `pipeline.retrieve` 检索，挑出分数 ≥ `min_score`（0.2）的 `strong`。
3. `strong` 为空：不调用模型，`streamed=[]`，最终回答是拒绝，原因 `low_score`。
4. 否则 `client.complete` 拿到整段 `draft`，**马上**用 `apply_citation_policy(draft, strong, hits)` 对整段做第 05 课检查，得到 `policy`。
5. 先收齐：`streamed` 保持空列表。边打印：`streamed = _stream_until_unknown(...)`。
6. 返回 `StreamingAnswer`，其中 `final_answer=policy.answer`、`reason=policy.reason`。**最终回答永远取整段检查的结果**，和 `streamed` 无关。这就是两种办法最终回答相同、并且和第 05 课 `RagPipeline.answer` 相同的原因。

`_stream_until_unknown`：每来一段就加进 `shown` 并拼进 `buffer`，然后检查 `_unknown_citation_closed(buffer, ...)`；为真就 `break`，后面的段不再加入。

`_unknown_citation_closed`：如果 `buffer` 里最后一个 `[` 在最后一个 `]` 后面，说明方括号还没闭合，返回 `False`；否则对当前前缀调用 `apply_citation_policy`，只有结果是 `unknown_citation` 才停。前缀是 `missing_citation` 不会停，所以缺引用时会把所有段都推完，最后由整段检查决定。

### 4.5 什么时候能当完整答案

- 只有流结束、拿到整段之后，才能判断「有没有引用」。半句到的时候方括号还在后面，此时做检查会得到 `missing_citation`（探针里前缀「入住时间：标准入住时间是下午 14:00。」就是 `missing_citation`），会误扔。
- 未知引用可以提前知道：`[faq-pool]` 的 `]` 一闭合，就能确定它不在这次检索到且过阈值的 id 里，后面的段不用再推。但它只决定「后面还推不推」，最终回答仍看整段检查。
- 引用成立时（`ok`），边打印的各段拼起来去空格后等于最终回答；被作废时不等于，最终回答是拒绝。

### 4.6 草稿从哪来

- 入住问题不传 client，用 `MockChatClient()`。system 里有【检索资料】时，`mock_front_desk._rag_response` 取资料里第一个 `[faq-...]`，拼成「正文 来源：[id]」。
- 另外两个场景用练习里的 `FixedClient`，不管问什么都返回同一段写好的草稿，并记录 `calls`，用来证明分数不够时模型没被调用。

## 5. 能力边界

- 全程离线，没有联网、没有真实流式接口、没有真实模型、没有密钥。`streamed` 是事后算出来的列表，练习是在函数返回后一次性打印「中途」，没有真正的逐段延迟显示。
- 分片规则是课程自己定的（句号和方括号），不是真实接口的分块方式。真实流可能在任意位置切开，比如把 `[faq-` 和 `pool]` 分到两块。
- 引用检查只看 `[faq-...]` 格式的 id 在不在这次合格检索结果里，不判断正文内容对不对。
- `FixedClient` 是固定草稿，不代表真实模型会这样写。
- 这一课不涉及第 06～08 课的工具调用，也不涉及第 10 课的重排序。

## 6. 口头自查（我的回答）

1. 「游泳池全天开放。」到了、`[faq-pool]` 还没到时，还不知道后面会不会带引用、带的是哪个 id。这时做检查，前面的半句里没有引用，只会得到 `missing_citation`；可后面可能跟着一个合格的 `[faq-checkin]`。所以要等流结束、整段到齐再判断。
2. 一条未知引用让整段作废，包括前面那半句。最终回答用的是整段检查的结果，也就是第 05 课那句拒绝。半句后面再接拒绝，会把已经作废的假话留在最终回答里，看起来像「前半句成立，只是后面不行」。
3. 先收齐时 `streamed` 一直是空列表，什么都不往外推，等整段检查完才给最终回答，所以客人连半句都看不到。中途的「（无）」表示检查完成前推到屏幕上的段是空的；最终回答是检查之后留给客人的那一次输出。

## 7. 提交说明

- 作业目录：`homework/ai/12-streaming-output/`（`README.md`、`exercise.py`、`probe_streaming.py`、`卡点与验收.md`、`.gitignore`）。`exercise.py` 除了把开头的 `sys.path` 改成导入已安装的 `ailab`，正文与官方原件相同；`probe_streaming.py` 也做了同样的改动。
- 提交前在作业目录新建干净的 `.venv`，按 README 安装固定课程提交 `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`，运行 `exercise.py` 和 `probe_streaming.py`。结果见 `卡点与验收.md`。
- 课程库源码、讲义 README、`_course_main/`、改动实验副本 `probes/A_*`、`probes/B_*` 都没有提交。
- 提交 SHA 不在本文件里预填，以本分支上的提交和 PR 为准。正式验收待知微，不把跑通写成已经通过。
