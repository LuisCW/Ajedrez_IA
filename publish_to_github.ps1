# Script para subir el repositorio a GitHub después de autenticarse
Write-Host "╔════════════════════════════════════════════════════════╗" -ForegroundColor Cyan
Write-Host "║  SUBIENDO A GITHUB: Ajedrez_IA                       ║" -ForegroundColor Cyan
Write-Host "╚════════════════════════════════════════════════════════╝`n" -ForegroundColor Cyan

# Recargar PATH
$env:Path = [System.Environment]::GetEnvironmentVariable("Path","Machine") + ";" + [System.Environment]::GetEnvironmentVariable("Path","User")

# Verificar autenticación
Write-Host "[1/5] Verificando autenticación..." -ForegroundColor Yellow
gh auth status
if ($LASTEXITCODE -ne 0) {
    Write-Host "❌ ERROR: No estás autenticado en GitHub" -ForegroundColor Red
    Write-Host "   Ejecuta primero: gh auth login`n" -ForegroundColor White
    exit 1
}
Write-Host "✓ Autenticado correctamente`n" -ForegroundColor Green

# Crear repositorio en GitHub
Write-Host "[2/5] Creando repositorio en GitHub..." -ForegroundColor Yellow
gh repo create Ajedrez_IA `
    --public `
    --source=. `
    --remote=origin `
    --description "♟️ Ajedrez 3D con Inteligencia Artificial usando TensorFlow y JMonkeyEngine. 8 niveles de dificultad desde principiante hasta Magnus Carlsen."

if ($LASTEXITCODE -eq 0) {
    Write-Host "✓ Repositorio creado: https://github.com/LuisCW/Ajedrez_IA`n" -ForegroundColor Green
} else {
    Write-Host "⚠️  El repositorio ya existe o hubo un error" -ForegroundColor Yellow
    Write-Host "   Intentando conectar con repositorio existente...`n" -ForegroundColor White
    
    # Si ya existe, agregar remote
    git remote add origin https://github.com/LuisCW/Ajedrez_IA.git 2>$null
}

# Push al repositorio
Write-Host "[3/5] Subiendo código a GitHub..." -ForegroundColor Yellow
git push -u origin main

if ($LASTEXITCODE -eq 0) {
    Write-Host "✓ Código subido exitosamente`n" -ForegroundColor Green
} else {
    Write-Host "❌ Error al subir código" -ForegroundColor Red
    Write-Host "   Verifica tu conexión o permisos`n" -ForegroundColor White
    exit 1
}

# Crear topics/tags
Write-Host "[4/5] Agregando topics al repositorio..." -ForegroundColor Yellow
gh repo edit --add-topic chess --add-topic artificial-intelligence --add-topic tensorflow --add-topic java --add-topic python --add-topic 3d-game --add-topic jmonkeyengine --add-topic neural-network --add-topic deep-learning

Write-Host "✓ Topics agregados`n" -ForegroundColor Green

# Obtener información del repo
Write-Host "[5/5] Obteniendo información del repositorio..." -ForegroundColor Yellow
$repoInfo = gh repo view --json url,description,topics

Write-Host "`n╔════════════════════════════════════════════════════════╗" -ForegroundColor Green
Write-Host "║  ✅ REPOSITORIO PUBLICADO EXITOSAMENTE                ║" -ForegroundColor Green
Write-Host "╚════════════════════════════════════════════════════════╝`n" -ForegroundColor Green

Write-Host "📦 Repositorio:" -ForegroundColor Cyan
Write-Host "   https://github.com/LuisCW/Ajedrez_IA`n" -ForegroundColor White

Write-Host "📊 Estadísticas:" -ForegroundColor Cyan
$commitCount = (git rev-list --count HEAD)
$fileCount = (git ls-files | Measure-Object).Count
Write-Host "   • Commits: $commitCount" -ForegroundColor White
Write-Host "   • Archivos: $fileCount" -ForegroundColor White

Write-Host "`n🎯 Próximos pasos:" -ForegroundColor Cyan
Write-Host "   1. Verifica el repositorio en tu navegador" -ForegroundColor White
Write-Host "   2. El README.md ya está visible" -ForegroundColor White
Write-Host "   3. Comparte el link con otros`n" -ForegroundColor White

Write-Host "✨ ¡Listo para compartir tu proyecto!" -ForegroundColor Green
