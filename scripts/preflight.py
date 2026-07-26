from __future__ import annotations

import json
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]


def load_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def main() -> None:
    root_manifest = load_json(ROOT / "models" / "manifest.json")
    resource_manifest = load_json(ROOT / "src" / "main" / "resources" / "models" / "manifest.json")
    if root_manifest != resource_manifest:
        raise SystemExit("Os dois manifests de modelos estão diferentes.")

    ids = [model["id"] for model in root_manifest.get("models", [])]
    expected = ["qwen2.5-coder-3b-q4_k_m", "qwen2.5-coder-7b-q4_k_m"]
    if ids != expected:
        raise SystemExit(f"Catálogo inesperado: {ids}")

    if "rmagnocopilot/offgrid/releases/download/models-v1" not in root_manifest.get("releaseBaseUrl", ""):
        raise SystemExit("URL do Release dos modelos não está configurada.")

    ET.parse(ROOT / "src" / "main" / "resources" / "META-INF" / "plugin.xml")
    ET.parse(ROOT / "src" / "main" / "resources" / "META-INF" / "pluginIcon.svg")
    ET.parse(ROOT / "src" / "main" / "resources" / "icons" / "offgridIntj.svg")

    policy = (ROOT / "src" / "main" / "java" / "com" / "rmagnocopilot" / "offgridintj" / "agent" / "PathPolicy.java").read_text(encoding="utf-8")
    for protected in [".git", ".idea", "node_modules", "target", "build", "out", ".gradle"]:
        if f'"{protected}"' not in policy:
            raise SystemExit(f"Pasta protegida ausente: {protected}")

    print("Preflight OK: manifests, plugin.xml, ícones e política de escrita validados.")


if __name__ == "__main__":
    main()
