#!/usr/bin/env python3
"""Verify distributable Figura runtime JARs and their FSB entry points."""
from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LIBS = {
    "Fabric": ROOT / "fabric" / "build" / "libs",
    "Forge": ROOT / "forge" / "build" / "libs",
    "NeoForge": ROOT / "neoforge" / "build" / "libs",
    "Spigot": ROOT / "spigot" / "build" / "libs",
}
PATTERNS = {
    "Fabric": "*fabric-mc.jar",
    "Forge": "*forge-mc.jar",
    "NeoForge": "*neoforge-mc.jar",
    "Spigot": "*-spigot.jar",
}
EXCLUDED = ("dev-shadow", "sources", "unshaded")
FSB_CLASS = "org/figuramc/figura/backend2/FSB.class"
HANDSHAKE_HANDLER = "org/figuramc/figura/server/packets/handlers/c2s/C2SHandshakeHandler.class"
SERVER_ENTRYPOINT = "org/figuramc/figura/server/FiguraSpigot.class"


def one_runtime_jar(platform: str) -> Path | None:
    directory = LIBS[platform]
    if not directory.exists():
        return None
    candidates = [
        path for path in directory.glob(PATTERNS[platform])
        if not any(marker in path.name.lower() for marker in EXCLUDED)
    ]
    if len(candidates) > 1:
        raise RuntimeError(f"{platform}: expected one runtime JAR, found {[p.name for p in candidates]}")
    return candidates[0] if candidates else None


def verify(platform: str, jar_path: Path) -> None:
    with zipfile.ZipFile(jar_path) as jar:
        broken = jar.testzip()
        if broken:
            raise RuntimeError(f"{platform}: corrupt ZIP member {broken}")
        names = set(jar.namelist())

        if platform == "Fabric":
            metadata = "fabric.mod.json"
            if metadata not in names:
                raise RuntimeError("Fabric: missing fabric.mod.json")
            data = json.loads(jar.read(metadata))
            if data.get("id") != "figura":
                raise RuntimeError(f"Fabric: unexpected mod id {data.get('id')!r}")
            if FSB_CLASS not in names:
                raise RuntimeError("Fabric: packaged JAR is missing the FSB client")
            if HANDSHAKE_HANDLER not in names:
                raise RuntimeError("Fabric: packaged JAR is missing the FSB handshake handler")

        elif platform == "Forge":
            metadata = "META-INF/mods.toml"
            if metadata not in names:
                raise RuntimeError("Forge: missing META-INF/mods.toml")
            text = jar.read(metadata).decode("utf-8", "replace")
            if 'modId = "figura"' not in text and 'modId="figura"' not in text:
                raise RuntimeError("Forge: mods.toml does not declare modId=figura")
            if FSB_CLASS not in names:
                raise RuntimeError("Forge: packaged JAR is missing the FSB client")

        elif platform == "NeoForge":
            metadata = "META-INF/neoforge.mods.toml"
            if metadata not in names:
                raise RuntimeError("NeoForge: missing META-INF/neoforge.mods.toml")
            text = jar.read(metadata).decode("utf-8", "replace")
            if 'modId = "figura"' not in text and 'modId="figura"' not in text:
                raise RuntimeError("NeoForge: neoforge.mods.toml does not declare modId=figura")
            if FSB_CLASS not in names:
                raise RuntimeError("NeoForge: packaged JAR is missing the FSB client")
            if "META-INF/jarjar/metadata.json" in names:
                json.loads(jar.read("META-INF/jarjar/metadata.json"))

        elif platform == "Spigot":
            metadata = "plugin.yml"
            if metadata not in names:
                raise RuntimeError("Spigot: missing plugin.yml")
            text = jar.read(metadata).decode("utf-8", "replace")
            if "org.figuramc.figura.server.FiguraSpigot" not in text:
                raise RuntimeError("Spigot: unexpected plugin entrypoint")
            if HANDSHAKE_HANDLER not in names:
                raise RuntimeError("Spigot: packaged JAR is missing the FSB handshake handler")
            if SERVER_ENTRYPOINT not in names:
                raise RuntimeError("Spigot: packaged JAR is missing FiguraSpigot.class")

    print(f"OK {platform}: {jar_path.name} ({jar_path.stat().st_size} bytes)")


def main() -> int:
    allowed = {"Fabric", "Forge", "NeoForge", "Spigot"}
    required = tuple(sys.argv[1:]) if len(sys.argv) > 1 else ("Fabric", "Forge", "Spigot")
    if not required or any(platform not in allowed for platform in required):
        print(f"Usage: {Path(__file__).name} [Fabric] [Forge] [NeoForge] [Spigot]", file=sys.stderr)
        return 2
    found = {}
    errors = []

    for platform in ("Fabric", "Forge", "NeoForge", "Spigot"):
        try:
            jar_path = one_runtime_jar(platform)
            if jar_path is not None:
                found[platform] = jar_path
        except Exception as exc:
            errors.append(str(exc))

    for platform in required:
        if platform not in found:
            errors.append(f"{platform}: no distributable runtime JAR found under {LIBS[platform]}")

    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1

    for platform, path in found.items():
        try:
            verify(platform, path)
        except Exception as exc:
            errors.append(str(exc))

    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1

    print(f"Verified {len(found)} distributable runtime JAR(s).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
