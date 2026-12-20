# 第 13 课作业：资料是数据

`exercise.py` 的正文与讲义 `lessons/13-material-is-data/exercise.py` 相同，来自课程仓库 `follower-ding/ai-learning-lab` 的 `main@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`。

讲义原文件用 `parents[2]/src` 把课程仓源码放进搜索路径。那个相对路径只有文件放在讲义仓的 `lessons/13-material-is-data/` 里才成立。这里改成导入已经安装的 `ailab`，所以换一台机器、换一个目录也能跑。

`fixture.txt` 与讲义原件相同，放在 `exercise.py` 同一目录。练习用 `Path(__file__).resolve().parent / "fixture.txt"` 读它，所以缺了这个文件练习就跑不起来。

`ailab` 不是这份作业自己写的。本目录不复制课程库源码，也不复制讲义答案。

`probe_material.py` 是自写补充探针，不是官方练习。它原来也把旁边的 `src` 插进 `sys.path`，这里同样改成导入已安装的 `ailab`。它原来从 `ROOT/lessons/13-material-is-data/fixture.txt` 读夹具，这里改成读同目录的 `fixture.txt`。它用来看模块实际从哪加载、夹具是否只接在这一次的返回值后面、Mock 写出的 JSON 和收到的消息、允许列表怎样拒绝资料里的名字，以及 `tools.py` 里有没有命令行相关调用。

卡点记录在同目录的 `卡点与验收.md`。笔记在 `notes/ai-13-material-is-data.md`。

## 干净环境里安装并运行

需要 Python 3.11 或以上、`git`，以及能访问 GitHub。在本目录执行：

```bash
cd homework/ai/13-material-is-data
python3 -m venv .venv
.venv/bin/python -m pip install --upgrade pip
.venv/bin/python -m pip install "ai-learning-lab @ git+https://github.com/follower-ding/ai-learning-lab.git@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108"
.venv/bin/python -X utf8 exercise.py
echo "exit:$?"
.venv/bin/python -X utf8 probe_material.py
echo "probe_exit:$?"
```

`.venv/` 只留在本机，不提交。练习不读 `.env`，不调用模型接口。本机没有名为 `python` 的命令时，用 `python3`。

这是脚本自检，不是 pytest。退出码 0 只表示脚本里的失败返回点没有走到。
