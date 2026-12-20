"""Produce an unsigned Pocket 3.5-Wind36 host with the optional WindRoute factory."""

import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

here = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
for name in ("base", "tools", "platform", "out"):
    parser.add_argument("--" + name, type=Path, required=True)
args = parser.parse_args()
if args.out.exists():
    parser.error("Choose a new output path")
with args.base.open("rb") as src:
    digest = hashlib.sha256()
    for block in iter(lambda: src.read(1048576), b""):
        digest.update(block)
if digest.hexdigest() != "aa9895f5fdc32efe11a54e039a6cefff39015400fd39a001a236165e42a89991":
    parser.error("Different host build. Integrate WindRoute.java into its own source instead.")
tools = args.tools.resolve()
sdk = args.platform.resolve()
with tempfile.TemporaryDirectory(prefix="wind-host-") as temp:
    work = Path(temp)

    def run(*cmd):
        subprocess.run([str(c) for c in cmd], cwd=work, check=True)

    shutil.copyfile(here / "WindRoute.java", work / "WindRoute.java")
    (work / "classes").mkdir()
    run(
        "javac",
        "-encoding",
        "UTF-8",
        "--release",
        11,
        "-classpath",
        sdk,
        "-d",
        "classes",
        "WindRoute.java",
    )
    classes = sorted((work / "classes").rglob("*.class"))
    run(
        "java",
        "-cp",
        tools / "lib/d8.jar",
        "com.android.tools.r8.D8",
        "--min-api",
        30,
        "--lib",
        sdk,
        "--output",
        ".",
        *classes,
    )
    with zipfile.ZipFile(args.base) as base, zipfile.ZipFile(work / "raw.apk", "a") as out:
        for entry in base.infolist():
            if entry.filename != "classes2.dex" and not entry.filename.startswith("META-INF/"):
                with base.open(entry) as src, out.open(entry, "w") as dst:
                    shutil.copyfileobj(src, dst, 1024 * 1024)
        out.write(work / "classes.dex", "classes2.dex")
    run(tools / "zipalign.exe", "-f", 4, "raw.apk", "aligned.apk")
    args.out.parent.mkdir(exist_ok=True, parents=True)
    shutil.copyfile(work / "aligned.apk", args.out)
