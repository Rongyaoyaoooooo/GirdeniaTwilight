# GirdeniaTwilight · RG DDS

基于 0r1as/Twilight-Princess-HD-Recomp 的 linux 分支 d7d13d1。应用包名 org.girdenia.twilight，运行时使用 Vulkan 和 SDL3。Android 13 起，arm64-v8a。DDS37 默认保持 30 Hz 逻辑并插值到 60 Hz。

## DDS38 双屏过渡

收藏品底部留黑，避免反射光标。手动存档切换期间保留上屏黑底，下屏继续使用原版存档画面。快速保存时优先检查已加载档的动作缓存，其次检查初始服装动作，仅在与当前画面相符时复用。没有匹配动作且停留时间不足时仍显示静帧。读档图使用 340 毫秒淡入淡出，片头转主菜单时下屏交叉淡化。

## DDS36 加载、存档与耳机

运行 front_assets.py 时需要自备 meta/bootTvTex.tga 和 content/res/Object/Title.pack.gz。启动时下屏使用原版石纹和狼纹。选档、收藏品手存和剧情保存分别识别。牧场后的 SAVEGID 仅在电视画面绘制，Vulkan 将它送到下屏，按原菜单位置解算触点。点选另一项时先移动焦点，再点已选项确认。原版写入和覆盖确认仍由游戏执行。

DDS37 的选档预览按 1.5 秒、45 帧正向循环。初始服装可用本地固定动作。使用初始装备在收藏品页停留约 3 秒后手动保存，在应用 files/collection 目录找到对应的 .png.loop.jpg，复制到本地构建目录的 front/idle.jpg 后再运行 package.py。使用游戏直接输出的图，系统录屏可能包含额外色温变换。其他装备使用实际收藏品画面的完整周期。快进快出时保留静帧。动画和截图保存在应用 files/collection，最多保留 12 份。没有预览的旧存档可在收藏品画面停留约 3 秒，手动存档后更新。装备相符的剧情存档可以继承已加载档的动画。

Android 直接从 AAudio 回调读取 48 kHz 立体声。小批次设备至少预留 10 ms 输出缓冲，大批次设备以一批加 512 帧为目标。游戏内部队列根据设备批次调整。诊断时可用 TPHD_AX_STATS=1 检查队列、欠载和丢弃计数。此处统计不含蓝牙传输或耳机解码。

## DDS31 桌面与双屏

主菜单、选档和游戏内使用独立的下屏布局。机身陀螺仪用于瞄准，触控、手柄与震动由 Android 端接入。可选的 [3DS Launcher 入口](banner/README.md) 支持标题动画、提示音和 HOME 挂起恢复。直接从 Android 图标启动无需修改共用入口。

## Windows 本地构建

工作目录应在源码仓库之外。建议使用短英文路径，并在工作目录准备以下文件。

- tools/cmake/data/bin/cmake.exe 及对应 share 目录（PyPI cmake 3.30.5），ninja.exe 1.11.1。
- ndk 指向 Android NDK r27d，android.jar 使用 API 35。JDK 21 和 Python 3 在 PATH 中。
- SDL3-3.4.18、glslang-16.0.0 和 lz4-1.10.0 均为解压后的源码目录，下载地址和 SHA-256 见 cmake/WindowsDependencies.cmake。
- gen 是 tools/recomp/recomp.py 从自己提供的美版 v81 code/Zelda.rpx 生成的输出目录。版本校验值见上游 README。

在仓库根目录使用 PowerShell 运行，替换实际路径。示例中的 game 提供重编译所用的美版程序，game-zh 提供已解包的日版 v81 中文资源，需包含 content 和 meta/iconTex.tga。

~~~powershell
python tools/recomp/recomp.py C:/game/code/Zelda.rpx C:/tp-work/gen
python -m pip install Pillow numpy fonttools
python android/front_assets.py C:/game-zh C:/tp-work/front C:/fonts/SourceHanSerifSC-VF.ttf C:/tp-work/sunset.png
./android/build.ps1 -Work C:/tp-work -BuildTools C:/Android/sdk/build-tools/35.0.0
~~~

front_assets.py 从本机游戏目录里的 content/res/Layout/saveres.pack.gz、LayoutRevo 中的 clctresR 和 main2DR 资源以及可选的开场截图 sunset.png 生成双屏菜单素材，并将思源宋体裁成标题提示用字，上屏选档文字与数字直接取自该版汉化的 Fontjp/rubyres.pack.gz 收藏品标题字库。生成物保留在本地。选档预览只读 save/user/ZTP0N.dat，选择和确认仍由原版菜单处理。

选档时在收藏品截图上叠加对应的待机动作。进入收藏品页后，程序用 PixelCopy 读取游戏自己的上屏表面，监听存档写入并按存档文件的 SHA-256 在 files/collection 目录缓存对应 PNG。没有匹配画面的存档使用装备格预览。已存在的存档也可以用该存档在收藏品页的 1200×720 原始上屏截图预置同名 PNG。请让应用先创建目录。

工作目录的 Twilight.apk 使用本地测试签名。保留 local.jks 用于后续覆盖安装。游戏文件、重编译输出、APK 和签名都只留在本地。

## 运行

先安装应用，再把解包后的 code、content、meta 放到应用外部 files/game 目录。确认应用可读取目录。游戏数据不含在 APK 的 assets 中。存档在 files/save，设置和着色器缓存位于 files/config。中文补丁在本地资源副本中覆盖日文消息和字库，宿主选择语言 0、地区 jp。

主屏使用 SDL 窗口。下屏的 Presentation 把 Surface 交给 Vulkan 渲染线程，按 4:3 布局显示 GamePad。短触保持至少 45 毫秒以跨过一次逻辑轮询。没有第二显示器时保留上游的单屏显示路径。

## DDS3 实机记录

上屏 1200×720，下屏 960×720。验证了中文标题提示、旅程记录、命名、普通模式和泉水开场。另用上游临时 TPHD_WARP 进入 F_SP103 第一日村庄，脚本摇杆移动，短触切换物品和地图，返回桌面再恢复两屏。测试配置已移除。未验证完整剧情、手动存读档、长时间稳定性和 60 帧。下屏保留原始宽高比，命名键盘沿用日文资源。

## DDS5

默认以 30 Hz 逻辑插值到 60 Hz，两块屏幕使用 Mailbox。1920×1080 单层主渲染目标按 2/3 缩放。只对指定调用点的常驻场景缓冲区取消 CPU 同步，其他复制保留同步。排查画面问题可在 files/env.txt 中单独设置 TPHD_DDS_NATIVE=1 恢复原分辨率，或 TPHD_DDS_SYNC_SCENE=1 恢复同步。TPHD_DDS_MOTOR_TEST=1 会在启动后发送一次约 267 ms 的测试信号，日常使用请移除该行。

内置手柄 484b:1101 的 ABXY 使用机身字母，L 对应游戏 ZL，ZL 对应游戏 L，右肩不换。直接在 VPADRead 合并按键，保留两次读取之间的短按。震动由游戏的马达信号驱动，切后台取消。

中文日版资源的按键补丁需单独安装。安装 oead 后，用未修改的 content 生成到新目录。原始文件留作还原，切勿用已对调的资源再次生成。先退出应用，再将输出 content 合并至机内 game 目录。此操作替换 main2DR.pack.gz、相关 Msgjp 消息包和两个大小索引，需与本机底包匹配。

~~~powershell
python android/dds_prompts.py J:/path/to/original/content J:/overlay/content
adb push J:/overlay/content /sdcard/Android/data/org.girdenia.twilight/files/game/
~~~

F_SP103 村口稳定后短测 59.7–60.1 swaps/s，逻辑约 30 Hz。冷启动和切场景存在波动。此数据未测量按键到显示的完整延迟。


## DDS8 双屏与菜单

上屏按窗口比例计算相机，主屏 HUD 的心、方向键、动作键和卢比组围绕各自角落放大 24%。暂停遮罩在原始面板绘制时扩展。启动时通过 android/menu.py 在构建目录生成 v81 存档菜单的修改副本，默认选择 GamePad，存档页仅保留三个存档。原始 gen 不会被改写。请从未换过键的资源重新运行一次上述 dds_prompts.py，同时生成“请看下屏”和“请看上屏”。

下屏按 960×720 坐标独立排版。runtime/src/dds_layout.h 中每个组件都用原始画面的 960×540 坐标指定来源，以统一比例放在新画布上。显示和触摸共用这张表。物品页各格独立定位，地图页左减右加。存档等未单独拆分的界面等比居中，标题动画居中裁切。其他地图类型、拖拽物品与弹窗需要在对应进度继续验证。

插帧时在每次逻辑步最后一次绘制才提交下屏，避免交替显示清空帧。帧类型及下屏布局随 OP_SWAP 命令发送，渲染线程使用该帧的布局。若退回 30 Hz，每步只有一次绘制，同样会提交下屏。

## DDS9 十字键菜单

十字键上打开大地图，下打开收藏品。按键触发时先保留下屏，打开后由 J2D 的地图和收藏品绘制调用维持上屏全屏与下屏触摸锁。跳过下屏提交，Android 的半透明黑色遮罩盖住最后一帧，关闭时随正常页面恢复。Java、触摸映射和 VPADRead 均拦截触摸。A、B 提示在各自文字组上定位，并与按钮使用同一缩放锚点。

## DDS10 上屏菜单比例

大地图和收藏品使用相同的横纵缩放系数，RG DDS 上为 1.03。顶部和底部剩余的窄边由菜单自身的深色背景镜像延展。标题和正常游戏保持各自的显示方式。

## DDS11 动作提示闪光

HUD 的 pika_n 调用树与按钮分离。仅在动作按钮的调用范围内按同一右上角锚点放大，避免影响其他界面共享的光效。使用相同场景和摇杆时序检查第 519、524 帧，验证了翻滚提示的亮点与 A 键重合。

## DDS12 菜单和暂停提示

上屏打开大地图和收藏品时沿用游戏视口，取消 DDS10 的 1.03 倍整屏放大。边缘只镜像半个留边宽度，避免复制按钮边框。标题、按键和说明在 J2D 组内单独放大，保持地图和场景比例。暂停时隐藏右上角动作键、标签及闪光，放大「已暂停」和「请看下屏」。

下屏物品页底部单独绘制 1.6 倍「A 信息」，与最后一排物品格分离。android/test_layout.cpp 检查底栏边界和触摸坐标逆变换。

## DDS13 下屏切页和小字

切换物品和小地图时，暂留上一完整帧及其触摸坐标，过滤只有页头或两个页面同时出现的帧。两个连续提交都指向目标页才显示，正常页面持续刷新。小地图地名裁片与页签、分隔线和地图框保持间距。

用 python android/dds_serif.py <当前content副本> <思源宋体VF.ttf> <本地字位表> <独立输出目录> 生成小字补丁。字位表是本地汉化字库第 264 至 2598 格的 Unicode 字符，不能直接用 CP932 替代。保留 BFN 字宽、英文、标点和 rubyres。输出的 fontres.pack.gz、FileSizeList.txt 和 DecompressedSizeList.txt 作为一组部署或回退。生成前应确认 content 副本包含现用键位与提示修改。

## DDS16 场景切换

切换区域时，原生绘制路径会从实时场景切到缩放过的副本，GamePad 的原有页面也会提前消失。若淡出前已显示物品页或小地图，保留当时的两张扫描缓冲和下屏布局，继续提交淡出画面，进入全黑后恢复正常更新。标题、存档、暂停和上屏菜单不主动触发这个逻辑。场景名清空时保持原有标题状态。

两屏共用 JUTFader 的计数和时长。原生颜色字段在淡出前段可能固定为 255，不能直接用它控制亮度。设置 TPHD_TRACE_DDS=1 可跟踪场景名、页面标志、淡入淡出状态、遮罩强度和扫描缓冲保留标志。android/test_layout.cpp 覆盖两种页面的淡出、加载、恢复、页签切换和触摸映射。

## DDS19 过场镜头

DDS16 从淡出第一帧起同时保留上下屏，角色跑出画面的过程被截断。下屏仍沿用原策略，上屏在实时相机和绘制状态有效时继续接收游戏画面。交接后只对剩余亮度做衰减，避免重复叠加遮罩。F_SP103 林克家到村庄的 103 步淡出会在状态更新前放大，因此这类淡出从第 25 步开始保留上屏。其他时长由相机和绘制状态决定。没有调整场景触发位置、游戏逻辑或淡出总时长。

## DDS20 草坡投影

村口的坡面和路面可能同时接收林克的脚部阴影。Android Vulkan 仅针对实测的投影程序组合，在 384×384 角色阴影贴图上进行额外判断。顶点阶段传递地面世界高度，像素阶段用投影矩阵的 V 轴和脚底位置估算对应投影点的高度。地面高于该点 32 至 50 个游戏单位时逐渐减弱，给脚边和斜坡留出余量。这个估算没有逐像素的角色深度，遇到极陡的坡面仍可能有误差。

复测时从林克家进入村庄，在孩子附近确认 NPC 投影，沿路走到草台阶下方，面向村口观察坡面及脚下。另检查从坡沿跳下时阴影的分布。128×128 贴图不启用高度筛选。
