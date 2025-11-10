#!/usr/bin/env pwsh
# Script para instalar Maven automáticamente

Write-Host "📦 INSTALACIÓN AUTOMÁTICA DE MAVEN" -ForegroundColor Cyan
Write-Host "===================================`n" -ForegroundColor Cyan

# Configuración
$mavenVersion = "3.9.9"
$mavenUrl = "https://archive.apache.org/dist/maven/maven-3/$mavenVersion/binaries/apache-maven-$mavenVersion-bin.zip"
$installDir = "$env:USERPROFILE\apache-maven-$mavenVersion"
$zipFile = "$env:TEMP\apache-maven.zip"

# 1. Descargar Maven
Write-Host "1️⃣ Descargando Maven $mavenVersion..." -ForegroundColor Yellow
try {
    Invoke-WebRequest -Uri $mavenUrl -OutFile $zipFile -UseBasicParsing
    Write-Host "   ✅ Descargado" -ForegroundColor Green
} catch {
    Write-Host "   ❌ Error descargando: $_" -ForegroundColor Red
    exit 1
}

# 2. Extraer
Write-Host "`n2️⃣ Extrayendo Maven..." -ForegroundColor Yellow
try {
    Expand-Archive -Path $zipFile -DestinationPath $env:USERPROFILE -Force
    Write-Host "   ✅ Extraído en: $installDir" -ForegroundColor Green
} catch {
    Write-Host "   ❌ Error extrayendo: $_" -ForegroundColor Red
    exit 1
}

# 3. Configurar variables de entorno
Write-Host "`n3️⃣ Configurando variables de entorno..." -ForegroundColor Yellow

# MAVEN_HOME
[System.Environment]::SetEnvironmentVariable("MAVEN_HOME", $installDir, "User")
Write-Host "   ✅ MAVEN_HOME = $installDir" -ForegroundColor Green

# PATH
$currentPath = [System.Environment]::GetEnvironmentVariable("Path", "User")
$mavenBin = "$installDir\bin"

if ($currentPath -notlike "*$mavenBin*") {
    $newPath = "$currentPath;$mavenBin"
    [System.Environment]::SetEnvironmentVariable("Path", $newPath, "User")
    Write-Host "   ✅ Agregado al PATH" -ForegroundColor Green
} else {
    Write-Host "   ⚠️  Ya está en el PATH" -ForegroundColor Yellow
}

# Actualizar PATH en la sesión actual
$env:MAVEN_HOME = $installDir
$env:Path = "$env:Path;$mavenBin"

# 4. Verificar instalación
Write-Host "`n4️⃣ Verificando instalación..." -ForegroundColor Yellow
Start-Sleep -Seconds 2

try {
    $mvnVersion = & "$mavenBin\mvn.cmd" --version 2>&1 | Select-Object -First 1
    Write-Host "   ✅ $mvnVersion" -ForegroundColor Green
} catch {
    Write-Host "   ⚠️  Maven instalado pero requiere reiniciar PowerShell" -ForegroundColor Yellow
}

# 5. Limpiar
Remove-Item $zipFile -Force
Write-Host "`n✅ MAVEN INSTALADO CORRECTAMENTE`n" -ForegroundColor Green

Write-Host "📋 Información:" -ForegroundColor Cyan
Write-Host "   Ubicación: $installDir" -ForegroundColor White
Write-Host "   Versión: $mavenVersion" -ForegroundColor White
Write-Host "`n🔄 IMPORTANTE: " -ForegroundColor Yellow -NoNewline
Write-Host "Cierra y abre una nueva terminal PowerShell para usar Maven`n" -ForegroundColor White

Write-Host "Luego verifica con: " -NoNewline
Write-Host "mvn --version" -ForegroundColor Green
Write-Host ""
