$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not (Test-Path ".\build.gradle.kts") -or -not (Test-Path ".\src\main\resources\META-INF\plugin.xml")) {
    throw "Execute este script dentro do repositório OffGrid_IntJ."
}

$propertiesPath = ".\gradle.properties"
$properties = Get-Content $propertiesPath -Raw
$properties = [regex]::Replace($properties, '(?m)^pluginVersion=.*$', 'pluginVersion=1.1.0')
$properties = [regex]::Replace($properties, '(?m)^platformVersion=.*$', 'platformVersion=2024.1')
[System.IO.File]::WriteAllText((Resolve-Path $propertiesPath), $properties.TrimEnd() + [Environment]::NewLine, [System.Text.UTF8Encoding]::new($false))

$required = @(
    "build.gradle.kts",
    "gradle.properties",
    "README.md",
    ".github\workflows\check.yml",
    ".github\workflows\publish-plugin.yml",
    "src\main\resources\META-INF\plugin.xml",
    "src\main\resources\prompts\agent-system.txt",
    "src\main\java\com\rmagnocopilot\offgridintj\runtime\LlamaServerManager.java",
    "src\main\java\com\rmagnocopilot\offgridintj\runtime\ResourceMonitor.java",
    "src\main\java\com\rmagnocopilot\offgridintj\runtime\HardwareProfilePlanner.java",
    "src\main\java\com\rmagnocopilot\offgridintj\runtime\RuntimeErrorClassifier.java",
    "src\main\java\com\rmagnocopilot\offgridintj\session\ChatSessionStore.java",
    "src\main\java\com\rmagnocopilot\offgridintj\context\ContextStore.java",
    "src\main\java\com\rmagnocopilot\offgridintj\agent\AgentReviewService.java",
    "src\main\java\com\rmagnocopilot\offgridintj\ui\OffGridPanel.java",
    "src\test\java\com\rmagnocopilot\offgridintj\runtime\HardwareProfilePlannerTest.java",
    "src\test\java\com\rmagnocopilot\offgridintj\runtime\RuntimeErrorClassifierTest.java"
)

$missing = @($required | Where-Object { -not (Test-Path $_) })
if ($missing.Count -gt 0) {
    Write-Host "Arquivos ausentes:" -ForegroundColor Red
    $missing | ForEach-Object { Write-Host "- $_" -ForegroundColor Red }
    throw "A atualização não foi copiada completamente."
}

$build = Get-Content ".\build.gradle.kts" -Raw
if ($build -notmatch 'JavaLanguageVersion\.of\(17\)' -or
    $build -notmatch 'options\.release\.set\(17\)' -or
    $build -notmatch 'sinceBuild\s*=\s*"241"') {
    throw "build.gradle.kts não contém Java 17 e sinceBuild 241."
}

Write-Host ""
Write-Host "OffGrid IntJ atualizado para 1.1.0." -ForegroundColor Green
Write-Host "Compatibilidade: IntelliJ 2024.1 / build 241 e Java 17."
Write-Host "Incluído: modelos no chat, motor isolado, fallback Vulkan/CPU, GPU Layers progressivas, RAM/VRAM Windows, sessões, contexto e revisão visual."
Write-Host "Linux/macOS: a ativação continua segura; recursos avançados de VRAM Windows ficam indisponíveis."
Write-Host ""
Write-Host "Agora execute:"
Write-Host "  python scripts/preflight.py"
Write-Host "  gradle clean test buildPlugin"
