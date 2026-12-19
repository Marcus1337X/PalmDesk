# PalmDesk

适合右手单指操作的 Android 远程桌面客户端。使用 Kotlin、Jetpack Compose 和 FreeRDP 3.34.2，直接连接启用了远程桌面的 Windows 主机。

[下载 PalmDesk.apk](https://github.com/Marcus1337X/PalmDesk/raw/refs/heads/main/debug/PalmDesk.apk) · Android 10 及以上 · arm64-v8a · 正式签名 · R8 优化

从调试版切换到正式签名版时，需要先卸载旧版。卸载会清除本地设备、凭据和偏好设置，请提前记录连接信息。后续同签名版本可直接覆盖安装。

## 使用

- 点击底栏右侧的加号添加设备。地址支持主机名、IPv4 和 IPv6，端口单独填写，默认为 3389。
- 点击卡片连接，点击铅笔修改地址，长按卡片可编辑、复制地址或删除。未开启保存凭据时，刚输入的密码仅在内存中保留至下次连接或进程结束。
- 首次连接或证书变更时，请通过可信渠道核对证书指纹。拒绝后可返回设备列表检查地址。
- 轻点触控板左半区发送左键，连点两次可双击。轻点右半区等待 250 毫秒后发送右键。在此期间再次点按右半区可锁住鼠标左键，抬手后可继续分段拖动，单击任意半区释放。两侧均可滑动移动指针，跨过分隔线不中断。任一侧长按 2 秒进入拖拽，松手释放。等待期间，指尖在起点周围 6 dp 内晃动不会中断计时或移动指针。直接双击远程画面可发送左键双击。
- 左上角显示缩小的移动轨迹、长按进度和操作状态。触控板左侧的等高滚轮上滑向上、下滑向下，每滚动一格，对应箭头亮起。静止时轻点发送鼠标中键，惯性滚动时轻点只停止滚动。
- 底栏左侧循环缩放，长按回到 100%。中间切换触控板与快捷键，长按可实时调节触控板宽度、滚轮宽度和两者间隙。滚轮默认宽 40 dp，间隙为 0 dp，也可在设置 → 触控板中调整。右侧打开手机输入法。
- 虚拟「删除」键对应 Windows Delete，可删除选中项或光标后的字符。
- 返回键依次关闭输入法、面板和会话。断开连接不会注销 Windows 用户。
- 切换到其他应用时，前台服务维持远程会话。允许通知后，可从通知栏返回桌面或断开连接。从最近任务中划掉 PalmDesk 会结束连接。
- 网络中断后，应用会等待默认网络恢复，随后在前台或后台自动重连，最多 3 次。系统强制终止进程后，需重新连接。
- 设置 → 常规 → 禁止截屏和后台预览默认开启。关闭后，系统可截取应用画面，并在最近任务中显示预览。
- 共享剪贴板默认开启，会在前台会话中与所连接的电脑同步纯文本。可在设置中关闭。UDP 为 FreeRDP 实验性功能，默认关闭。

## 构建

使用 Linux、JDK 17、Android SDK 35、Android NDK、CMake、Ninja、Git 和 Perl。设置 ANDROID_HOME 和 ANDROID_NDK_HOME 后在仓库根目录执行以下命令。

```sh
bash native.sh
./gradlew :app:assembleRelease
```

原生构建脚本会下载固定版本的 FreeRDP 和其依赖，并应用 `patches/` 下的重连和资源释放补丁。原生脚本或补丁变更后需要重新运行第一条命令。仅修改 Kotlin 代码时只需运行第二条命令。Release 构建启用 R8 代码优化和混淆，产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`。CI 仅生成未签名安装包。发布时在本机使用专用密钥通过 `apksigner` 签名并验证，随后覆盖 `debug/PalmDesk.apk`。

设备信息保存在 Room 中，凭据使用 Android Keystore 保护的 AES-GCM 密钥加密，应用偏好使用 DataStore。协议层复用 [FreeRDP Android JNI](https://github.com/FreeRDP/FreeRDP/tree/3.34.2/client/Android)，许可证见 [licenses](app/src/main/assets/licenses)。
