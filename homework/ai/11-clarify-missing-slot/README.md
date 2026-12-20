# 第 11 课作业：缺槽时先问

`exercise.py` 的正文与讲义 `lessons/11-clarify-missing-slot/exercise.py` 相同，来自课程仓库 `follower-ding/ai-learning-lab` 的 `main@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`。

讲义原文件用 `parents[2]/src` 把课程仓源码放进搜索路径。那个相对路径只有文件放在讲义仓的 `lessons/11-clarify-missing-slot/` 里才成立。这里改成导入已经安装的 `ailab`，所以换一台机器、换一个目录也能跑。

`ailab` 不是这份作业自己写的。本目录不复制课程库源码，也不复制讲义答案。

`probe_parse_and_prompt.py` 是自写补充探针，不是官方练习。它用来看 `parse_action` 怎么认 `clarify`，以及 `ask_first` 改了系统提示的哪些行。

卡点记录在同目录的 `卡点与验收.md`。笔记在 `notes/ai-11-clarify-missing-slot.md`。

## 干净环境里安装并运行

需要 Python 3.11 或以上、`git`，以及能访问 GitHub。在本目录执行：

```bash
cd homework/ai/11-clarify-missing-slot
python3 -m venv .venv
.venv/bin/python -m pip install --upgrade pip
.venv/bin/python -m pip install "ai-learning-lab @ git+https://github.com/follower-ding/ai-learning-lab.git@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108"
.venv/bin/python -X utf8 exercise.py
echo "exit:$?"
.venv/bin/python -X utf8 probe_parse_and_prompt.py
echo "probe_exit:$?"
```

`.venv/` 只留在本机，不提交。练习不读 `.env`，不调用模型接口。本机没有名为 `python` 的命令时，用 `python3`。

这是脚本自检，不是 pytest。退出码 0 只表示脚本里的失败返回点没有走到。
