"""自写探针：看 parse_action 怎么认 clarify，以及 ask_first 改了系统提示的哪一行。不改课程文件。"""
# 本地探针原先把旁边的 src 插进 sys.path。作业目录改为导入已安装的 ailab。
from ailab.agent import parse_action, run_agent, build_tool_system, Clarify
from ailab.client import MockChatClient
from ailab.tools import hotel_tools
from ailab.errors import JsonExtractError

for raw in [
    '{"type":"clarify","question":"要延迟几小时？"}',
    '{"type":"clarify","question":""}',
    '{"type":"clarify","question":"   "}',
    '{"type":"clarify"}',
    '{"type":"clarify","question":2}',
    '{"type":"ask","question":"要延迟几小时？"}',
]:
    try:
        print(repr(raw), "->", parse_action(raw))
    except JsonExtractError as e:
        print(repr(raw), "-> JsonExtractError:", e)

tools = hotel_tools()
print("允许列表:", list(tools))
on = build_tool_system(tools, ask_first=True).splitlines()
off = build_tool_system(tools, ask_first=False).splitlines()
print("ask_first=True 比 False 多的行:", [l for l in on if l not in off])
print("ask_first=False 比 True 多的行:", [l for l in off if l not in on])

# 用脚本 Mock 模拟模型吐出坏的 clarify：看循环会不会停、会不会去调工具
bad = MockChatClient(script=['{"type":"clarify","question":""}', '{"type":"final","answer":"脚本第二句"}'])
res = run_agent(bad, tools, "延迟退房怎么收费？", ask_first=True)
print("坏 clarify 之后:", res.stopped_reason, [s.kind for s in res.steps], repr(res.answer))

for q in ["延迟退房两小时多少钱？", "延迟退房 3 小时多少钱？", "退房时间是几点？"]:
    r = run_agent(MockChatClient(), tools, q, ask_first=True)
    print(repr(q), "->", r.stopped_reason, [s.kind for s in r.steps], [s.name for s in r.steps if s.name], repr(r.answer))
