# 第 14 课作业：最小追踪

`exercise.py` 的正文与讲义 `lessons/14-minimal-trace/exercise.py` 相同，来自课程仓库 `follower-ding/ai-learning-lab` 的 `main@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`。

讲义原文件用 `parents[2]/src` 把课程仓源码放进搜索路径。那个相对路径只有文件放在讲义仓的 `lessons/14-minimal-trace/` 里才成立。这里改成导入已经安装的 `ailab`，所以换一台机器、换一个目录也能跑。

练习通过 `load_cases()` 读案例数据。数据随安装的 `ai-learning-lab` 一起装进包里，本目录不另外复制数据文件。

`ailab` 不是这份作业自己写的。本目录不复制课程库源码，也不复制讲义答案。

`probe_trace.py` 是自写补充探针，不是官方练习。它原来也把旁边的 `src` 插进 `sys.path`，这里同样改成导入已安装的 `ailab`。它用来看模块实际从哪加载、`RagAnswer` 和 `AgentResult.steps` 里原本有什么、`redact` 抹掉和不抹掉哪些样式、打印和写文件的先后，以及写文件失败时屏幕上有没有记录。

卡点记录在同目录的 `卡点与验收.md`。笔记在 `notes/ai-14-minimal-trace.md`。

## 干净环境里安装并运行

需要 Python 3.11 或以上、`git`，以及能访问 GitHub。在本目录执行：

```bash
cd homework/ai/14-minimal-trace
python3 -m venv .venv
.venv/bin/python -m pip install --upgrade pip
.venv/bin/python -m pip install "ai-learning-lab @ git+https://github.com/follower-ding/ai-learning-lab.git@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108"
.venv/bin/python -X utf8 exercise.py
echo "exit:$?"
.venv/bin/python -X utf8 probe_trace.py
echo "probe_exit:$?"
```

`.venv/` 只留在本机，不提交。练习不读 `.env`，不调用模型接口。本机没有名为 `python` 的命令时，用 `python3`。

这是脚本自检，不是 pytest。退出码 0 只表示脚本里的失败返回点没有走到。
