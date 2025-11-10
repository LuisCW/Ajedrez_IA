#!/usr/bin/env pwsh
# Script rápido para verificar que todo está listo para AWS

Write-Host "🔍 VERIFICACIÓN DE REQUISITOS AWS" -ForegroundColor Cyan
Write-Host "===================================" -ForegroundColor Cyan
Write-Host ""

$allGood = $true

# 1. AWS CLI
Write-Host "[1/6] AWS CLI..." -NoNewline
try {
    $awsVersion = aws --version 2>&1
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      $awsVersion" -ForegroundColor DarkGray
} catch {
    Write-Host " ❌" -ForegroundColor Red
    Write-Host "      Instalar desde: https://aws.amazon.com/cli/" -ForegroundColor Yellow
    $allGood = $false
}

# 2. Credenciales AWS
Write-Host "[2/6] Credenciales AWS..." -NoNewline
try {
    $identity = aws sts get-caller-identity 2>&1 | ConvertFrom-Json
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      Usuario: $($identity.Arn)" -ForegroundColor DarkGray
} catch {
    Write-Host " ❌" -ForegroundColor Red
    Write-Host "      Ejecutar: aws configure" -ForegroundColor Yellow
    $allGood = $false
}

# 3. Python
Write-Host "[3/6] Python..." -NoNewline
try {
    $pythonVersion = python --version 2>&1
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      $pythonVersion" -ForegroundColor DarkGray
} catch {
    Write-Host " ❌" -ForegroundColor Red
    Write-Host "      Instalar desde: https://www.python.org/" -ForegroundColor Yellow
    $allGood = $false
}

# 4. Java
Write-Host "[4/6] Java..." -NoNewline
try {
    $javaVersion = java -version 2>&1 | Select-Object -First 1
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      $javaVersion" -ForegroundColor DarkGray
} catch {
    Write-Host " ❌" -ForegroundColor Red
    Write-Host "      Instalar Java 21 desde: https://jdk.java.net/21/" -ForegroundColor Yellow
    $allGood = $false
}

# 5. Maven
Write-Host "[5/6] Maven..." -NoNewline
try {
    $mvnVersion = mvn --version 2>&1 | Select-Object -First 1
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      $mvnVersion" -ForegroundColor DarkGray
} catch {
    Write-Host " ❌" -ForegroundColor Red
    Write-Host "      Instalar desde: https://maven.apache.org/" -ForegroundColor Yellow
    $allGood = $false
}

# 6. Modelos entrenados
Write-Host "[6/6] Modelos de IA..." -NoNewline
$modelCount = (Get-ChildItem -Path "models" -Filter "*.keras" -ErrorAction SilentlyContinue).Count
if ($modelCount -gt 0) {
    Write-Host " ✅" -ForegroundColor Green
    Write-Host "      $modelCount modelos encontrados" -ForegroundColor DarkGray
} else {
    Write-Host " ⚠️ " -ForegroundColor Yellow
    Write-Host "      No se encontraron modelos en /models" -ForegroundColor Yellow
    Write-Host "      Entrenar con: python main_ai.py" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "===================================" -ForegroundColor Cyan

if ($allGood) {
    Write-Host "✅ TODO LISTO PARA DESPLEGAR" -ForegroundColor Green
    Write-Host ""
    Write-Host "Siguiente paso:" -ForegroundColor Cyan
    Write-Host "  .\deploy_aws_lambda.ps1" -ForegroundColor Yellow
    Write-Host ""
} else {
    Write-Host "❌ FALTAN REQUISITOS" -ForegroundColor Red
    Write-Host ""
    Write-Host "Por favor instala lo que falta y vuelve a ejecutar este script." -ForegroundColor Yellow
    Write-Host ""
}

# Mostrar estructura esperada
Write-Host "📁 Estructura esperada del proyecto:" -ForegroundColor Cyan
Write-Host "   ├── ai_chess/" -ForegroundColor White
Write-Host "   ├── models/ (con archivos .keras)" -ForegroundColor White
Write-Host "   ├── src/main/java/" -ForegroundColor White
Write-Host "   ├── pom.xml" -ForegroundColor White
Write-Host "   ├── lambda_handler.py" -ForegroundColor White
Write-Host "   └── deploy_aws_lambda.ps1" -ForegroundColor White
Write-Host ""

# Verificar estructura básica
$missingDirs = @()
if (-not (Test-Path "ai_chess")) { $missingDirs += "ai_chess/" }
if (-not (Test-Path "models")) { $missingDirs += "models/" }
if (-not (Test-Path "src/main/java")) { $missingDirs += "src/main/java/" }
if (-not (Test-Path "pom.xml")) { $missingDirs += "pom.xml" }

if ($missingDirs.Count -gt 0) {
    Write-Host "⚠️  Faltan directorios/archivos:" -ForegroundColor Yellow
    foreach ($dir in $missingDirs) {
        Write-Host "   - $dir" -ForegroundColor Red
    }
    Write-Host ""
}
