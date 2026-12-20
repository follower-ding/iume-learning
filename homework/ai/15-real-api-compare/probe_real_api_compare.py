"""第 15 课自写探针：只走离线分支和 httpx 假传输，不联网，不读 .env，不读密钥。"""

import json
from pathlib import Path

# 本地探针原先把旁边的 src 插进 sys.path。作业目录改为导入已安装的 ailab。

import httpx

import ailab.client as client_mod
import ailab.evals as evals_mod
import ailab.rag as rag_mod
from ailab.client import (
    MockChatClient,
    OpenAICompatibleClient,
    client_from_env,
    live_client_from_env,
    read_chat_limits,
)
from ailab.errors import ConfigError
from ailab.evals import load_cases, run_eval
from ailab.rag import DEFAULT_MIN_SCORE, build_lab_rag
from ailab.tools import hotel_tools

print("== 1. 模块从哪加载 ==")
for m in (client_mod, evals_mod, rag_mod):
    print(f"{m.__name__} = {m.__file__}")
dotenv_root = Path(client_mod.__file__).resolve().parents[2]
print(f"live_client_from_env 不传 environ 时，load_dotenv 看的是 {dotenv_root / '.env'}")
print(f"这个文件存在吗：{(dotenv_root / '.env').exists()}")

print()
print("== 2. 没有密钥时的离线分支（传入空字典，不碰 .env 和环境变量）==")
live = live_client_from_env({})
print(f"live_client_from_env({{}}) -> {live!r}")
fallback = client_from_env({})
print(f"client_from_env({{}}) -> {type(fallback).__name__}（退回 Mock，不能当真实对照）")
print(f"live_client_from_env({{'OPENAI_API_KEY': '   '}}) -> {live_client_from_env({'OPENAI_API_KEY': '   '})!r}（只有空白也算没有）")

print()
print("== 3. 超时和 max_tokens 的读取 ==")
print(f"什么都没写：{read_chat_limits({})}")
print(f"OPENAI_TIMEOUT=5, OPENAI_MAX_TOKENS=50：{read_chat_limits({'OPENAI_TIMEOUT': '5', 'OPENAI_MAX_TOKENS': '50'})}")
for bad in ({"OPENAI_TIMEOUT": "0"}, {"OPENAI_TIMEOUT": "abc"}, {"OPENAI_MAX_TOKENS": "-3"}, {"OPENAI_MAX_TOKENS": "2.5"}):
    try:
        read_chat_limits(bad)
        print(f"{bad} -> 没有报错")
    except ConfigError as exc:
        print(f"{bad} -> ConfigError: {exc}")

print()
print("== 4. 检索门槛：9 条用例里检索那 6 条的最高分 ==")
rag = build_lab_rag()
print(f"DEFAULT_MIN_SCORE = {DEFAULT_MIN_SCORE}")
for case in load_cases():
    if case.kind != "rag":
        continue
    hits = rag.retrieve(case.question)
    top = hits[0]
    sid = top.metadata.get("source_id", top.id)
    print(f"{case.id:20s} expect={case.expect:6s} 最高分 {top.score:.3f} ({sid})  过门槛: {top.score >= DEFAULT_MIN_SCORE}")

print()
print("== 5. 假传输替身：把 complete 换成 OpenAICompatibleClient，但 HTTP 由 httpx.MockTransport 在进程内回答 ==")
seen = []


def fake_handler(request: httpx.Request) -> httpx.Response:
    body = json.loads(request.content)
    seen.append({"url_path": request.url.path, "max_tokens": body.get("max_tokens"), "model": body.get("model")})
    system = body["messages"][0]["content"]
    user = body["messages"][-1]["content"]
    # 故意让游泳池那条（如果被调用）引用一个没检索到的 id，看引用检查
    if "【检索资料】" in system:
        import re
        ids = re.findall(r"\[(faq-[a-z0-9-]+)\]", system)
        text = f"按资料回答。[faq-pool]" if "游泳池" in user else f"按资料回答。[{ids[0]}]"
    else:
        text = "这是一段自然语言，不是 JSON。"
    return httpx.Response(200, json={"choices": [{"message": {"content": text}}], "model": "fake-transport"})


fake = OpenAICompatibleClient(
    base_url="http://fake.invalid/v1",
    api_key="not-a-real-key",
    model="fake-model",
    timeout=7.0,
    max_tokens=123,
    transport=httpx.MockTransport(fake_handler),
)
print(f"替身客户端 timeout={fake.timeout:g}，max_tokens={fake.max_tokens}，httpx 客户端实际 timeout={fake._client.timeout}")
report = run_eval(client=fake)
fake.close()
for c in report.checks:
    print(f"{c.case_id:26s} {'通过' if c.passed else '失败'}  {c.detail}")
print(f"合计 {report.passed}/{report.total}")
print(f"假传输收到的请求数：{len(seen)}")
for s in seen:
    print(f"  {s}")

print()
print("== 6. 超时：假传输里抛 ReadTimeout，看客户端怎么处理 ==")


def timeout_handler(request: httpx.Request) -> httpx.Response:
    raise httpx.ReadTimeout("fake timeout", request=request)


t = OpenAICompatibleClient(base_url="http://fake.invalid/v1", api_key="not-a-real-key", model="fake-model",
                           timeout=1.0, transport=httpx.MockTransport(timeout_handler))
try:
    from ailab.messages import Message
    t.complete([Message("user", "你好")])
    print("没有报错")
except ConfigError as exc:
    print(f"ConfigError: {exc}")
finally:
    t.close()
