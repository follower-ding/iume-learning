# 第 15 课作业：换成真实接口的对照（离线）

`exercise.py` 的正文与讲义 `lessons/15-real-api-compare/exercise.py` 相同，来自课程仓库 `follower-ding/ai-learning-lab` 的 `main@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108`。

讲义原文件用 `parents[2]/src` 把课程仓源码放进搜索路径。那个相对路径只有文件放在讲义仓的 `lessons/15-real-api-compare/` 里才成立。这里改成导入已经安装的 `ailab`，所以换一台机器、换一个目录也能跑。

练习通过 `load_cases()` 读第 08 课那 9 条用例。数据随安装的 `ai-learning-lab` 一起装进包里，本目录不另外复制数据文件。

`ailab` 不是这份作业自己写的。本目录不复制课程库源码，也不复制讲义 README 或答案。

`probe_real_api_compare.py` 是自写补充探针，不是官方练习。它原来也把旁边的 `src` 插进 `sys.path`，这里同样改成导入已安装的 `ailab`。它用来看模块实际从哪加载、没有密钥时的离线分支、超时和 `max_tokens` 的读取、检索那 6 条的最高分，再用 `httpx.MockTransport` 假传输走一遍 `OpenAICompatibleClient` 的代码路径。探针里的 `api_key="not-a-real-key"` 只是假传输的占位，不是密钥。

## 只做离线部分

本作业只验证跳过真实接口的离线路径。不要填写密钥，不要打开或复制任何 `.env`。没有密钥时，官方练习打印「没有 OPENAI_API_KEY，跳过真实接口」，退出码 0。离线的 9/9 只说明 Mock 这条路成立，不代表真实接口也成立。真实接口对照没有做。

注意：安装包后，`live_client_from_env()` 不传参数时会按已安装的 `client.py` 的位置往上两级找 `.env`。运行官方练习之前，先只检查那个路径上有没有 `.env`（只看存在与否，不读内容）；如果有，就不要运行官方练习。

## 干净环境里安装并运行

需要 Python 3.11 或以上、`git`、`unshare`，以及安装时能访问 GitHub。本机没有名为 `python` 的命令时，用 `python3`。在本目录执行：

```bash
cd homework/ai/15-real-api-compare
python3 -m venv .venv
.venv/bin/python -m pip install --upgrade pip
.venv/bin/python -m pip install "ai-learning-lab @ git+https://github.com/follower-ding/ai-learning-lab.git@f1c08846ce3e6ea8decb9f65ce8e6acd83e3e108"

# 只检查已安装 client.py 往上两级的 .env 是否存在，不读内容。输出 False 才继续。
.venv/bin/python -c "import ailab.client as c; from pathlib import Path; p = Path(c.__file__).resolve().parents[2] / '.env'; print(p, p.exists())"

# 不联网（独立网络命名空间），去掉 OPENAI_* 环境变量
UNSET=$(env | cut -d= -f1 | grep '^OPENAI_' | sed 's/^/-u /' | tr '\n' ' ')
unshare -rn env -u OPENAI_API_KEY $UNSET PYTHONDONTWRITEBYTECODE=1 .venv/bin/python -X utf8 exercise.py
echo "exit:$?"
unshare -rn env -u OPENAI_API_KEY $UNSET PYTHONDONTWRITEBYTECODE=1 .venv/bin/python -X utf8 probe_real_api_compare.py
echo "probe_exit:$?"
```

预期：官方练习先打印离线 Mock 9/9 和「离线：引用成立，拒绝成立，工具成立。」，最后打印「没有 OPENAI_API_KEY，跳过真实接口。超时 30 秒，max_tokens=400。这次没有调用网络，也没有真实接口的结果。」，退出码 0。探针退出码 0。

`.venv/` 只留在本机，不提交。

这是脚本自检，不是 pytest。退出码 0 只表示脚本里的失败返回点没有走到，不证明屏幕上的每句话都是真的；本课的改动实验就是这样：把跳过那句改成「真实接口仍成立」，退出码仍是 0。
