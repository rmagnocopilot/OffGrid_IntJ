param(
    [string]$GradleVersion = "9.0.0"
)

$ErrorActionPreference = "Stop"
if (Get-Command gradle -ErrorAction SilentlyContinue) {
    gradle clean test buildPlugin
    exit $LASTEXITCODE
}

Write-Host "Gradle não está instalado. Abra o projeto no IntelliJ e execute a tarefa buildPlugin pela janela Gradle, ou use o GitHub Actions." -ForegroundColor Yellow
exit 1
