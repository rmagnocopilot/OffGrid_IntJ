from __future__ import annotations

import json
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]


def load_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def require_text(path: Path, expected: list[str]) -> None:
    text = path.read_text(encoding="utf-8")
    for item in expected:
        if item not in text:
            raise SystemExit(f"Configuração obrigatória ausente em {path.name}: {item}")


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

    gradle_properties = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    if not re.search(r"(?m)^pluginVersion=1\.1\.0$", gradle_properties):
        raise SystemExit("pluginVersion deve ser 1.1.0 nesta atualização.")
    if not re.search(r"(?m)^platformVersion=2024\.1$", gradle_properties):
        raise SystemExit("platformVersion deve ser 2024.1 para validar contra o build 241.")

    require_text(
        ROOT / "build.gradle.kts",
        [
            "JavaLanguageVersion.of(17)",
            "options.release.set(17)",
            'sinceBuild = "241"',
            'testRuntimeOnly("org.junit.platform:junit-platform-launcher")',
            'testRuntimeOnly("junit:junit:4.13.2")',
        ],
    )

    for workflow in [
        ROOT / ".github" / "workflows" / "check.yml",
        ROOT / ".github" / "workflows" / "publish-plugin.yml",
    ]:
        require_text(workflow, ['java-version: "17"'])

    required_sources = [
        "runtime/ResourceMonitor.java",
        "runtime/HardwareProfilePlanner.java",
        "runtime/LlamaServerManager.java",
        "session/ChatSessionStore.java",
        "context/ContextStore.java",
        "agent/AgentReviewService.java",
    ]
    java_root = ROOT / "src" / "main" / "java" / "com" / "rmagnocopilot" / "offgridintj"
    for relative in required_sources:
        if not (java_root / relative).is_file():
            raise SystemExit(f"Fonte obrigatória ausente: {relative}")

    # IntelliJ Platform 241 usa a assinatura:
    # showChooseDialog(Project, message, title, Icon, String[], initialValue).
    manage_models = (java_root / "model" / "ManageModelsAction.java").read_text(encoding="utf-8")
    panel_source = (java_root / "ui" / "OffGridPanel.java").read_text(encoding="utf-8")
    if '"OffGrid IntJ — Modelos", Messages.getQuestionIcon(),' not in manage_models:
        raise SystemExit("ManageModelsAction usa ordem incompatível no showChooseDialog para o build 241.")
    if panel_source.count("Messages.getQuestionIcon(), labels, labels[0]") < 2:
        raise SystemExit("OffGridPanel usa ordem incompatível no showChooseDialog para o build 241.")

    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    for text in ["WINDOWS", "IntelliJ IDEA 2024.1", "Java 17", "VRAM", "Linux/macOS"]:
        if text not in readme:
            raise SystemExit(f"README sem destaque obrigatório: {text}")

    print(
        "Preflight OK: OffGrid IntJ 1.1.0, build 241, Java 17, motor isolado, "
        "RAM/VRAM Windows, sessões, contexto e revisão visual validados."
    )


if __name__ == "__main__":
    main()
