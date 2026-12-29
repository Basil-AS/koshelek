#!/usr/bin/env python3
"""Generate a deterministic CycloneDX 1.5 SBOM from Gradle lockfile and license report."""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import sys
from typing import Any


def parse_version_properties(lockfile_path: Path) -> str:
    candidates = [
        lockfile_path.resolve().parent.parent / "version.properties",
        Path("version.properties"),
    ]
    for path in candidates:
        if not path.is_file():
            continue
        for raw_line in path.read_text(encoding="utf-8").splitlines():
            line = raw_line.strip()
            if line.startswith("versionName="):
                value = line.split("=", 1)[1].strip()
                if value:
                    return value
    return "0.0.0"


def parse_lockfile(lockfile_path: Path, configuration: str) -> list[tuple[str, str, str]]:
    components: set[tuple[str, str, str]] = set()
    for raw_line in lockfile_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or line.startswith("empty="):
            continue
        if "=" not in line:
            continue
        coordinate, raw_configs = line.split("=", 1)
        configs = {item.strip() for item in raw_configs.split(",") if item.strip()}
        if configuration not in configs:
            continue
        parts = coordinate.split(":")
        if len(parts) != 3 or not all(parts):
            raise SystemExit(f"Invalid lockfile coordinate: {coordinate}")
        components.add((parts[0], parts[1], parts[2]))
    if not components:
        raise SystemExit(f"No dependencies found for configuration '{configuration}' in {lockfile_path}")
    return sorted(components)


def load_license_index(licenses_path: Path | None) -> dict[tuple[str, str], dict[str, Any]]:
    if licenses_path is None:
        return {}
    payload = json.loads(licenses_path.read_text(encoding="utf-8"))
    index: dict[tuple[str, str], dict[str, Any]] = {}
    for entry in payload.get("dependencies", []):
        name = entry.get("moduleName")
        version = entry.get("moduleVersion")
        if isinstance(name, str) and isinstance(version, str):
            index[(name, version)] = entry
    return index


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build_sbom(
    *,
    lockfile_path: Path,
    configuration: str,
    licenses_path: Path | None = None,
    apk_path: Path | None = None,
    app_version: str | None = None,
) -> dict[str, Any]:
    resolved_version = app_version or parse_version_properties(lockfile_path)
    dependencies = parse_lockfile(lockfile_path, configuration)
    license_index = load_license_index(licenses_path)

    app_component: dict[str, Any] = {
        "type": "application",
        "group": "app.koshelek",
        "name": "koshelek",
        "version": resolved_version,
    }
    if apk_path is not None:
        app_component["hashes"] = [
            {
                "alg": "SHA-256",
                "content": sha256_file(apk_path),
            }
        ]

    components: list[dict[str, Any]] = []
    for group, name, version in dependencies:
        component: dict[str, Any] = {
            "type": "library",
            "group": group,
            "name": name,
            "version": version,
            "purl": f"pkg:maven/{group}/{name}@{version}",
        }
        license_entry = license_index.get((f"{group}:{name}", version))
        if license_entry:
            license_ids = sorted(
                {
                    item["moduleLicense"].strip()
                    for item in license_entry.get("moduleLicenses", [])
                    if isinstance(item, dict)
                    and isinstance(item.get("moduleLicense"), str)
                    and item["moduleLicense"].strip()
                }
            )
            if license_ids:
                component["licenses"] = [{"license": {"id": spdx_id}} for spdx_id in license_ids]

            urls = sorted(
                {
                    url.strip()
                    for url in license_entry.get("moduleUrls", [])
                    if isinstance(url, str) and url.strip()
                }
            )
            if urls:
                component["externalReferences"] = [{"type": "website", "url": url} for url in urls]

        components.append(component)

    return {
        "bomFormat": "CycloneDX",
        "specVersion": "1.5",
        "version": 1,
        "metadata": {
            "component": app_component,
        },
        "components": components,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lockfile", required=True, type=Path, help="Path to Gradle lockfile")
    parser.add_argument("--licenses", type=Path, help="Optional jk1 license report JSON")
    parser.add_argument("--apk", type=Path, help="Optional APK path to include SHA-256 hash")
    parser.add_argument("--version", dest="app_version", help="Application version override")
    parser.add_argument(
        "--configuration",
        default="releaseRuntimeClasspath",
        help="Gradle configuration name to include (default: releaseRuntimeClasspath)",
    )
    parser.add_argument("--output", required=True, type=Path, help="Output CycloneDX JSON path")
    args = parser.parse_args(argv)

    sbom = build_sbom(
        lockfile_path=args.lockfile,
        configuration=args.configuration,
        licenses_path=args.licenses,
        apk_path=args.apk,
        app_version=args.app_version,
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(sbom, indent=2, ensure_ascii=False, sort_keys=False) + "\n",
        encoding="utf-8",
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
