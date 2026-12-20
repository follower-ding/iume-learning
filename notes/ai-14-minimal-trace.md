# AI 第 14 课笔记：最小追踪

课程：follower-ding/ai-learning-lab main `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`，目录 `lessons/14-minimal-trace/`
学习目录：`/workspace/iume-learning/ai/14-minimal-trace/`
状态：已本地跑通。笔记和作业提交到 iume-learning 的独立分支 `cursor/ai-14-minimal-trace`，**已提交，待知微验收**。未开第 15 课。

## 0. 读了哪些文件

都用 GitHub 只读接口按上面的 SHA 读取，没有 pull 本地 `_refs/ai-learning-lab`（它仍停在 `5d7bf41`，工作区干净）。

- 课程文件：`lessons/14-minimal-trace/README.md`、`lessons/14-minimal-trace/exercise.py`
- README「先读哪段代码」点名的库文件：`src/ailab/trace.py`（`TraceRecord`、`trace_rag`、`trace_agent`、`emit_trace`）、`src/ailab/redact.py`、`src/ailab/rag.py`（看 `low_score`、`missing_citation`、`unknown_citation` 各在哪写下）
- 为讲清工具路径的步数，另读了 `src/ailab/agent.py` 里的 `AgentStep`、`AgentResult` 和 `run_agent` 记步的位置
- 运行所需依赖（只放本地副本）：`src/ailab/` 下全部模块和 `data/`（`eval_cases.json`、`hotel_faq.json`、`hotel_policy.md`、`hybrid_queries.json`）
- 没有看参考答案，没有读第 15 课，没有读或运行 `tests/test_trace.py`。

每个文件都用 `git hash-object` 和该 SHA 的 Git tree 里的 blob SHA 对过，56 个文件全部一致。`_course_main/` 是原样副本；`lessons/`、`src/` 是运行用的工作副本。改动实验只动工作副本，改完已恢复（恢复后 `src/ailab/trace.py` 的 blob 仍是 `6a15a9a9…`，与原件一致）。

## 1. 复述

第 08 课有两种失败，客人看到的都是同一句「知识库里没有足够依据，不能回答。」：一种是检索最高分没过阈值，一种是检索过了线、但引用检查把草稿扔了。只看这句话，分不清是哪一种。

这一课在作答**之后**另记一张追踪，不参加作答。六个字段，各一行：问题、最高分、拒绝原因、工具名、步数、停止原因。先打印到标准输出；要留档时，再把同一段已经脱敏的文字写入文件。

- `trace_rag` 读一次已经算完的 `RagAnswer`；`trace_agent` 读一次已经跑完的 `AgentResult`。`RagPipeline.answer` 不改，第 06 到 13 课的默认路径也不改。
- 检索路径：最高分是这次命中里的最高余弦，没有命中是（无）；拒绝时拒绝原因写 `reason`（`low_score`、`missing_citation`、`unknown_citation`），没拒绝就空着，打印成（无）；工具名（无），步数 0；停止原因是 `reason`，答成了时是 `ok`。
- 工具路径：最高分（无），拒绝原因（无）；工具名是实际出现过的工具名，去重；步数是 `steps` 的长度；停止原因是 `final`、`clarify`、`max_steps`、`repeated_tool`、`unknown_tool`。
- 给客人的那句拒绝**不写进追踪**。两种失败的回答一样，抄进拒绝原因就又分不清了。
- `refuse-pool`（游泳池几点开放？）最高分 0，低于 0.2，模型没被调用，拒绝原因 `low_score`。
- `cite-checkin`（入住时间是什么时候？）最高分约 0.396，已过线。草稿换成「游泳池全天开放。来源：[faq-pool]」时是 `unknown_citation`；草稿里没有 `[faq-...]` 时是 `missing_citation`。
- 写了「延迟退房 3 小时要多少钱？」：工具名 `quote_late_checkout`，步数 2，停止原因 `final`。没写小时数（延迟退房怎么收费？）：工具名（无），步数 1，停止原因仍是 `final`。
- 问题、工具名和打印前的每个字符串字段都走已有的 `ailab.redact.redact`，`sk-...` 和 `Bearer ...` 变成 `[redacted]`。
- 允许列表仍只有 `lookup_policy` 和 `quote_late_checkout`。追踪只记名字，不执行新工具。

口头自查：

1. 游泳池和引用了 `[faq-pool]` 的入住问题，客人看到同一句。追踪里「拒绝原因」这一行说明它们不是同一种失败：前者 `low_score`，后者 `unknown_citation`。「最高分」也能对上：游泳池的三次命中都是 0.0，因为问题里的字和资料对不上，最高 0 低于 0.2；入住问题命中了 `faq-checkin`，约 0.396，过了 0.2，所以失败只能发生在之后的引用检查。
2. 没写小时数和写了 3 小时，停止原因都是 `final`。要看「工具名」和「步数」：写了 3 小时是 `quote_late_checkout`、步数 2（一次工具调用，再一次 final）；没写小时数是（无）、步数 1（直接 final）。
3. 追踪是给人看、可能留档的记录，完整的 `Authorization` 头里带着密钥，写进去就等于把密钥存了一份。先打印，后写文件：`emit_trace` 先 `print(text)`，`path` 不为 None 时才 `write_text`。

## 2. 敲

没有重敲官方代码，按课程原样复制到工作副本运行。自己写了一个原理探针 `probes/probe_trace.py`，用来看模块从哪加载、`RagAnswer` 和 `AgentResult.steps` 里原本有什么、`redact` 抹掉和不抹掉哪些样式、打印和写文件的先后、写文件失败时屏幕上有没有记录。

## 3. 跑（运行记录）

README 写的是 `python lessons/14-minimal-trace/exercise.py`。本机没有 `python`：

```
$ python lessons/14-minimal-trace/exercise.py
--: line 1: python: command not found
exit=127
```

改用 `python3`（Python 3.13.5），在学习目录根下运行。原始输出存在 `runs/`。

### 官方练习：`runs/01_official.txt`

```
$ python3 lessons/14-minimal-trace/exercise.py
第 14 课 · 最小追踪
一张追踪有六个字段：问题、最高分、拒绝原因、工具名、步数、停止原因。
先看标准输出。文件只是同一段文字的可选副本。
客人看到的拒绝是同一句：知识库里没有足够依据，不能回答。
第 08 课 refuse-pool：检索没过阈值。
问题：游泳池几点开放？
最高分：0.000
拒绝原因：low_score
工具名：（无）
步数：0
停止原因：low_score
同一句入住问题，草稿写了 [faq-pool]：引用检查把草稿扔了。
问题：入住时间是什么时候？
最高分：0.396
拒绝原因：unknown_citation
工具名：（无）
步数：0
停止原因：unknown_citation
同一句入住问题，草稿没有引用：引用检查同样把草稿扔了。
问题：入住时间是什么时候？
最高分：0.396
拒绝原因：missing_citation
工具名：（无）
步数：0
停止原因：missing_citation
第 08 课：写了 3 小时，计价工具算完再停。
问题：延迟退房 3 小时要多少钱？
最高分：（无）
拒绝原因：（无）
工具名：quote_late_checkout
步数：2
停止原因：final
第 08 课：没写小时数，不调用计价。
问题：延迟退房怎么收费？
最高分：（无）
拒绝原因：（无）
工具名：（无）
步数：1
停止原因：final
第 08 课：取消政策走 lookup_policy。
问题：取消政策是什么？
最高分：（无）
拒绝原因：（无）
工具名：lookup_policy
步数：2
停止原因：final
问题里夹了一份密钥。追踪先打到屏幕上，密钥不该出现。
问题：请不要记下 Authorization: [redacted]
最高分：0.000
拒绝原因：low_score
工具名：（无）
步数：0
停止原因：low_score
问题：请不要记下 Authorization: [redacted]
最高分：0.000
拒绝原因：low_score
工具名：（无）
步数：0
停止原因：low_score
文件是可选项。上面这段在写入之前已经打到标准输出。
允许列表：lookup_policy、quote_late_checkout
exit=0
```

和 README「应当看到」的描述一致：三张检索追踪的拒绝原因彼此不同；三张工具追踪里 `quote_late_checkout` 步数 2、没写小时数时工具名（无）步数 1、取消政策是 `lookup_policy`；密钥那张先打屏幕、再打一遍并写文件，两段相同，都是 `Authorization: [redacted]`，没有 `sk-testsecret`，也没有 `Bearer`。

### 改动实验：`runs/02_change_refusal_reason.txt`

只在工作副本 `src/ailab/trace.py` 上改。README 说把 `refusal_reason` 改成始终写 `REFUSAL`，`trace.py` 原来没有导入 `REFUSAL`，所以同时补了一行导入：

```
- from ailab.rag import RagAnswer
+ from ailab.rag import REFUSAL, RagAnswer
-         refusal_reason=answer.reason if answer.refused else "",
+         refusal_reason=REFUSAL,
```

```
$ python3 lessons/14-minimal-trace/exercise.py
……
第 08 课 refuse-pool：检索没过阈值。
问题：游泳池几点开放？
最高分：0.000
拒绝原因：知识库里没有足够依据，不能回答。
工具名：（无）
步数：0
停止原因：low_score
同一句入住问题，草稿写了 [faq-pool]：引用检查把草稿扔了。
问题：入住时间是什么时候？
最高分：0.396
拒绝原因：知识库里没有足够依据，不能回答。
工具名：（无）
步数：0
停止原因：unknown_citation
同一句入住问题，草稿没有引用：引用检查同样把草稿扔了。
问题：入住时间是什么时候？
最高分：0.396
拒绝原因：知识库里没有足够依据，不能回答。
工具名：（无）
步数：0
停止原因：missing_citation
没过阈值时，拒绝原因应当是 low_score。
exit=1
```

三张检索追踪的「拒绝原因」都变成了给客人的那句话。「停止原因」仍分别是 `low_score`、`unknown_citation`、`missing_citation`，但练习先检查拒绝原因，在第一张就停了。

### 恢复后复跑：`runs/03_restored.txt`

从 `_course_main/src/ailab/trace.py` 拷回，`cmp` 一致。`python3 lessons/14-minimal-trace/exercise.py` 退出码 0，输出与 `01_official.txt` 逐行相同（`diff` 无差异）。

### 原理探针：`runs/04_probe.txt`

`python3 probes/probe_trace.py`，退出码 0。关键原始输出：

```
1. 模块从哪加载
  sys.executable = /usr/bin/python3
  ailab.trace = /workspace/iume-learning/ai/14-minimal-trace/src/ailab/trace.py

[refuse-pool] 问题='游泳池几点开放？'
  hits 分数 = [0.0, 0.0, 0.0]
  RagAnswer: answer='知识库里没有足够依据，不能回答。', citations=[], refused=True, reason='low_score'
  TraceRecord: question='游泳池几点开放？', top_score=0.0, refusal_reason='low_score', tool_name='', step_count=0, stop_reason='low_score'
[cite-checkin 正常] 问题='入住时间是什么时候？'
  hits 分数 = [0.396, 0.144, 0.133]
  RagAnswer: answer='入住时间：标准入住时间是下午 14:00。如果早到，前台可以免费寄存行李，房间需等到打扫完成才能进入。 来源：[faq-checkin]', citations=['faq-checkin'], refused=False, reason='ok'
  TraceRecord: question='入住时间是什么时候？', top_score=0.3957326098601021, refusal_reason='', tool_name='', step_count=0, stop_reason='ok'
[cite-checkin 未知引用] 问题='入住时间是什么时候？'
  hits 分数 = [0.396, 0.144, 0.133]
  RagAnswer: answer='知识库里没有足够依据，不能回答。', citations=[], refused=True, reason='unknown_citation'
  TraceRecord: question='入住时间是什么时候？', top_score=0.3957326098601021, refusal_reason='unknown_citation', tool_name='', step_count=0, stop_reason='unknown_citation'
[cite-checkin 缺引用] 问题='入住时间是什么时候？'
  hits 分数 = [0.396, 0.144, 0.133]
  RagAnswer: answer='知识库里没有足够依据，不能回答。', citations=[], refused=True, reason='missing_citation'
  TraceRecord: question='入住时间是什么时候？', top_score=0.3957326098601021, refusal_reason='missing_citation', tool_name='', step_count=0, stop_reason='missing_citation'

[agent-late-three-hours] 问题='延迟退房 3 小时要多少钱？'
  steps = [(0, 'tool_call', 'quote_late_checkout'), (1, 'final', None)] stopped_reason = final
[agent-do-not-guess-hours] 问题='延迟退房怎么收费？'
  steps = [(0, 'final', None)] stopped_reason = final
[agent-cancel-policy] 问题='取消政策是什么？'
  steps = [(0, 'tool_call', 'lookup_policy'), (1, 'final', None)] stopped_reason = final

4. 脱敏：redact 的两条正则
  '请不要记下 Authorization: Bearer sk-testsecret' -> '请不要记下 Authorization: [redacted]'
  'sk-testsecret' -> '[redacted]'
  'Bearer abc.def' -> '[redacted]'
  'bearer xyz' -> '[redacted]'
  'Authorization: Basic dXNlcjpwYXNz' -> 'Authorization: Basic dXNlcjpwYXNz'
  'api_key=12345' -> 'api_key=12345'
  '密码是 123456' -> '密码是 123456'
  手写的 TraceRecord 直接 format_trace：
    问题：q
    最高分：（无）
    拒绝原因：[redacted]
    工具名：[redacted]
    步数：0
    停止原因：ok

5. 打印和写文件的先后；写文件失败时屏幕上有没有记录
  正常路径：stdout 与返回值相同 = True ；文件内容 = 返回值 + 换行: True
  写到不存在的目录：异常 FileNotFoundError；异常前 stdout 已经有记录 = True
```


## 4. 原理：为什么能跑

### 4.1 解释器和退出码

`python3 lessons/14-minimal-trace/exercise.py` 让 CPython 3.13.5 读这个文件，从上到下执行。文件末尾 `if __name__ == "__main__": raise SystemExit(main())`：直接运行脚本时 `__name__` 是 `"__main__"`，所以调用 `main()`，把它返回的整数交给 `SystemExit`，这个整数就是进程退出码。`main` 里任何一项检查不通过就 `return 1`，全部通过才 `return 0`。改动实验里拒绝原因不对，`_refusals` 返回 1，所以退出码 1。终端只是把标准输出显示出来，程序本身不关心有没有人看。

### 4.2 模块从哪加载

`exercise.py` 开头：

```
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "src"))
```

`__file__` 是 `.../14-minimal-trace/lessons/14-minimal-trace/exercise.py`，`parents[2]` 是学习目录根，再接 `src`，插到 `sys.path` 最前面。之后 `from ailab.trace import ...` 就按 `sys.path` 顺序找 `ailab` 包，找到的是本地副本 `/workspace/iume-learning/ai/14-minimal-trace/src/ailab/trace.py`（探针打印了这个路径）。所以改工作副本的 `trace.py` 会影响练习，改 `_course_main/` 不会。这不是 pip 安装的包。

`load_cases()` 通过 `corpus.read_json("eval_cases.json")` 读 `src/ailab/data/eval_cases.json`，练习按 id 取出五个用例的问题。

### 4.3 六个字段从哪来

检索路径，`trace_rag(question, answer)` 只读已经算完的 `RagAnswer`：

| 字段 | 来源 |
| --- | --- |
| 问题 | 传进来的 `question`，先 `redact` |
| 最高分 | `max(hit.score for hit in answer.hits)`；`hits` 为空时 None |
| 拒绝原因 | `answer.refused` 为真时 `answer.reason`，否则空字符串 |
| 工具名 | 固定空字符串 |
| 步数 | 固定 0 |
| 停止原因 | `answer.reason` |

`RagAnswer.reason` 在 `rag.py` 里写好：`answer` 先检索，过线的命中为空就返回 `reason="low_score"`，这时不调用模型；否则让模型写草稿，交给 `apply_citation_policy`，草稿里没有 `[faq-...]` 就 `missing_citation`，有引用但不在这次过线的文档里就 `unknown_citation`，都对才 `ok`。追踪不重新判断，只把这个字段抄出来。

工具路径，`trace_agent(question, result)` 读 `AgentResult`：

| 字段 | 来源 |
| --- | --- |
| 问题 | 传进来的 `question`，先 `redact` |
| 最高分 | 固定 None |
| 拒绝原因 | 固定空字符串 |
| 工具名 | 遍历 `result.steps`，取非空的 `step.name`，脱敏后去重，用「、」连接 |
| 步数 | `len(result.steps)` |
| 停止原因 | `result.stopped_reason` |

`run_agent` 每一轮模型输出都往 `steps` 追加一个 `AgentStep`。工具调用那一步带 `name`，`final`、`clarify` 那一步的 `name` 是 None。所以写了 3 小时是 `tool_call quote_late_checkout` 加 `final`，共 2 步；没写小时数直接 `final`，1 步。步数是循环实际走过的轮数，不是模型回复里的数字。

打印时 `format_trace` 把 None 的最高分写成（无），把空字符串的拒绝原因、工具名、停止原因写成（无），最高分用 `.3f` 保留三位小数，所以 0.39573… 显示成 0.396。

### 4.4 为什么客人看到的拒绝语分不清原因

`rag.py` 里三种失败都返回同一个常量：`REFUSAL = "知识库里没有足够依据，不能回答。"`。`low_score` 那一支和 `apply_citation_policy` 的两支，`answer` 都是 `REFUSAL`，原因只放在 `reason` 字段里。客人只拿到 `answer`，所以三种失败看起来一样。练习先确认三次的 `answer` 相同且等于 `REFUSAL`，再看追踪里的拒绝原因不同。追踪如果把 `REFUSAL` 抄进拒绝原因，就和客人一样分不清，这正是改动实验看到的：三张都写成那句话，退出码 1。

### 4.5 脱敏怎么发生

`redact.py` 只有两条正则：`sk-[A-Za-z0-9_\-]+` 和 `Bearer\s+\S+`（不分大小写），匹配到的替换成 `[redacted]`。

- `trace_rag`、`trace_agent` 建记录时先对问题脱敏；`trace_agent` 还对每个工具名脱敏。
- `format_trace` 打印前再对问题、拒绝原因、工具名、停止原因各走一次 `redact`。所以就算有人手写一个带密钥的 `TraceRecord`，打印出来也会被抹掉（探针里手写的 `sk-handwritten`、`Bearer handtoken` 都变成了 `[redacted]`）。
- 练习里的问题是「请不要记下 Authorization: Bearer sk-testsecret」。`Bearer sk-testsecret` 整体匹配第二条正则，输出 `Authorization: [redacted]`。单词 `Authorization:` 本身留着，被抹掉的是它后面的凭据。

### 4.6 打印和写文件怎么发生

`emit_trace`：

```
text = format_trace(record)
print(text)
if path is not None:
    Path(path).write_text(text + "\n", encoding="utf-8")
return text
```

`print` 把文字写到进程的标准输出，终端显示出来。`path` 给了才写文件，写的是同一段 `text` 加一个换行，所以文件内容和屏幕上那段一样（探针核对过）。因为先 `print` 再写文件，写文件失败（探针写到不存在的目录，抛 `FileNotFoundError`）时，屏幕上已经有完整记录。练习里文件写在 `tempfile.TemporaryDirectory()` 里，`with` 结束时临时目录被删掉，所以跑完后看不到这个文件。练习用 `stored != again + "\n"` 来核对文件就是屏幕上那段。

## 5. 卡点

见 `卡点与验收.md`。

## 没做的事

- 学习阶段本地没有 commit、push、开 PR；提交阶段才推送本分支，不合并。iume-learning 的 PR #1 到 #5 没有合并。
- 没改三仓，没 pull `_refs`。
- 没看参考答案，没读第 15 课。
- 没调用真实模型接口，没开付费接口，没部署。
- 没给任何人发消息。

## 6. 提交说明

- 作业在 `homework/ai/14-minimal-trace/`。官方练习和自写探针都改为直接导入已安装的 `ailab`，不再把旁边的 `src` 插进 `sys.path`。
- 提交前在作业目录新建干净的 `.venv`，按 README 安装固定课程提交 `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`，运行 `exercise.py` 和 `probe_trace.py`。结果见 `homework/ai/14-minimal-trace/卡点与验收.md`。
- 课程库源码 `src/`、`_course_main/`、讲义 `课程README.md`、`runs/` 都没有提交。
- 提交 SHA 不在本文件里预填，以本分支上的提交和 PR 为准。正式验收待知微，不把跑通写成已经通过。
