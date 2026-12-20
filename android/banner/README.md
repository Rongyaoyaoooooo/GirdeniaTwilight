# 塞尔达传说 黄昏公主 HD

在 APK 工作目录的 entry 子目录生成本机 3DS Launcher 元数据。原始游戏和模板留在本地。需要 Python、NumPy、Pillow 和 opencv-python，以及自有的 mm21.cci、land.cci 模板。使用日版 v81 汉化资源，标题字形索引对应收藏品字库。

1. 在 entry 下放置两个模板。执行 python -X utf8 <android>/banner/assets.py <游戏目录>，目录内应有 meta 和 content。生成图标、标题贴图及 24 kHz 单声道提示音。
2. 在同一目录执行 python -X utf8 <android>/banner/pack.py。将生成的 CCI 原名复制到 roms/3ds。更新时在桌面长按图标，选择原生图像，再重新读取。
3. 使用原有方式构建游戏 APK。只构建 APK 时运行 front_assets.py 也可生成图标。
4. 共用入口补丁只接受原 3.5-Wind36 APK。保留备份，执行 python <android>/host/build.py --base <原APK> --tools <build-tools目录> --platform <android.jar> --out <未签名APK>，使用原密钥签名并验证。仅 classes2.dex 改变，版本显示沿用原宿主。其他版本请手动合并 WindRoute.java 的文件名分发逻辑。
5. 仅为此条目选择 RG DDS 重编译入口。核对 HOME 挂起、继续和关闭软件。

CCI 仅含图标、标题、动画和音频，游戏运行依赖已安装的 org.girdenia.twilight。中文标题使用独立地区层，狼纹、英文标志和粒子使用通用层。保留旋转轨道及其顺序，变动后在桌面确认不会回退到静态图标。
