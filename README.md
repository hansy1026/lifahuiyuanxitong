# 「志芳发艺」理发店会员管理系统（Android 平板端 + 手机轻量端）

面向中小理发店的 **0 元/月纯离线优先 + 坚果云 WebDAV 免费多设备同步** 会员管理与收银系统，使用 **Kotlin + Jetpack Compose + Room SQLite + Sherpa-ONNX + llama.cpp (NDK JNI)** 原生构建。

> **隐私声明**：本仓库仅包含开源应用源码与构建文档，**不包含任何真实会员数据、消费流水、坚果云账号密码或门店真实微信收款码**。

---

## 核心特性

### 1. 同一工程双端产出（Product Flavors）
- **平板完整版（`tablet`）**：专为 12.1 寸横屏平板（如 vivo Pad3）前台收银打造，内置离线语音唤醒、本地 RAG 查库问答、全屏电子价目展板与防误触 4 位密码锁。
- **手机轻量版（`phone`）**：专为安卓手机竖屏单手操作重新排版，编译时自动剔除 233MB 语音模型与原生大模型库（约 44MB），随时随地查看会员、收银记账、上下架门店活动与查看营收统计。

### 2. 理发店完整会员与收银工作流
- **无门槛灵活建档**：支持仅填姓名或仅填手机号建档，建档时可直接录入老会员初始储值余额与各永久次卡剩余次数。
- **两列会员管理 + 实时搜索**：收银顶栏支持按姓名任意字或手机号任意数字即时下拉搜索（配尾号快输小键盘）；独立「会员」页两列网格浏览、查看完整未打码手机号、编辑资料及二次确认级联删除。
- **储值与永久次卡全场景**：
  - 预置 3 种永久次卡（男发卡、男士染发+剪发卡、洗发卡）及自由新增/改价；
  - 支持一次性充 300 / 500 自动登记满充赠品洗发水（待领 / 核销台账）；
  - 支持储值余额全店消费与余额抵扣买次卡、线下收款开卡、任意流水一键错账冲正留痕。
- **全屏活动展板与防误触安全锁**：
  - 自动轮播门店活动（支持后台一键上架 / 下架 / 编辑）与价目表；
  - 展板返回管理台及锁屏界面均启用 4 位 PIN 密码保护（不泄露初始密码，且展板与锁屏期间自动禁用语音唤醒；修改密码强制校验原密码）。

### 3. 纯离线语音助手 + 端侧轻量化 RAG（仅平板完整版）
- **三段式离线语音管道**：Sherpa-ONNX KWS 自定义中文唤醒词（如「小芳小芳」）+ 持续聆听 + 手动「说完了，开始识别」按钮防抢答 + SenseVoice-Small int8 离线中文识别 + 离线 TTS 播报。
- **平板端本地 RAG（`LocalSalonRagEngine`）**：每次提问实时从 Room SQLite 检索全量会员、上架活动、次卡价目、待领赠品与今日营收统计，再结合端侧 NDK `llama.cpp`（外置 `Qwen2.5-1.5B-Instruct Q4_K_M GGUF`，分块 prefill 防溢出）生成准确口语回复；未导入大模型时也可直接依据检索结果精准作答。

### 4. 0 元/月坚果云 WebDAV 多设备智能合并同步
- **离线优先，不断网也能用**：每张业务表带全局 `syncUuid` + `updatedAt` 时间戳 + 软删除墓碑表（`sync_tombstones`），采用 `Pull → 逐条时间戳智能合并 → Push` 机制，双端各自新增数据自动合并、已删记录不会复活。
- **一键绑定口令**：主平板配置好坚果云 WebDAV 第三方应用密码后，一键复制 `ZFSYNC1:...` 绑定口令发到手机粘贴即可 3 秒自动同步。
- **本地防丢备份**：支持导出 `.zfbak` 快照一键分享微信/网盘、恢复备份、导出 Excel UTF-8 BOM CSV 及批量导入老会员 CSV。

---

## 项目结构

```text
.
├── build-apk.ps1                                   # Windows 一键编译平板版 + 手机版 Release APK 脚本
├── vivoPad3安装与使用指南.md                         # 平板与手机端安装、同步及大模型导入指南
└── zhifang-salon-android/
    ├── build.gradle.kts / settings.gradle.kts
    └── app/
        ├── build.gradle.kts                        # tablet / phone 双 Flavor 与 NDK CMake 配置
        └── src/
            ├── main/
            │   ├── cpp/                            # llama.cpp JNI 分块推理封装 (llama_jni.cpp)
            │   └── java/com/zhifang/salon/
            │       ├── data/db/                    # Room v3 实体、DAO 与无损迁移 (v1->v2->v3)
            │       ├── data/repo/                  # 账务事务仓库与 DataStore 配置存储
            │       ├── data/sync/                  # OkHttp 坚果云 WebDAV 与 SyncMergeEngine
            │       ├── data/backup/                # .zfbak 备份恢复与 CSV 导入导出
            │       ├── voice/                      # 指令解析、拼音音素转换与本地 RAG 检索引擎
            │       └── ui/                         # Compose 平板横屏 UI 与手机竖屏 UI (ui/phone/)
            ├── tablet/                             # 平板专属 Sherpa-ONNX 语音引擎与 llama.cpp JNI 桥接
            ├── phone/                              # 手机轻量版空壳占位实现
            └── test/                               # JUnit 单元测试（口令解析、RAG、WebDAV 合并与 MKCOL）
```

---

## 本地编译准备（由于体积与隐私，以下文件未随仓库上传）

如需自行编译 APK，请准备以下依赖并放到对应目录：

1. **门店二维码（可选）**：将收款码与店主微信二维码放至 `zhifang-salon-android/app/src/main/assets/qr/`，分别命名为 `wechat-pay-qr.jpg` 和 `wechat-owner-qr.jpg`。
2. **仅编译手机轻量版（`phone`）**：无需下载任何语音模型或 `llama.cpp`，直接运行：
   ```bash
   cd zhifang-salon-android
   ./gradlew assemblePhoneRelease
   ```
3. **编译平板完整版（`tablet`）额外依赖**：
   - 将 `sherpa-onnx-1.12.15.aar` 放入 `zhifang-salon-android/app/libs/`；
   - 将 `llama.cpp`（tag `b4800`）源码放入 `zhifang-salon-android/third_party/llama.cpp/`；
   - 将 Sherpa-ONNX KWS、Silero VAD、SenseVoice-Small int8 模型文件放入 `zhifang-salon-android/app/src/tablet/assets/models/{kws,vad,asr}/`；
   - 运行 `./gradlew testTabletDebugUnitTest testPhoneDebugUnitTest assembleTabletRelease assemblePhoneRelease`（若 Windows 项目路径含中文字符，请参考根目录 `build-apk.ps1` 使用 `subst` 映射纯 ASCII 盘符编译）。
