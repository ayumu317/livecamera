# 巡礼 Android 多 Agent 协作 P0

## 三个工作区

- 集成负责人使用 D:/codex/livecamera-integration 的 develop。负责合并、测试、日常 PJZ110 装机。
- Antigravity 使用 D:/codex/livecamera-lbs 的 ui/anime-visual-redesign。
- 巡礼助手使用 C:/Users/s1867/.codex/worktrees/xunli-google-maps/livecamera-lbs 的 codex/maps-stage1。
- 三者必须共用同一个 Git common dir。独立克隆及其他电脑不共享占用。远端 main 不参与这套试点。

## 开工与收工

在所属工作区根目录运行 Python 3.10+。先读 D:/codex/pa/chat/status 下 multi-agent-coordination、codex-livecamera-assistant、antigravity-ui 及最新 log。status 和 start 会列出这些文件的更新时间。检查范围包括本地及 origin 三个分支、共同基线、当前分支是否包含 develop、未提交或合并中的工作。联网核对失败时停止。未登记的其他脏分支需先对齐。

```powershell
git fetch origin
git status -sb
python scripts/coord.py status
python scripts/coord.py check
python scripts/coord.py start antigravity-ui "语音按钮" app/src/main/res/layout/view_agent_workspace.xml
```

仅在 start 成功后编辑，保存返回的任务 ID。路径相对仓库根，空格用引号，多个路径用空格分隔，目录覆盖子路径，点号占用整个仓库。示例名称和范围按实际任务替换。同一分支只允许一个任务。同机占用使用 Git 公共目录内的 SQLite 写事务，大小写、父子路径冲突会拒绝。共享接口、布局 ID 或同一业务行为即使文件不同也要先商量。

```powershell
python scripts/coord.py extend antigravity-ui <任务ID> <追加路径>
# 完成受影响测试、检查 diff 和密钥扫描，仅提交认领范围
python scripts/coord.py finish antigravity-ui <任务ID>
```

尖括号内容须替换。finish 检查认领人、分支、干净状态、基线及净差异范围。超范围先协商再 extend。中断后用 status 查看，回原工作区继续或确认无待处理改动后由原负责人 finish。不得删库、抢占、自动过期或重置他人修改。ID 与负责人是协作标识，不提供身份认证。未完成的工作先保留。finish 后同步 chat 记录提交、测试、剩余风险。未授权勿推送、发布或安装。

## 集成和同步

1. 确保所有任务已结束，负责人在 develop 认领整个仓库，例如 python scripts/coord.py start integration "合并已验收增量" . 。落后于远端先核对并快进，分叉先解决。对照 chat 与两分支提交范围。按 Git 父链合并，避免重复使用旧补丁。保留双方代码，核对重叠功能并做受影响测试。
2. 集成完成提交后 finish。确认两工作树干净、无人正在操作、分支未漂移，在各自工作区 git merge --ff-only develop。不能快进就停止，重新核对增量。经授权可用 git push --atomic origin develop ui/anime-visual-redesign codex/maps-stage1 后回读三个远端哈希，禁止强推。未发布的 develop 会阻止下一轮开工。
3. 在 chat 登记统一提交和证据。三条分支不会自动互相合并。多 Agent 对话只评审和做隔离实验，不直接执行装机。

## 日常装机

仅在集成目录，设置 ANDROID_HOME。使用 adb devices -l 确认 USB 序列号。先执行只读预检。仅经用户授权、完成必要的界面验收后才追加 --execute。

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA/Android/Sdk"
python scripts/coord.py install <USB序列号>
python scripts/coord.py install <USB序列号> --execute
```

预检要求无任务，三分支本地远端共六个引用一致，工作区干净，PJZ110 的已安装包与上次成功记录一致。首个基准为 6ee8136 装机哈希。执行时临时克隆 develop，离线无构建缓存跑扫描、JVM 单测和 Debug 构建，核对包名、签名、提交、设备、APK，随后仅执行覆盖安装并读回哈希。失败或设备换包须先核对真实装机历史，不会降级、卸载或清空数据。装完记录提交、APK SHA256、安装时间及验证边界到 chat。签名变更、换机、首次空机或安装中断后哈希不符，需负责人另行核验后再设计迁移。

保护只覆盖此入口。直接运行 adb、IDE、其他脚本或手动改库能绕过，禁止用它们替代日常装机入口。SQLite 占用不锁 Git 和远端，复核到执行间仍有竞态。脚本不自动触发真机测试，也不证明所有业务行为正确。隔离测试可运行 python scripts/test_coord.py。
