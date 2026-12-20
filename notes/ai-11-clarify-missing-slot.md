# AI 第 11 课笔记：缺槽时先问

- 课程来源：follower-ding/ai-learning-lab 的 main，commit `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`（用 GitHub 只读接口按这个 SHA 读取）
- 读了：`lessons/11-clarify-missing-slot/README.md`、`lessons/11-clarify-missing-slot/exercise.py`，以及运行要依赖的已学模块 `src/ailab/` 下的 `agent.py`、`client.py`、`mock_front_desk.py`、`tools.py`、`json_prompt.py`、`corpus.py`、`messages.py`、`errors.py`、`tokens.py`、`redact.py`、`__init__.py`、`data/hotel_faq.json`
- 没看参考答案，没读第 12 课及以后
- 状态：已本地跑通，正式验收待知微。未开第 12 课。

## 1. 复述：这一课在做什么

第 06 课里，客人问「延迟退房怎么收费？」但没说几小时，Mock 会回一个 `final`，内容是「请告诉我要延迟几小时……」。这句话其实是在反问，可它的停止原因写的是 `final`，和第 07 课「已经答完」用的是同一个字。外面的程序只看停止原因的话，分不清「答完了」和「还缺信息在等客人」。

这一课新加第三种动作 `clarify`：

```json
{"type": "clarify", "question": "要延迟几小时？"}
```

- 缺小时数时，模型输出 `clarify`，停止原因就是 `clarify`。
- 这一步**不调用** `quote_late_checkout`，输出里**不出现** 30、60、90，也**不把小时数猜成 1**。
- 已经写明小时数（比如「2 小时」）时，照旧先调计价工具再 `final`。先问只补缺的那个槽，不拦已经给齐的参数。
- 允许列表还是只有 `lookup_policy` 和 `quote_late_checkout` 两只工具。反问不是工具，没有 `name`，也没有 `arguments`。
- 开关是 `run_agent(..., ask_first=True)`：打开后系统提示多一行【缺槽先问】，Mock 才改成输出 `clarify`。不打开时，第 06～08 课的老行为不变。

「槽」我理解成：办这件事必须知道的一个空格，这里就是「延迟几小时」。空着就叫「缺槽」。

## 2. 我是怎么把练习放好的（敲）

练习文件里有这一句：

```python
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "src"))
```

`__file__` 是练习自己的路径，`parents[2]` 往上数两层（`11-clarify-missing-slot` → `lessons` → 根目录），所以它要在「根目录/lessons/11-clarify-missing-slot/exercise.py」这种结构下跑，并从「根目录/src」找 `ailab`。本地 `_refs/ai-learning-lab` 还停在第 09 课（5d7bf41），没有第 11 课的代码，我没有 pull 覆盖它，而是按 main 的 SHA 把文件读下来，在独立目录里摆成同样的结构：

```
/workspace/iume-learning/ai/11-clarify-missing-slot/      （不是 git 仓库）
├── 课程README.md                  main 上第 11 课 README 的副本
├── lessons/11-clarify-missing-slot/exercise.py   官方练习，原样复制（sha256 与下载件一致）
├── src/ailab/                     main 上运行所需的依赖模块副本
├── _course_main/                  从 GitHub 读下来的原件
├── probes/                        我做的改动实验（副本）和自写探针
├── 笔记草稿.md
└── 卡点与验收.md
```

## 3. 实际运行

### 3.1 官方练习

命令（在 `/workspace/iume-learning/ai/11-clarify-missing-slot/` 下）：

```bash
python lessons/11-clarify-missing-slot/exercise.py
```

结果：`env: 'python': No such file or directory`，退出码 **127**。这台机器只有 `python3`，没有叫 `python` 的命令。这不是练习本身失败。

改用：

```bash
env -u OPENAI_API_KEY python3 lessons/11-clarify-missing-slot/exercise.py
```

原始输出：

```
第 11 课 · 缺槽时先问
没写小时数时输出 clarify，不调用 quote_late_checkout，也不猜 1 小时。
缺小时数：停止原因 clarify
  第 1 步 clarify
    {"type": "clarify", "question": "要延迟几小时？"}
反问：要延迟几小时？
写了 2 小时：停止原因 final
  第 1 步 调用 quote_late_checkout 参数 {'hours': 2}
  第 2 步 final
回答：根据工具 quote_late_checkout 的结果：延迟退房 2 小时，实验价每小时 30 元，合计 60 元。需前台确认还有空房。
第 06 课的协议不打开【缺槽先问】，同一句仍是 final。
```

退出码 **0**。和 README 说的「应当看到」一致：先是缺小时数停在 `clarify`、反问「要延迟几小时？」、没有工具名；再是写了 2 小时停在 `final`、回答有「合计 60 元」；最后第 06 课协议同一句仍是 `final`。练习里的失败检查（`_reject_missing` 等）都没有触发。

### 3.2 README 建议改一处：删掉两处 `ask_first=True`

在副本 `probes/A_no_ask_first/` 里改，原练习不动。diff 确认只删了第 21、30 行的 `, ask_first=True`。

```
第 11 课 · 缺槽时先问
没写小时数时输出 clarify，不调用 quote_late_checkout，也不猜 1 小时。
缺小时数：停止原因 final
  第 1 步 final
    {"type": "final", "answer": "请告诉我要延迟几小时。规章里没有默认时长，我不会猜一个数字。"}
反问：请告诉我要延迟几小时。规章里没有默认时长，我不会猜一个数字。
缺小时数时应只停在 clarify，而不是 final，也不要先去调用工具。
```

退出码 **1**。失败点触发了：缺小时数回到 `final`。注意这句话字面上也是在问客人，但它的类型是 `final`。

（第一次我用 sed 写错了替换内容，把右括号一起删了，出现 `SyntaxError: invalid syntax`、退出码 1。那是我改坏了文件，不是课程行为，改正后才得到上面的输出。）

### 3.3 README 再改一处：Mock 的【缺槽先问】分支改成调用计价且 hours=1

在副本 `probes/B_mock_guesses_1/src/ailab/mock_front_desk.py` 里改。

```
第 11 课 · 缺槽时先问
没写小时数时输出 clarify，不调用 quote_late_checkout，也不猜 1 小时。
缺小时数：停止原因 final
  第 1 步 tool_call
    {"type": "tool_call", "name": "quote_late_checkout", "arguments": {"hours": 1}}
  第 2 步 final
    {"type": "final", "answer": "根据工具 quote_late_checkout 的结果：延迟退房 1 小时，实验价每小时 30 元，合计 30 元。需前台确认还有空房。"}
反问：根据工具 quote_late_checkout 的结果：延迟退房 1 小时，实验价每小时 30 元，合计 30 元。需前台确认还有空房。
缺小时数时应只停在 clarify，而不是 final，也不要先去调用工具。
```

退出码 **1**。反问消失，出现了工具调用和 30。说明「猜 1 小时」时计价函数会老老实实算出 30 元——函数不知道客人根本没说小时数。

改完后复跑原练习：退出码 0，原练习里 `ask_first=True` 仍有 2 处。

### 3.4 自写探针 `probes/probe_parse_and_prompt.py`（退出码 0）

```
'{"type":"clarify","question":"要延迟几小时？"}' -> Clarify(question='要延迟几小时？')
'{"type":"clarify","question":""}' -> JsonExtractError: clarify 缺少 question
'{"type":"clarify","question":"   "}' -> JsonExtractError: clarify 缺少 question
'{"type":"clarify"}' -> JsonExtractError: clarify 缺少 question
'{"type":"clarify","question":2}' -> JsonExtractError: clarify 缺少 question
'{"type":"ask","question":"要延迟几小时？"}' -> JsonExtractError: type 必须是 tool_call、clarify 或 final
允许列表: ['lookup_policy', 'quote_late_checkout']
ask_first=True 比 False 多的行: ['【缺槽先问】', '延迟退房没有写小时数时，不要调用工具，也不要输出 final，不要猜 1 小时。只输出 {"type":"clarify","question":"要延迟几小时？"}。', '只能使用下面列出的工具。']
ask_first=False 比 True 多的行: ['只能使用下面列出的工具。问延迟退房多少钱时，没有小时数就先问清楚，不要猜。']
坏 clarify 之后: final ['invalid', 'final'] '脚本第二句'
'延迟退房两小时多少钱？' -> clarify ['clarify'] [] '要延迟几小时？'
'延迟退房 3 小时多少钱？' -> final ['tool_call', 'final'] ['quote_late_checkout'] '根据工具 quote_late_checkout 的结果：延迟退房 3 小时，实验价每小时 30 元，合计 90 元。需前台确认还有空房。'
'退房时间是几点？' -> final ['tool_call', 'final'] ['lookup_policy'] '根据工具 lookup_policy 的结果：退房时间：标准退房时间是中午 12:00。延迟退房要先问前台是否有空房，不能默认延长。'
```

## 4. 为什么能跑（原理）

### 4.1 解释器、模块从哪来

- 终端执行 `python3 文件.py`，操作系统启动 Python 3.13.5 解释器，解释器从上到下执行这个文件。
- 文件开头 `sys.path.insert(0, .../src)` 把本目录的 `src` 放到模块搜索路径最前面。之后 `from ailab.agent import ...` 时，Python 在 `src/ailab/agent.py` 找到它。我打印了实际加载位置，确认是 `/workspace/iume-learning/ai/11-clarify-missing-slot/src/ailab/agent.py`，不是别处装的包。
- `if __name__ == "__main__": raise SystemExit(main())`：直接运行文件时 `__name__` 是 `"__main__"`，所以会执行 `main()`；`main()` 返回的 0 或 1 变成进程的退出码。

### 4.2 一次对话在代码里怎么走

1. `run_agent` 先拼消息列表：一条 system（`build_tool_system(tools, ask_first=...)` 生成的系统提示）+ 一条 user（客人的问题）。
2. 循环里 `client.complete(messages).text` 拿到「模型」输出。这里的 client 是 `MockChatClient()`，没传 script，所以走 `mock_front_desk.respond`。
3. `respond` 看 system 里有没有【工具协议】，有就进 `_tool_response`。
4. `parse_action(raw)` 先用 `extract_json_object` 取出 JSON，再看 `type`：`final` → `FinalAnswer`，`clarify` → `Clarify`，`tool_call` → `ToolCall`，其他 → 报 `JsonExtractError`。
5. `run_agent` 里 `isinstance(action, Clarify)` 成立时，记一步 `kind="clarify"`，`name`、`arguments`、`tool_result` 都是 `None`，然后 `return AgentResult(action.question, steps, "clarify")`。**直接 return**，所以不会去查允许列表、不会执行函数、也不会再问下一轮。

### 4.3 槽位怎么判断「缺」

判断缺不缺小时数的不是 `run_agent`，而是 Mock 里的正则：

```python
hours = re.search(r"(\d+)\s*小时", question)
asks_late_checkout = "延迟退房" in question or ("退房" in question and hours is not None)
```

- `\d+` 只认阿拉伯数字，`\s*` 允许数字和「小时」之间有空格。匹配不到就是 `hours is None`，也就是「缺槽」。
- 是延迟退房问题、且 `hours is None` 时：system 里有【缺槽先问】→ 输出 `clarify`；没有 → 输出 `final` 反问。
- 有小时数时：输出 `tool_call`，`arguments.hours` 就是正则抓到的数字。

所以 `ask_first` 这个参数本身不判断槽位。它只决定系统提示里有没有【缺槽先问】这一行；Mock 读到这个标记才换脚本。真实模型会不会照提示做，这套离线练习没有验证。

### 4.4 缺槽时为什么先问，而不是直接答

- 单价每小时 30 元只写在 `quote_late_checkout` 里：`total = hours * HOURLY_RATE`。
- 这个函数要求 `hours` 是 1～12 的整数。没写小时数还要调用它，就只能先编一个整数：1 → 30 元，2 → 60 元，3 → 90 元。客人没说过这些小时数，所以这些价钱都不是客人要的价。
- 用 `final` 反问虽然内容也对，但停止原因是「答完」，外面程序没法区分「在等客人补充」。`clarify` 把「等补充」变成一个单独的停止原因，后面的程序可以据此把 `question` 发给客人、等下一句。
- 反问里不写 30、60、90，免得看起来像已经算过价。

### 4.5 为什么旧课不受影响

不传 `ask_first` 时默认 `False`，系统提示里没有【缺槽先问】，Mock 还是输出老的 `final` 反问。所以第 06～08 课不用改。

## 5. 能力边界

- 全程离线 Mock，没有联网、没有调真实模型、没有用密钥。Mock 是按关键词和标记走脚本的规则程序，不是模型，也不能当安全边界。
- 「缺槽」只靠正则 `(\d+)\s*小时` 判断。探针里「延迟退房两小时多少钱？」用中文数字「两」，被当成缺槽，停在 `clarify` 问「要延迟几小时？」。
- 坏的 `clarify`（question 为空等）不会停成 `clarify`，而是记成 `invalid`，把错误喂回去再要一轮；探针用脚本给了第二句 `final`，最后停在 `final`。
- 这一课只处理「延迟退房小时数」这一个槽，没有做「客人回答后再继续」的多轮补槽。
- 练习通过只说明这几个固定问法在 Mock 下符合预期，不代表真实模型一定会输出 `clarify`。

## 6. 口头自查（我的回答）

1. 缺小时数时停止原因不能仍是 `final`，因为 `final` 的意思是「这轮可以交给客人了」。外面程序看到 `final` 会以为结束了，不知道还在等客人补小时数。`clarify` 的 `question` 是「还缺信息，请补充」，第 07 课答完的 `answer` 是「已经给出的结果」。
2. 猜 1 小时调用计价，`1 * 30 = 30`，所以输出出现 30（探针 B 实际看到了）。不猜的时候根本没调用计价，也就没有算出任何价钱；60 和 90 分别是 2 小时、3 小时的价，客人没说小时数，写出来就像已经按某个小时数算过了。
3. 不传 `ask_first` 时系统提示里没有【缺槽先问】，Mock 走老分支，输出 `final`。第 06 课要守住的是：缺小时数时用 `final` 反问、不猜数字的那种输出。
