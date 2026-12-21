# 笔记问答台（notes-qa）

作者：iume。面试项目：Java 后端 + 本机 HTTP + 对本仓 `notes/` 的离线检索问答。

**没有真实模型，没有部署。** 默认回答器是本地的离线假回答器，只摘录笔记原文，不会推理。程序不读环境变量，不打开 `.env`，不联网，不读任何密钥。

和「课记引」的区别：课记引（分支 `cursor/keji-cite-bfeb`）是 Python 命令行，只摘录原文，没有生成，也没有 HTTP。本项目有本机 HTTP 接口、离线草稿和引用检查。代码从零写，没有复制课记引，也没有搬课程里的酒店 FAQ。

设计先于代码，见 [DESIGN.md](DESIGN.md)。

## 环境

- JDK 17 或更高。本机实测：OpenJDK `21.0.13.1`（Debian 包 `openjdk-21-jdk-headless`）。
- 只用 JDK 自带的 `javac`、`java`、`com.sun.net.httpserver.HttpServer` 和 `java.net.http.HttpClient`（测试用）。
- **为什么不用 Maven**：项目没有任何第三方依赖，JSON 读写也是自己写的最小实现。只用 `javac` 就能编译，干净环境里不用下载依赖，也就不会因为网络或仓库配置失败。

## 怎么跑

在仓根目录：

```sh
cd projects/notes-qa
./build.sh     # 编译到 out/
./test.sh      # 跑固定验收用例，全部通过退出码 0
./run.sh       # 启动服务，默认 http://127.0.0.1:8765
```

另开一个终端提问：

```sh
curl -s -X POST 127.0.0.1:8765/ask -H 'Content-Type: application/json' -d '{"question":"虚拟线程适合什么"}'
curl -s -X POST 127.0.0.1:8765/ask -H 'Content-Type: application/json' -d '{"question":"红烧肉怎么做"}'
curl -s -X POST 127.0.0.1:8765/ask -H 'Content-Type: application/json' -d '{"question":"   "}'
```

验收第 4 条（草稿乱引用）用测试回答器，另开一个端口：

```sh
./run.sh --port 8766 --drafter misleading
curl -s -X POST 127.0.0.1:8766/ask -H 'Content-Type: application/json' -d '{"question":"虚拟线程适合什么"}'
```

`--port 0` 让系统选空闲端口，启动时打印实际端口。`--notes 目录` 指定资料目录；不指定时从当前目录往上找 `notes/`。

停止服务：在运行它的终端按 Ctrl+C。

## 接口

| 方法 路径 | 说明 |
| --- | --- |
| `POST /ask` | 正文 JSON `{"question": "..."}`，返回答或拒绝 |
| `GET /health` | `{"status":"ok","offline":true,"chunks":片段数}` |

响应字段：

| 字段 | 含义 |
| --- | --- |
| `status` | `answered` 或 `refused` |
| `answer` | 回答，或固定拒绝语 |
| `citations` | 回答引用的片段：`id`、`file`、`score`。拒绝时为空 |
| `reason` | 拒绝原因：`blank_question`、`low_score`、`unknown_citation`、`missing_citation`；请求不合法时 `invalid_request`、`method_not_allowed`、`body_too_large`。回答时为 `null` |
| `retrieved` | 这次检索到的前 3 个片段：`id`、`score`（BM25）、`coverage`（覆盖率）、`passed`（是否过线） |

HTTP 状态码：业务上的回答或拒绝都是 200，看 `status` 和 `reason`。请求本身不合法才用 4xx：非法 JSON 或缺 `question` 是 400，方法不对是 405，正文超过 16 KiB 是 413。

## 请求从进来到返回

```
POST /ask
  → NotesQaServer：只收 POST；正文上限 16 KiB；Json 解析出 question
  → QaService：
      1. 空白问题 → refused / blank_question
      2. NotesLoader 启动时已把 notes/*.md 按 ## 小节切成片段（只读）
      3. Retriever 用 BM25 排序，取前 3；按三条过线条件判断 passed
      4. 没有过线片段 → refused / low_score，不调用回答器
      5. Drafter 生成草稿：默认 OfflineDrafter 摘录第一条过线片段里最相关的最多两句，末尾加 [片段id]
      6. CitationChecker 检查草稿里每个 [id] 都在「这次检索且过线」的集合里
         没有引用 → missing_citation；有不在集合里的 → unknown_citation；都整段拒绝，不返回草稿正文
      7. 全部通过 → answered，返回草稿和引用
  → NotesQaServer 写成 JSON 返回
```

## 为什么这样写

- **只监听 127.0.0.1**：这是本机学习项目，不对外提供服务。
- **按 `##` 小节切片段**：本仓笔记基本都按「学了啥 / 为什么能跑 / 卡过啥」这样的小节写，一个小节讲一件事，引用时 id 也能读懂，例如 `notes/java-32-concurrency.md#复述（学了啥）`。
- **中文用 bigram**：不引入分词库。相邻两个字能保留大部分词的信息。
- **过线不只看 BM25**：第一版只要求 BM25 ≥ 2.0，「红烧肉怎么做」因为「怎么」也出现在笔记里，拿到 4.66 分并被回答了。所以加了覆盖率：去掉虚字后，看问题里的内容词有多少被这个片段覆盖。又加了第三条：只命中一个常见词、而且问题里大部分内容词笔记里根本没有时，不算过线。三条都是在本仓笔记上试出来的，换资料要重新试。
- **分数不够就不调用回答器**：没有依据时，回答器没有东西可摘，调用它只会增加编造的机会。
- **引用检查看「这次检索且过线」的集合**：草稿只能引用这次真正拿出来的依据。引用了别的片段，说明草稿的依据不可信，所以整段作废，而不是删掉那个引用继续返回。
- **乱引用回答器要手动打开**：默认服务永远用离线摘录回答器。`--drafter misleading` 只为了演示和验收第 4 条。
- **自己写 JSON**：避免第三方依赖。输出时转义引号、反斜杠和控制字符，不手拼用户输入。

## 已知限制

- 检索是字面匹配，不懂同义词。
- 「游泳池几点开放」会被回答，因为这句话原样写在 `notes/ai-01-llm-api.md` 里，回答摘录的是「应回 fallback，不编开放时间」。对本仓笔记来说这是有依据的，但说明「无关」取决于资料本身。
- 「附近有什么好吃的」这类问题，如果碰巧和笔记里的常见词对上，仍可能被回答。
- 草稿是摘录，不是生成的答案；摘录的句子不一定直接回答问题。
- 没有做真实模型对照。

## 文件

```
projects/notes-qa/
  DESIGN.md          设计：问题、模块、验收
  README.md          本文件
  build.sh run.sh test.sh
  src/notesqa/       主代码
  test/notesqa/      固定验收用例 AcceptanceTest
```
