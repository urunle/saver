#!/usr/bin/env python3
"""Offline source checks, environment preflight, logged builds and safe ZIP export.

Uses only Python's standard library. Run --help for commands. Source checks are
structural checks, not a substitute for Kotlin compilation or device testing.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NAME = "ADHD_Daily_Timeline"
ZIP_NAME = NAME + "_Source.zip"
SDK_PLATFORM = "android-36"
BUILD_TOOLS = "36.0.0"
ANDROID = "{http://schemas.android.com/apk/res/android}"
EXCLUDED_DIRS = {".git", ".gradle", ".idea", ".kotlin", "build", "__pycache__", "verification-output"}
EXCLUDED_NAMES = {"local.properties", ".DS_Store", "Thumbs.db", ".env"}
EXCLUDED_SUFFIXES = {".iml", ".pyc", ".tmp", ".log", ".jks", ".keystore", ".apk", ".aab", ".zip", ".hprof"}
REQUIRED = {
    "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "app/build.gradle.kts",
    "gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.properties", "gradle/wrapper/gradle-wrapper.jar",
    "app/src/main/AndroidManifest.xml", "app/src/main/kotlin/ir/daylight/timeline/MainActivity.kt",
    "app/src/main/kotlin/ir/daylight/timeline/model/PlanTask.kt",
    "app/src/main/kotlin/ir/daylight/timeline/model/TimelineMath.kt",
    "app/src/main/kotlin/ir/daylight/timeline/data/TaskRepository.kt",
    "app/src/main/kotlin/ir/daylight/timeline/ui/TimelineView.kt",
    "app/src/main/kotlin/ir/daylight/timeline/ui/TaskEditor.kt",
    "app/src/main/res/font/vazirmatn_regular.ttf", "app/src/main/res/font/vazirmatn_medium.ttf",
    "licenses/Vazirmatn-OFL.txt", "licenses/upstream-assets.json", "THIRD_PARTY_NOTICES.md",
    ".github/workflows/android-apk.yml", "build_debug.bat", "build_debug.sh", "README.md",
    "tools/project_tool.py", "docs/QA.md", "docs/TOOLCHAIN.md",
}


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def source_check():
    missing = sorted(path for path in REQUIRED if not (ROOT / path).is_file())
    require(not missing, "Missing project files:\n" + "\n".join(missing))
    for path in (ROOT / "app/src").rglob("*.xml"):
        ET.parse(path)
    manifest = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
    require(not manifest.findall("uses-permission"), "App manifest must not declare permissions")
    application = manifest.find("application")
    require(application.get(ANDROID + "allowBackup") == "false", "Device backup must be disabled")
    require(application.get(ANDROID + "supportsRtl") == "true", "RTL support is required")
    require(len(application.findall("activity")) == 1, "Exactly one Activity is required")
    assets = json.loads((ROOT / "licenses/upstream-assets.json").read_text(encoding="utf-8"))
    for relative, details in assets.items():
        require(hashlib.sha256((ROOT / relative).read_bytes()).hexdigest() == details["sha256"], "Upstream asset was changed: " + relative)
    with zipfile.ZipFile(ROOT / "gradle/wrapper/gradle-wrapper.jar") as archive:
        require(archive.testzip() is None, "Corrupt Gradle wrapper JAR")
        require("org/gradle/wrapper/GradleWrapperMain.class" in archive.namelist(), "Incomplete wrapper JAR")
    for relative in ("app/src/main/res/font/vazirmatn_regular.ttf", "app/src/main/res/font/vazirmatn_medium.ttf"):
        require((ROOT / relative).read_bytes().startswith(b"\x00\x01\x00\x00"), "Invalid font: " + relative)
    banned = re.compile(r"(?:androidx\.compose|androidx\.room|dagger\.hilt|retrofit2|com\.google\.firebase|java\.net\.|android\.webkit\.WebView)")
    for path in (ROOT / "app/src/main").rglob("*.kt"):
        require(not banned.search(path.read_text(encoding="utf-8")), "Unexpected runtime API: " + str(path.relative_to(ROOT)))
    print("PASS source structure, XML, permission-free manifest, one Activity, RTL, font and wrapper integrity")


def sdk_root():
    candidate = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if candidate:
        return Path(candidate).expanduser()
    local = ROOT / "local.properties"
    if local.is_file():
        for line in local.read_text(encoding="utf-8").splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.split("=", 1)[1].replace("\\:", ":").replace("\\\\", "\\"))
    if os.name == "nt":
        default = Path(os.environ.get("LOCALAPPDATA", str(Path.home()))) / "Android/Sdk"
    elif sys.platform == "darwin":
        default = Path.home() / "Library/Android/sdk"
    else:
        default = Path.home() / "Android/Sdk"
    return default if default.is_dir() else None


def preflight(source_only=False):
    source_check()
    print(f"Python {sys.version.split()[0]}; shell: {os.environ.get('COMSPEC') or os.environ.get('SHELL') or os.name}")
    if source_only:
        return
    executable = "java.exe" if os.name == "nt" else "java"
    java = str(Path(os.environ["JAVA_HOME"]) / "bin" / executable) if os.environ.get("JAVA_HOME") else shutil.which("java")
    require(java and Path(java).is_file(), "Missing JDK. Install Temurin JDK 17 and set JAVA_HOME to its directory, then add JAVA_HOME/bin to PATH.")
    version = subprocess.run([java, "-version"], capture_output=True, text=True, check=True)
    description = version.stderr + version.stdout
    match = re.search(r'version "(\d+)', description)
    require(match and 17 <= int(match.group(1)) <= 26, "JDK must be supported by Gradle 9.6.0 (17-26). Recommended: JDK 17.\n" + description)
    print(next(line for line in description.splitlines() if 'version "' in line))
    sdk = sdk_root()
    require(sdk is not None, 'Missing Android SDK. Install Android command-line tools or Android Studio; set ANDROID_HOME. Then run sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools" and sdkmanager --licenses.')
    executable_suffix = ".exe" if os.name == "nt" else ""
    required_components = {
        sdk / "platforms" / SDK_PLATFORM / "android.jar": "platforms;android-36",
        sdk / "build-tools" / BUILD_TOOLS / ("aapt2" + executable_suffix): "build-tools;36.0.0",
        sdk / "build-tools" / BUILD_TOOLS / ("zipalign" + executable_suffix): "build-tools;36.0.0",
    }
    missing = sorted({package for path, package in required_components.items() if not path.is_file()})
    require(not missing, "Missing SDK component(s): " + ", ".join(missing) + "\nInstall with sdkmanager " + " ".join('"' + part + '"' for part in missing))
    print(f"PASS JDK, Android SDK platform 36 and Build Tools {BUILD_TOOLS}; SDK: {sdk}")


def verify_apk(path=None):
    apk = Path(path) if path else ROOT / "app/build/outputs/apk/debug/app-debug.apk"
    require(apk.is_file(), "APK not found: " + str(apk))
    with zipfile.ZipFile(apk) as archive:
        require(archive.testzip() is None, "APK ZIP checksum failure")
        names = set(archive.namelist())
        require("AndroidManifest.xml" in names and "classes.dex" in names, "APK is missing compiled app content")
        require(any("vazirmatn" in name and name.endswith(".ttf") for name in names), "APK has no bundled font")
    sdk = sdk_root()
    require(sdk is not None, "SDK required for APK manifest verification")
    tools = sdk / "build-tools" / BUILD_TOOLS
    aapt = tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    permissions = subprocess.run([str(aapt), "dump", "permissions", str(apk)], capture_output=True, text=True, check=True)
    require("uses-permission" not in permissions.stdout, "Unexpected APK permission:\n" + permissions.stdout)
    signer = tools / ("apksigner.bat" if os.name == "nt" else "apksigner")
    subprocess.run([str(signer), "verify", str(apk)], check=True)
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    print(f"PASS compiled APK content, embedded font, zero permissions and APK signature\nAPK: {apk}\nSHA-256: {digest}")
    return digest


def build(background=False):
    preflight()
    output_dir = ROOT / "verification-output"
    output_dir.mkdir(exist_ok=True)
    if background:
        with (output_dir / "build-session.log").open("w", encoding="utf-8") as output:
            process = subprocess.Popen([sys.executable, str(Path(__file__).resolve()), "build"], cwd=ROOT, stdout=output, stderr=subprocess.STDOUT)
        print(f"Build started: PID {process.pid}; log: {output_dir / 'build-session.log'}")
        return
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    if os.name != "nt":
        wrapper.chmod(wrapper.stat().st_mode | stat.S_IXUSR)
    command = [str(wrapper), "--no-daemon", "--console=plain", "--stacktrace", "testDebugUnitTest", "lintDebug", "assembleDebug", "assembleDebugAndroidTest"]
    print("Running " + " ".join(command), flush=True)
    started = time.time()
    log_path = output_dir / "gradle-build.log"
    if log_path.exists():
        log_path.rename(output_dir / ("gradle-build-" + str(time.time_ns()) + ".log"))
    with log_path.open("w", encoding="utf-8") as log:
        process = subprocess.Popen(command, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        for line in process.stdout:
            log.write(line)
            log.flush()
            print(line, end="", flush=True)
        code = process.wait()
    result = {"exit_code": code, "elapsed_seconds": round(time.time() - started, 1), "tasks": command[4:], "device_tests_executed": False}
    if code == 0:
        try:
            reports = list((ROOT / "app/build/test-results/testDebugUnitTest").glob("TEST-*.xml"))
            suites = [ET.parse(path).getroot() for path in reports]
            counts = {key: sum(int(suite.get(key, "0")) for suite in suites) for key in ("tests", "failures", "errors", "skipped")}
            require(counts["tests"] > 0 and counts["failures"] == 0 and counts["errors"] == 0, "Unit test reports are absent or contain failures: " + str(counts))
            result["unit_tests"] = counts
            print("PASS unit test report verification: " + str(counts), flush=True)
            result["apk_sha256"] = verify_apk()
        except (OSError, RuntimeError, ValueError, subprocess.SubprocessError, zipfile.BadZipFile) as error:
            result["verification_error"] = str(error)
    (output_dir / "build-result.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    require(code == 0, f"Gradle failed with exit code {code}. See verification-output/gradle-build.log; fix the first actual error before retrying.")
    require("verification_error" not in result, result.get("verification_error", ""))
    print("BUILD AND APK VERIFICATION PASSED", flush=True)


def excluded(relative):
    return bool(set(relative.parts) & EXCLUDED_DIRS) or relative.name in EXCLUDED_NAMES or relative.suffix.lower() in EXCLUDED_SUFFIXES or relative.name.startswith(".env.")


def verify_zip(path):
    path = Path(path).resolve()
    with zipfile.ZipFile(path) as archive:
        require(archive.testzip() is None, "ZIP integrity check failed")
        names = archive.namelist()
        require(len(names) == len(set(names)), "ZIP has duplicate entries")
        for name in names:
            relative = PurePosixPath(name)
            require(not relative.is_absolute() and ".." not in relative.parts and relative.parts[0] == NAME, "Unsafe ZIP path: " + name)
            require(not excluded(PurePosixPath(*relative.parts[1:])), "Excluded file in source ZIP: " + name)
        require(all(NAME + "/" + part in names for part in REQUIRED), "ZIP is missing required project files")
    print(f"PASS ZIP testzip(), safe paths, exclusions and required files: {len(names)} files\nZIP: {path}\nBytes: {path.stat().st_size}\nSHA-256: {hashlib.sha256(path.read_bytes()).hexdigest()}")


def package(output_directory, replace=False):
    source_check()
    destination_dir = Path(output_directory).resolve() if output_directory else Path.cwd().resolve()
    require(destination_dir.is_dir(), "Output directory does not exist")
    require(destination_dir != ROOT and ROOT not in destination_dir.parents, "Run package from the original launch directory, alongside the project folder.")
    destination = destination_dir / ZIP_NAME
    require(replace or not destination.exists(), "ZIP already exists; inspect it before explicitly passing --replace")
    paths = sorted(path for path in ROOT.rglob("*") if path.is_file() and not excluded(path.relative_to(ROOT)))
    require(all(not path.is_symlink() for path in paths), "Source symlinks are not permitted in export")
    for path in paths:
        if path.suffix in {".kt", ".kts", ".properties", ".xml", ".yml", ".md", ".json"}:
            text = path.read_text(encoding="utf-8")
            require(not re.search(r"(?:[A-Za-z]:\\(?:Users|VVVV)\\|/Users/[^/]+/|/home/[^/]+/)", text), "Machine-specific path in " + str(path.relative_to(ROOT)))
    with zipfile.ZipFile(destination, "w" if replace else "x", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in paths:
            name = NAME + "/" + path.relative_to(ROOT).as_posix()
            info = zipfile.ZipInfo(name)
            info.create_system = 3
            mode = 0o755 if path.name == "gradlew" or path.suffix == ".sh" else 0o644
            info.external_attr = (stat.S_IFREG | mode) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            archive.writestr(info, path.read_bytes())
    verify_zip(destination)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    check = commands.add_parser("preflight")
    check.add_argument("--source-only", action="store_true")
    compile_command = commands.add_parser("build")
    compile_command.add_argument("--background", action="store_true")
    apk = commands.add_parser("verify-apk")
    apk.add_argument("path", nargs="?")
    export = commands.add_parser("package")
    export.add_argument("--output-dir")
    export.add_argument("--replace", action="store_true")
    verify = commands.add_parser("verify-zip")
    verify.add_argument("path")
    args = parser.parse_args()
    try:
        if args.command == "preflight": preflight(args.source_only)
        elif args.command == "build": build(args.background)
        elif args.command == "verify-apk": verify_apk(args.path)
        elif args.command == "package": package(args.output_dir, args.replace)
        elif args.command == "verify-zip": verify_zip(args.path)
    except (OSError, RuntimeError, ValueError, subprocess.SubprocessError, zipfile.BadZipFile) as error:
        print("ERROR: " + str(error), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
