# AI 第 15 课笔记：换成真实接口的对照（离线）

课程：ai-learning-lab main `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`，目录 `lessons/15-real-api-compare/`
学习目录：`/workspace/iume-learning/ai/15-real-api-compare/`
状态：已本地跑通离线部分；提交到分支 `cursor/ai-15-real-api-compare`；待知微验收；真实接口对照没有做。

## 0. 读了哪些文件

- `lessons/15-real-api-compare/README.md`（GitHub 只读接口按 `f1c08846` 读取，git blob `7fdc8a0f`，与本地副本一致）
- `lessons/15-real-api-compare/exercise.py`（git blob `cc192598`，与本地副本一致）
- `src/ailab/client.py`：`MockChatClient`、`OpenAICompatibleClient`、`read_chat_limits`、`live_client_from_env`、`client_from_env`、`_runtime_environ`
- `src/ailab/evals.py`：`run_eval`、`_grade_rag`、`_grade_agent`
- `src/ailab/rag.py`：`DEFAULT_MIN_SCORE`、`RagPipeline.answer`、`apply_citation_policy`
- `src/ailab/agent.py`：循环里 `JsonExtractError` 后 `continue`，走完 `max_steps` 返回 `max_steps`
- `src/ailab/data/eval_cases.json`：第 08 课那 9 条
- `src/ailab/redact.py`、`src/ailab/errors.py`
- `lessons/08-tiny-eval/exercise.py`：对照的那一套用例

`src/ailab/` 全部 27 个文件（含 `data/` 4 个）是从第 14 课学习目录的 `_course_main/src` 复制过来的，逐个比对 git blob 哈希，和 GitHub 上 `f1c08846` 的 `src/ailab` 完全一致。本地 `_refs/ai-learning-lab` 仍停在 `5d7bf419`，没有 pull。没有看参考答案，没有打开任何 `.env`。

## 1. 复述

第 08 课的 9 条用例，前面一直是 Mock 和字面向量在答。这一课拿同一套用例做一次对照：先把离线 Mock 的结果打出来留在屏幕上，再看有没有密钥；有密钥时才把检索和工具两路的 `complete` 换成同一个真实 HTTP 客户端，看三件事还成不成立：

- 引用：回答里的 `[faq-...]` 是否还落在这次检索到、且过了门槛的文档上；
- 拒绝：游泳池、机场接送是否还因为分数不够被门槛挡下；
- 工具：是否还只走允许列表里的 `lookup_policy` 和 `quote_late_checkout`。

没有密钥也能做完：练习打印「没有 OPENAI_API_KEY，跳过真实接口」，写明超时和 `max_tokens`，再说「这次没有调用网络，也没有真实接口的结果」，退出码 0。离线的 9/9 只能说明 Mock 这条路成立，不能写成「真实接口也成立」。

`client_from_env` 在没有密钥时会退回 Mock，这一课不用它，因为退回的 Mock 还是离线结果。这一课用 `live_client_from_env`，没有密钥时它返回 `None`。

超时限制的是等接口回复等多久，`max_tokens` 限制的是这一次生成多长。默认 30 秒和 400。

检索这一侧不换：仍是第 03 课的字面向量、第 04 课的库、门槛 0.2。游泳池和机场接送最高分不到 0.2，在调模型之前就拒绝了，所以离线如此，接上真实客户端也如此。

### 口头自查

1. **没有密钥时，「离线：引用成立，拒绝成立，工具成立」为什么不能写成「真实接口也成立」？**
   因为这句话是 `run_eval()` 不传客户端跑出来的，两路用的都是 `MockChatClient`，回答来自本机的 `mock_front_desk.respond` 或脚本，没有离开这台机器。真实模型可能写出没检索到的引用，或者不用 JSON 回答工具问题，离线结果看不到这些。所以没有真实调用时，只能说离线成立，真实那一侧是「跳过」。

2. **游泳池那一条接上真实客户端之后，为什么往往仍然拒绝，而且这一条多半没有发出对话请求？**
   `RagPipeline.answer` 先检索，只留下分数 ≥ `min_score`（0.2）的命中；一条都没有就直接返回 `REFUSAL`，`reason="low_score"`，根本不调用 `self.client.complete`。换客户端只换 `complete`，不换检索和门槛。探针里游泳池最高分 0.000，所以到不了模型。说「往往」「多半」，是因为这依赖当前资料和字面向量，换嵌入模型后要重新看分数。

3. **超时和 `max_tokens` 各限制哪一件事？为什么这次对照不该变成默认 `pytest` 的通过条件？**
   超时交给 HTTP 客户端，到点就不再等回复；`max_tokens` 写进请求体，限制这一次生成的长度。默认 `pytest` 不该跑真实对照，因为没有密钥的人一跑就会去联网或被迫准备密钥，而且真实模型的回答不稳定，这次对照本来也不要求真实模型 9/9，拿它当通过条件会让测试时好时坏、还可能花钱。

## 2. 敲

- 官方 `exercise.py` 原样复制，没有改。
- 自己写了 `probes/probe_real_api_compare.py`：看模块加载位置、没有密钥时的离线分支、超时和 `max_tokens` 的读取、6 条检索用例的最高分，再用 `httpx.MockTransport` 假传输当替身，把 `run_eval(client=...)` 走一遍真实客户端的代码路径，但不联网。
- README 建议的改动实验只在副本 `/tmp/ai15-change/` 上做。

## 3. 跑

运行时统一加 `unshare -rn`（独立网络命名空间，进程看不到外网）和 `env -u OPENAI_API_KEY`（去掉环境里的密钥变量）。本机环境里本来就没有 `OPENAI_*` 变量（只看了变量名）。

本机没有 `python` 命令（`runs/00_python.txt`），README 写的是 `python`，所以改用 `python3`。系统 `python3` 没有装 `httpx` 和 `python-dotenv`，所以实际用第 14 课留下的 `/tmp/ai14-run/.venv/bin/python`，这个 venv 里装的 `ai-learning-lab` 记录的提交是 `f1c08846`，包内源码与本课 `src/ailab` 逐文件一致。练习自己把本目录的 `src` 插到 `sys.path` 最前面，探针打印确认加载的是本目录的 `src/ailab`。

| 记录 | 命令 | 退出码 |
| --- | --- | --- |
| `runs/01_official.txt` | `unshare -rn env -u OPENAI_API_KEY PYTHONDONTWRITEBYTECODE=1 /tmp/ai14-run/.venv/bin/python -X utf8 lessons/15-real-api-compare/exercise.py` | 0 |
| `runs/02_change_skip_sentence.txt` | 同上，在副本 `/tmp/ai15-change` 里运行 | 0 |
| `runs/03_original_again.txt` | 原目录再跑一次，输出与 01 逐行相同 | 0 |
| `runs/04_probe.txt` | `unshare -rn env -u OPENAI_API_KEY PYTHONDONTWRITEBYTECODE=1 /tmp/ai14-run/.venv/bin/python -X utf8 probes/probe_real_api_compare.py` | 0 |

### 官方练习关键输出（01）

```
离线 Mock：
cite-checkin  通过  reason=ok citations=faq-checkin
cite-breakfast  通过  reason=ok citations=faq-breakfast
cite-parking  通过  reason=ok citations=faq-parking
cite-late-no-price  通过  reason=ok citations=faq-checkout
refuse-pool  通过  reason=low_score citations=-
refuse-airport  通过  reason=low_score citations=-
agent-do-not-guess-hours  通过  stop=final tools=-
agent-late-three-hours  通过  stop=final tools=quote_late_checkout
agent-cancel-policy  通过  stop=final tools=lookup_policy
合计 9/9
离线：引用成立，拒绝成立，工具成立。
没有 OPENAI_API_KEY，跳过真实接口。超时 30 秒，max_tokens=400。这次没有调用网络，也没有真实接口的结果。
把 .env.example 复制成 .env，在本地填上密钥后再运行本练习。第 01 课到第 14 课不需要密钥。
```

和 README 写的一致：先是离线 9/9 和「离线：引用成立，拒绝成立，工具成立」，接着「跳过真实接口」，退出码 0。屏幕上没有真实接口的结果。

### 改动实验（02，只在副本）

把 `_print_skip` 正常分支里的「这次没有调用网络，也没有真实接口的结果。」改成「真实接口：引用仍成立，拒绝仍成立，工具仍成立。」输出最后变成：

```
没有 OPENAI_API_KEY，跳过真实接口。超时 30 秒，max_tokens=400。真实接口：引用仍成立，拒绝仍成立，工具仍成立。
```

退出码仍是 0。同一行前半句说「跳过真实接口」，后半句却说真实接口「仍成立」，这句话是假的，但练习不会因此失败。说明退出码 0 只代表程序没出错，不代表屏幕上的话是真的。看完后原目录没有改，再跑一次（03）输出和第一次一样。

### 探针关键输出（04）

```
ailab.client = /workspace/iume-learning/ai/15-real-api-compare/src/ailab/client.py
live_client_from_env 不传 environ 时，load_dotenv 看的是 /workspace/iume-learning/ai/15-real-api-compare/.env
这个文件存在吗：False
live_client_from_env({}) -> None
client_from_env({}) -> MockChatClient（退回 Mock，不能当真实对照）
live_client_from_env({'OPENAI_API_KEY': '   '}) -> None（只有空白也算没有）
什么都没写：(30.0, 400)
OPENAI_TIMEOUT=5, OPENAI_MAX_TOKENS=50：(5.0, 50)
{'OPENAI_TIMEOUT': '0'} -> ConfigError: OPENAI_TIMEOUT 必须是正数
{'OPENAI_MAX_TOKENS': '2.5'} -> ConfigError: OPENAI_MAX_TOKENS 必须是正整数
refuse-pool          expect=refuse 最高分 0.000 (faq-breakfast)  过门槛: False
refuse-airport       expect=refuse 最高分 0.000 (faq-breakfast)  过门槛: False
cite-... 四条最高分 0.396 / 0.363 / 0.276 / 0.399，都过门槛
替身客户端 timeout=7，max_tokens=123，httpx 客户端实际 timeout=Timeout(timeout=7.0)
refuse-pool                通过  reason=low_score citations=-
refuse-airport             通过  reason=low_score citations=-
agent-do-not-guess-hours   失败  stop=max_steps tools=-
agent-late-three-hours     失败  stop=max_steps tools=- 缺少必要片段
agent-cancel-policy        失败  stop=max_steps tools=- 缺少必要片段
合计 6/9
假传输收到的请求数：16
  {'url_path': '/v1/chat/completions', 'max_tokens': 123, 'model': 'fake-model'}
  ...（16 条都一样）
ConfigError: 调用对话接口失败
```

假传输替身里，我让检索那一路回答「按资料回答。[第一个检索到的 id]」，工具那一路回答一段自然语言。结果引用 4 条通过，拒绝 2 条通过，工具 3 条都停在 `max_steps`。这只是我编的假回复，**不是真实模型的结果**，不能当成真实对照。它能说明的只有代码路径：换成 `OpenAICompatibleClient` 后，请求体里确实带上了 `max_tokens`，路径是 `/v1/chat/completions`；游泳池和机场接送没有产生请求（4 条引用 + 3 条工具 × 4 步 = 16 次）；工具那一路如果一直不给 JSON，会在 `max_steps` 停下。

## 4. 原理：为什么能跑

**解释器和退出码。** `python3` 是解释器。练习最后 `raise SystemExit(main())`，`main` 返回的整数就是进程退出码，shell 用 `$?` 看到。没有密钥时每个分支都 `return 0`：跳过、配置出错、真实接口没完成，都是 0。只有离线 Mock 没全过或允许列表不对才返回 1。

**模块从哪加载。** 练习开头 `sys.path.insert(0, .../src)`，`Path(__file__)` 是练习文件自己的路径，`parents[2]` 是学习目录，所以先找本目录的 `src/ailab`。探针打印的三个模块路径都在本目录。

**没有密钥时为什么跳过。** `main` 先跑完离线报告，再调 `live_client_from_env()`。它不传 `environ` 时，`_runtime_environ` 用 `load_dotenv` 读 `client.py` 往上两级目录下的 `.env`，也就是本学习目录的 `.env`，这里没有这个文件；环境里也没有 `OPENAI_API_KEY`。于是 `api_key` 是空字符串，函数直接 `return None`，不会构造 `OpenAICompatibleClient`，也就不会创建 `httpx.Client`、不会发请求。练习看到 `None` 就调 `_print_skip()` 并返回 0。另外整个运行放在 `unshare -rn` 里，就算代码想联网也出不去。

**`.env` 在哪读。** 往上两级是按 `client.py` 的位置算的。本学习目录下的 `src/ailab/client.py` 往上两级是学习目录。如果用安装到 venv 的包，位置会变成 site-packages 往上两级，不一定是仓库根目录。这一点学习时没有实测，提交作业时在干净环境里实测了，见第 6 节。另外 `/workspace/iume-learning/.env` 存在（只看了文件名和时间，没有打开），但它不在本学习目录，所以这次没有被读到。

**超时限制什么。** `OpenAICompatibleClient.__init__` 把 `timeout` 交给 `httpx.Client(timeout=timeout, ...)`。等待连接、发送、读取超过这个时间，httpx 抛超时异常，它是 `httpx.HTTPError` 的子类，`complete` 把它变成 `ConfigError("调用对话接口失败")`。探针用假传输直接抛 `ReadTimeout`，看到的就是这句。练习遇到 `LabError`（`ConfigError` 的父类）会打印脱敏后的原因和「没有记下对照结果」，返回 0。

**`max_tokens` 限制什么。** 它放进请求体 `"max_tokens": self.max_tokens`，由接口那一侧限制这次生成的长度。客户端自己不截断返回的文字。探针里替身设成 123，假传输收到的 16 个请求体里都是 123。`max_tokens <= 0` 在构造时就 `ConfigError`。

**检索门槛为什么让游泳池和机场接送不调用模型。** `RagPipeline.answer` 的顺序是：检索 → `strong = [hit for hit in hits if hit.score >= self.min_score]` → `strong` 为空就返回 `REFUSAL`、`reason="low_score"` → 否则才 `self.client.complete(...)`。`client` 只在最后一步用到。换客户端不改前三步，所以这两条在离线和「真实客户端」替身里都是 `low_score`，都没有请求。探针里它们最高分 0.000。

**三组怎么判。** `_buckets` 按每条用例的 `expect` 分组：`cite` 进「引用」，`refuse` 进「拒绝」，其余（`tool`、`no_tool`）进「工具」。一组里有条目且全部通过才叫「成立」。

## 5. 真实接口对照

**真实接口对照没有做。** 没有读取、填写任何密钥，没有打开 `.env`，没有调用真实模型接口，没有联网。本课离线部分按 README 可以做完，退出码 0，所以没有碰到「必须跑真实接口才能完成」的情况。真实那一侧引用、拒绝、工具是「仍成立」还是「有变化」，这里没有任何结论。

## 6. 提交作业时的干净环境复跑

作业目录 `homework/ai/15-real-api-compare/` 的 `exercise.py` 和 `probe_real_api_compare.py` 去掉了本地 `src` 路径插入，改为导入已安装的 `ailab`。把这两个文件复制到干净目录 `/workspace/ai15-clean`，新建 `.venv`，安装 `ai-learning-lab`，安装记录里的提交是 `f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`。

- 探针打印已安装的 `ailab.client` 在 `/workspace/ai15-clean/.venv/lib/python3.13/site-packages/ailab/client.py`，往上两级的 `.env` 是 `/workspace/ai15-clean/.venv/lib/python3.13/.env`。运行前只检查了这个文件是否存在，结果是 `False`，没有读任何 `.env` 的内容。
- `unshare -rn env -u OPENAI_API_KEY PYTHONDONTWRITEBYTECODE=1 .venv/bin/python -X utf8 exercise.py`：退出码 0。离线 Mock 9/9，最后打印「没有 OPENAI_API_KEY，跳过真实接口。超时 30 秒，max_tokens=400。这次没有调用网络，也没有真实接口的结果。」输出与学习时的 `runs/01_official.txt` 逐行相同。
- 同一环境运行 `probe_real_api_compare.py`：退出码 0。除了模块路径和 `.env` 路径变成已安装包的位置，其余输出与学习时的 `runs/04_probe.txt` 相同。
