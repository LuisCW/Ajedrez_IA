# Script para ejecutar el juego de ajedrez
Write-Host "========================================" -ForegroundColor Cyan
Write-Host " AJEDREZ 3D CON IA - EJECUTANDO" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

# Usar el Maven que viene con NetBeans
$mavenCmd = "C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd"
$env:JAVA_HOME = "C:\Program Files\Apache NetBeans\jdk"

if (Test-Path $mavenCmd) {
    Write-Host "Iniciando servidor de IA..." -ForegroundColor Yellow
    Write-Host "Asegurate de que main_ai.py este corriendo en otra terminal" -ForegroundColor Yellow
    Write-Host ""
    
    & $mavenCmd exec:java -Dexec.mainClass="com.mycompany.ajedrez_ia.Ajedrez_IA"
} else {
    Write-Host ""
    Write-Host "ERROR: No se encuentra Maven en NetBeans" -ForegroundColor Red
    Write-Host "Ruta buscada: $mavenCmd" -ForegroundColor Yellow
    Write-Host ""
    Write-Host "SOLUCION: Ejecuta desde NetBeans IDE:" -ForegroundColor Cyan
    Write-Host "  1. Abre NetBeans" -ForegroundColor White
    Write-Host "  2. Run > Run Project (F6)" -ForegroundColor White
}

Write-Host ""
