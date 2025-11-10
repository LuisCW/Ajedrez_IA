# Script para limpiar y compilar el proyecto de ajedrez
Write-Host "========================================" -ForegroundColor Cyan
Write-Host " LIMPIEZA Y COMPILACION COMPLETA" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

# Limpiar archivos compilados
Write-Host "Eliminando archivos compilados antiguos..." -ForegroundColor Yellow
if (Test-Path "target") {
    Remove-Item -Recurse -Force "target"
    Write-Host "  ✓ Carpeta target eliminada" -ForegroundColor Green
}

if (Test-Path "build") {
    Remove-Item -Recurse -Force "build"
    Write-Host "  ✓ Carpeta build eliminada" -ForegroundColor Green
}

Write-Host ""
Write-Host "Compilando con Maven de NetBeans..." -ForegroundColor Yellow

# Usar el Maven que viene con NetBeans
$mavenCmd = "C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd"
$env:JAVA_HOME = "C:\Program Files\Apache NetBeans\jdk"

if (Test-Path $mavenCmd) {
    & $mavenCmd clean compile
    
    if ($LASTEXITCODE -eq 0) {
        Write-Host ""
        Write-Host "========================================" -ForegroundColor Green
        Write-Host " ✓ COMPILACION EXITOSA" -ForegroundColor Green
        Write-Host "========================================" -ForegroundColor Green
        Write-Host ""
        Write-Host "Ahora puedes ejecutar el juego desde NetBeans" -ForegroundColor Cyan
    } else {
        Write-Host ""
        Write-Host "========================================" -ForegroundColor Red
        Write-Host " ✗ ERROR EN LA COMPILACION" -ForegroundColor Red
        Write-Host "========================================" -ForegroundColor Red
        Write-Host ""
        Write-Host "Revisa los errores arriba" -ForegroundColor Yellow
    }
} else {
    Write-Host ""
    Write-Host "ERROR: No se encuentra Maven en NetBeans" -ForegroundColor Red
    Write-Host "Ruta buscada: $mavenCmd" -ForegroundColor Yellow
    Write-Host ""
    Write-Host "SOLUCION: Compila desde NetBeans IDE:" -ForegroundColor Cyan
    Write-Host "  1. Abre NetBeans" -ForegroundColor White
    Write-Host "  2. Build > Clean and Build Project" -ForegroundColor White
    Write-Host "  3. Run > Run Project" -ForegroundColor White
}

Write-Host ""
Write-Host "Presiona Enter para continuar..."
Read-Host
