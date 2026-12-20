"""第 12 课自写探针：看分片、模块位置、未闭合方括号、前缀检查。只在本目录运行，离线。"""
import sys

# 本地探针原先把旁边的 src 插进 sys.path。作业目录改为导入已安装的 ailab。
import ailab.streaming as streaming
from ailab.rag import REFUSAL, apply_citation_policy, build_lab_rag
from ailab.streaming import (
    BUFFER_THEN_CHECK, PRINT_WHILE_CHECKING, answer_streaming, split_draft,
)

print("== 模块实际从哪加载 ==")
import ailab.rag as rag, ailab.client as client, ailab.vectorstore as vs
for m in (streaming, rag, client, vs):
    print(m.__name__, "->", m.__file__)
print("python", sys.version.split()[0])

class Fixed:
    def __init__(self, text):
        self.text, self.calls = text, 0
    def complete(self, messages, *, temperature=0.0):
        from ailab.messages import Completion
        self.calls += 1
        return Completion(text=self.text, model="probe", prompt_tokens=1, completion_tokens=1)

print("\n== split_draft 怎么切 ==")
for t in [
    "游泳池全天开放。来源：[faq-pool] 而且免费。",
    "下午 14:00 可以入住，不用看来源。",
    "14:00 可以入住。来源：[faq-check",
    "14:00 可以入住。来源：",
    "",
    "没有句号也没有方括号",
    "English period. next.",
]:
    print(repr(t), "->", split_draft(t))

Q = "入住时间是什么时候？"
pipe = build_lab_rag()
hits = pipe.retrieve(Q, k=3)
strong = [h for h in hits if h.score >= pipe.min_score]
print("\n== 入住问题检索 ==")
for h in hits:
    print(" ", h.id, round(h.score, 4), h.metadata.get("source_id"), "strong" if h in strong else "weak")
print("min_score", pipe.min_score)

print("\n== 前缀上做引用检查会怎样（用入住问题的 strong）==")
for prefix in [
    "入住时间：标准入住时间是下午 14:00。",
    "游泳池全天开放。",
    "游泳池全天开放。来源：",
    "游泳池全天开放。来源：[faq-pool",
    "游泳池全天开放。来源：[faq-pool]",
    "游泳池全天开放。来源：[faq-pool] 而且免费。",
    "下午 14:00 可以入住，不用看来源。",
    "入住时间是下午 14:00。[faq-checkin]",
]:
    p = apply_citation_policy(prefix, strong, hits)
    closed_check = streaming._unknown_citation_closed(prefix, strong, hits)
    print(repr(prefix), "-> reason", p.reason, "| 流中判未知引用闭合?", closed_check)

print("\n== 方括号没闭合的草稿，两种办法 ==")
for draft in ["14:00 可以入住。来源：[faq-checkin", "14:00 可以入住。来源：[faq-checkin]"]:
    c = Fixed(draft)
    pl = build_lab_rag(c)
    for s in (BUFFER_THEN_CHECK, PRINT_WHILE_CHECKING):
        r = answer_streaming(pl, Q, s)
        print(repr(draft), s, "streamed", r.streamed, "| final", repr(r.final_answer), "| reason", r.reason)

print("\n== 引用的 id 检索到了但分数不够？看 strong 与 hits ==")
for q in ["入住时间是什么时候？", "游泳池几点开放？"]:
    pl = build_lab_rag()
    hs = pl.retrieve(q, k=3)
    print(q, [(h.id, round(h.score, 4)) for h in hs], "strong:", [h.id for h in hs if h.score >= pl.min_score])

print("\n== 与第 05 课 RagPipeline.answer 对比最终回答 ==")
for draft in [None, "游泳池全天开放。来源：[faq-pool] 而且免费。", "下午 14:00 可以入住，不用看来源。"]:
    for q in [Q, "游泳池几点开放？"]:
        mk = lambda: build_lab_rag(Fixed(draft) if draft else None)
        base = mk().answer(q)
        b = answer_streaming(mk(), q, BUFFER_THEN_CHECK)
        p = answer_streaming(mk(), q, PRINT_WHILE_CHECKING)
        print(repr(draft), q, "| 第05课", base.reason, "| 先收齐", b.reason, b.final_answer == base.answer,
              "| 边打印", p.reason, p.final_answer == base.answer)

print("\n== 未知引用在开头、后面还有句子 ==")
c = Fixed("[faq-pool] 游泳池全天开放。而且免费。")
pl = build_lab_rag(c)
for s in (BUFFER_THEN_CHECK, PRINT_WHILE_CHECKING):
    r = answer_streaming(pl, Q, s)
    print(s, "streamed", r.streamed, "| final", repr(r.final_answer), "| reason", r.reason)

print("\n== 不认识的 strategy ==")
try:
    answer_streaming(build_lab_rag(), Q, "stream_forever")
except ValueError as e:
    print("ValueError:", e)

print("\n== 副本 B：先收齐也把分片放进 streamed，作废半句会不会出现在中途 ==")
