"""第 14 课原理探针（自己写的，不是课程文件）。只读已经算完的结果，不改课程库。"""

import io
import sys
import tempfile
from contextlib import redirect_stdout
from dataclasses import fields
from pathlib import Path

# 本地探针原先把旁边的 src 插进 sys.path。作业目录改为导入已安装的 ailab。

import ailab.trace
from ailab.agent import run_agent
from ailab.client import MockChatClient
from ailab.evals import load_cases
from ailab.messages import Completion
from ailab.rag import REFUSAL, build_lab_rag
from ailab.redact import redact
from ailab.tools import hotel_tools
from ailab.trace import TraceRecord, emit_trace, format_trace, trace_agent, trace_rag


class FixedClient:
    def __init__(self, text):
        self.text = text

    def complete(self, messages, *, temperature=0.0):
        del messages, temperature
        return Completion(text=self.text, model="fixed-stub", prompt_tokens=1, completion_tokens=1)


def dump(label, obj):
    print(f"  {label}: " + ", ".join(f"{f.name}={getattr(obj, f.name)!r}" for f in fields(obj) if f.name != "hits"))


def main() -> int:
    print("探针 · 第 14 课 最小追踪")
    print("1. 模块从哪加载")
    print("  sys.executable =", sys.executable)
    print("  ailab.trace =", ailab.trace.__file__)

    cases = {c.id: c for c in load_cases()}
    pool_q = cases["refuse-pool"].question
    checkin_q = cases["cite-checkin"].question

    print("\n2. 检索路径：RagAnswer 里已经有的字段，追踪只是读出来")
    pool = build_lab_rag().answer(pool_q)
    ok = build_lab_rag().answer(checkin_q)
    unknown = build_lab_rag(FixedClient("游泳池全天开放。来源：[faq-pool]")).answer(checkin_q)
    missing = build_lab_rag(FixedClient("下午 14:00 可以入住，不用看来源。")).answer(checkin_q)
    for label, q, ans in (("refuse-pool", pool_q, pool), ("cite-checkin 正常", checkin_q, ok),
                          ("cite-checkin 未知引用", checkin_q, unknown), ("cite-checkin 缺引用", checkin_q, missing)):
        print(f"[{label}] 问题={q!r}")
        print(f"  hits 分数 = {[round(h.score, 3) for h in ans.hits]}")
        dump("RagAnswer", ans)
        rec = trace_rag(q, ans)
        dump("TraceRecord", rec)
        print("  给客人的 answer 是否等于 REFUSAL:", ans.answer == REFUSAL)

    print("\n3. 工具路径：AgentResult.steps 决定工具名和步数")
    tools = hotel_tools()
    for cid in ("agent-late-three-hours", "agent-do-not-guess-hours", "agent-cancel-policy"):
        q = cases[cid].question
        res = run_agent(MockChatClient(), tools, q, max_steps=4)
        print(f"[{cid}] 问题={q!r}")
        print("  steps =", [(s.index, s.kind, s.name) for s in res.steps], "stopped_reason =", res.stopped_reason)
        dump("TraceRecord", trace_agent(q, res))

    print("\n4. 脱敏：redact 的两条正则")
    samples = [
        "请不要记下 Authorization: Bearer sk-testsecret",
        "sk-testsecret",
        "Bearer abc.def",
        "bearer xyz",
        "Authorization: Basic dXNlcjpwYXNz",
        "api_key=12345",
        "密码是 123456",
    ]
    for s in samples:
        print(f"  {s!r} -> {redact(s)!r}")
    hand = TraceRecord(question="q", top_score=None, refusal_reason="sk-handwritten",
                       tool_name="Bearer handtoken", step_count=0, stop_reason="ok")
    print("  手写的 TraceRecord 直接 format_trace：")
    print("    " + format_trace(hand).replace("\n", "\n    "))

    print("\n5. 打印和写文件的先后；写文件失败时屏幕上有没有记录")
    rec = trace_rag(pool_q, pool)
    with tempfile.TemporaryDirectory() as d:
        target = Path(d) / "ok.txt"
        buf = io.StringIO()
        with redirect_stdout(buf):
            returned = emit_trace(rec, target)
        print("  正常路径：stdout 与返回值相同 =", buf.getvalue() == returned + "\n",
              "；文件内容 = 返回值 + 换行:", target.read_text(encoding="utf-8") == returned + "\n")
        bad = Path(d) / "no-such-dir" / "trace.txt"
        buf = io.StringIO()
        err = None
        try:
            with redirect_stdout(buf):
                emit_trace(rec, bad)
        except OSError as exc:
            err = type(exc).__name__
        print(f"  写到不存在的目录：异常 {err}；异常前 stdout 已经有记录 =", buf.getvalue().startswith("问题："))
        print("    " + buf.getvalue().strip().replace("\n", "\n    "))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
