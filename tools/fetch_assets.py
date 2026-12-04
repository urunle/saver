#!/usr/bin/env python3
"""Fetch unmodified upstream font and wrapper assets. No pip dependencies."""
import concurrent.futures
import hashlib
import json
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
ASSETS = {
    "app/src/main/res/font/vazirmatn_regular.ttf": "https://raw.githubusercontent.com/rastikerdar/vazirmatn/v33.003/fonts/ttf/Vazirmatn-Regular.ttf",
    "app/src/main/res/font/vazirmatn_medium.ttf": "https://raw.githubusercontent.com/rastikerdar/vazirmatn/v33.003/fonts/ttf/Vazirmatn-Medium.ttf",
    "licenses/Vazirmatn-OFL.txt": "https://raw.githubusercontent.com/rastikerdar/vazirmatn/v33.003/OFL.txt",
    "licenses/Gradle-Apache-2.0.txt": "https://raw.githubusercontent.com/gradle/gradle/v9.6.0/LICENSE",
    "licenses/Kotlin-Apache-2.0.txt": "https://raw.githubusercontent.com/JetBrains/kotlin/v2.2.10/license/LICENSE.txt",
    "gradle/wrapper/gradle-wrapper.jar": "https://raw.githubusercontent.com/gradle/gradle/v9.6.0/gradle/wrapper/gradle-wrapper.jar",
    "gradlew": "https://raw.githubusercontent.com/gradle/gradle/v9.6.0/gradlew",
    "gradlew.bat": "https://raw.githubusercontent.com/gradle/gradle/v9.6.0/gradlew.bat",
}


def fetch(item):
    relative, url = item
    request = urllib.request.Request(url, headers={"User-Agent": "ADHD-Daily-Timeline-build"})
    with urllib.request.urlopen(request, timeout=60) as response:
        content = response.read()
    if relative.endswith(".ttf") and not content.startswith(b"\x00\x01\x00\x00"):
        raise ValueError(f"Invalid TTF response: {relative}")
    if relative.endswith(".jar") and not content.startswith(b"PK"):
        raise ValueError("Invalid wrapper JAR")
    destination = ROOT / relative
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.exists() and destination.read_bytes() != content:
        raise FileExistsError(f"Refusing to replace changed asset: {destination}")
    destination.write_bytes(content)
    if relative == "gradlew":
        destination.chmod(0o755)
    return relative, {"url": url, "sha256": hashlib.sha256(content).hexdigest(), "bytes": len(content)}


def main():
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
        manifest = dict(pool.map(fetch, ASSETS.items()))
    (ROOT / "licenses" / "upstream-assets.json").write_text(
        json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    for name, details in sorted(manifest.items()):
        print(f"OK {name} ({details['bytes']} bytes)")


if __name__ == "__main__":
    main()
