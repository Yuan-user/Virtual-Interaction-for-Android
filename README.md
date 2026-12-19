# Virtual Interaction

一个本地的“空气弹幕”Android App：在屏幕上悬浮播放预设/自定义文案，像直播时弹幕飞过一样，不需要联网。

## 碎碎念

说真的，小时候天天幻想自己是那种大主播，屏幕上弹幕哗哗刷，左边一句“主播好可爱”，右边一句“666666”，然后我就对着空气一条条接话，演得可认真了哈哈哈哈。

所以就有了这个 App：不用联网，没有真观众，但打开以后满屏弹幕滚来滚去，还真有点像那么回事。自己编点台词丢进去，瞬间空气里全是人——虽然现在也不是主播（笑）。

## 功能

- 全屏多轨道弹幕，随机文案，不重复刷同一条
- 自定义文案（输入添加、长按列表删除）
- 可调：字体大小、滚动速度、透明度、舞台轨道数、弹幕密度
- 主题：深色 / 浅色 / 跟随系统
- 常驻通知栏 + “关闭弹幕”按钮
- 设置本地持久化，重启后保留

## 首次使用

1. 安装 APK 后打开，授予「悬浮窗」权限（显示在其他应用上层）和「通知」权限
2. 点击「开启弹幕」
3. 可在下方输入框添加自己的文案；长按「我的文案」里的条目可删除

## 构建

- 需要 JDK 17 和 Android SDK（compileSdk 34）
- 仓库里没有 Gradle wrapper，使用系统 Gradle 8.7：

```bash
export ANDROID_HOME=/path/to/android-sdk
gradle assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

> 备注：当前开发环境是 Android 手机上的 proot（arm64），Gradle 自带的 aapt2 是 x86 的，
> `gradle.properties` 里用 `android.aapt2FromMavenOverride` 指向了一个 qemu 包装脚本才能构建。
> 在普通电脑上构建时请删掉这一行。

## 目录

- `app/src/main/java/com/yuan/kongqidanmu/`：`MainActivity` 设置界面、`DanmuService` 悬浮弹幕服务、`Prefs` 配置存储

## License

MIT License. 见 [LICENSE](LICENSE)。
