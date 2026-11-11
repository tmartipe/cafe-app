<#
.SYNOPSIS
  Inicializa el monorepo cafe-app, importa los specs de app-spec con su historial y lo conecta a GitHub.
  Se ejecuta UNA sola vez, desde la raíz de cafe-app (SCRUM-12).

.PARAMETER GitHubUrl
  URL del repo vacío creado en GitHub, por ejemplo https://github.com/<usuario>/cafe-app.git
  Si se omite, se hace todo menos el push.

.EXAMPLE
  .\scripts\bootstrap-repo.ps1 -GitHubUrl https://github.com/tomas/cafe-app.git
#>
param(
  [string]$GitHubUrl = "",
  [string]$SpecsRepo = (Join-Path $PSScriptRoot "..\..\app-spec")
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if (Test-Path .git) { throw "cafe-app ya es un repo de git. Este script es solo para la primera vez." }
if (-not (Test-Path (Join-Path $SpecsRepo ".git"))) { throw "No encuentro el repo de specs en $SpecsRepo" }
if (git -C $SpecsRepo status --porcelain) { throw "app-spec tiene cambios sin commitear. Commitealos antes de seguir." }

# 1. Repo nuevo con los esqueletos
git init -b main
git add -A
# gradlew necesita permiso de ejecución para el CI en Linux (Windows no lo guarda solo).
git update-index --chmod=+x backend/gradlew mobile/gradlew
git commit -m "SCRUM-8: esqueletos de backend, mobile, BFF y admin web"

# 2. Specs con historial completo en specs/
$specsBranch = (git -C $SpecsRepo rev-parse --abbrev-ref HEAD).Trim()
git subtree add --prefix=specs $SpecsRepo $specsBranch -m "SCRUM-12: importar specs desde app-spec con su historial"

# 3. El entorno local ahora vive en la raíz del monorepo: sacar los duplicados de specs/
$duplicados = @("specs/docker-compose.yml", "specs/.env.example", "specs/infra", "specs/.gitattributes", "specs/.gitignore") |
  Where-Object { Test-Path $_ }
if ($duplicados) {
  git rm -r --quiet @duplicados
  git commit -m "SCRUM-12: el docker-compose y la config de git pasan a la raíz del monorepo"
}

# 4. GitHub
if ($GitHubUrl) {
  git remote add origin $GitHubUrl
  git push -u origin main
  Write-Host "Listo. Ahora protegé main en GitHub: Settings > Branches > requerir PR y checks del CI."
} else {
  Write-Host "Repo inicializado sin remoto. Para subirlo: git remote add origin <url>; git push -u origin main"
}
