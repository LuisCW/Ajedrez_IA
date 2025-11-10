#!/usr/bin/env pwsh
# Script para compilar el ejecutable Java con conexión AWS Lambda

param(
    [Parameter(Mandatory=$false)]
    [string]$LambdaUrl = $env:LAMBDA_URL,
    
    [Parameter(Mandatory=$false)]
    [switch]$Clean = $false,
    
    [Parameter(Mandatory=$false)]
    [switch]$SkipTests = $true
)

Write-Host "🎮 BUILD EJECUTABLE AJEDREZ + AWS LAMBDA" -ForegroundColor Cyan
Write-Host "=========================================" -ForegroundColor Cyan
Write-Host ""

# Verificar Maven
Write-Host "📋 Verificando Maven..." -ForegroundColor Yellow
try {
    $mvnVersion = mvn --version 2>&1 | Select-Object -First 1
    Write-Host "✓ Maven instalado: $mvnVersion" -ForegroundColor Green
} catch {
    Write-Host "❌ Maven no encontrado. Instálalo desde: https://maven.apache.org/" -ForegroundColor Red
    exit 1
}

# Verificar Java
Write-Host "📋 Verificando Java..." -ForegroundColor Yellow
try {
    $javaVersion = java -version 2>&1 | Select-Object -First 1
    Write-Host "✓ Java instalado: $javaVersion" -ForegroundColor Green
} catch {
    Write-Host "❌ Java no encontrado." -ForegroundColor Red
    exit 1
}

# Leer URL de Lambda si existe .env.lambda
if (-not $LambdaUrl -and (Test-Path ".env.lambda")) {
    Write-Host "📄 Leyendo configuración de .env.lambda..." -ForegroundColor Yellow
    $envContent = Get-Content ".env.lambda"
    foreach ($line in $envContent) {
        if ($line -match "^LAMBDA_URL=(.+)$") {
            $LambdaUrl = $matches[1]
            Write-Host "✓ URL Lambda detectada: $LambdaUrl" -ForegroundColor Green
            break
        }
    }
}

if (-not $LambdaUrl) {
    Write-Host "⚠️  URL de Lambda no especificada. Usando modo local (127.0.0.1:5555)" -ForegroundColor Yellow
    $LambdaUrl = "http://127.0.0.1:5555"
}

# Crear archivo de configuración para Java
Write-Host ""
Write-Host "⚙️  Creando configuración AWS..." -ForegroundColor Yellow

$configDir = "src\main\resources"
if (-not (Test-Path $configDir)) {
    New-Item -ItemType Directory -Path $configDir -Force | Out-Null
}

$configContent = @"
# Configuración de conexión con IA
ai.endpoint=$LambdaUrl
ai.mode=lambda
ai.timeout=30000
ai.retry.attempts=3
ai.retry.delay=1000
"@

$configContent | Out-File -FilePath "$configDir\ai_config.properties" -Encoding utf8
Write-Host "✓ Configuración creada en $configDir\ai_config.properties" -ForegroundColor Green

# Limpiar si se solicitó
if ($Clean) {
    Write-Host ""
    Write-Host "🧹 Limpiando build anterior..." -ForegroundColor Yellow
    mvn clean | Out-Null
    Write-Host "✓ Limpieza completada" -ForegroundColor Green
}

# Compilar
Write-Host ""
Write-Host "🔨 Compilando proyecto..." -ForegroundColor Cyan
Write-Host "===========================" -ForegroundColor Cyan

$mvnArgs = @("package")
if ($SkipTests) {
    $mvnArgs += "-DskipTests"
}

Write-Host "Ejecutando: mvn $($mvnArgs -join ' ')" -ForegroundColor Yellow
Write-Host ""

& mvn $mvnArgs

if ($LASTEXITCODE -eq 0) {
    Write-Host ""
    Write-Host "✅ COMPILACIÓN EXITOSA" -ForegroundColor Green
    Write-Host "======================" -ForegroundColor Green
    Write-Host ""
    
    # Buscar el JAR generado
    $jarFile = Get-ChildItem -Path "target" -Filter "*.jar" | 
                Where-Object { $_.Name -notlike "*-original*" } | 
                Select-Object -First 1
    
    if ($jarFile) {
        $jarSize = [math]::Round($jarFile.Length / 1MB, 2)
        Write-Host "📦 Ejecutable generado:" -ForegroundColor Cyan
        Write-Host "   Archivo: $($jarFile.Name)" -ForegroundColor White
        Write-Host "   Tamaño: $jarSize MB" -ForegroundColor White
        Write-Host "   Ruta: $($jarFile.FullName)" -ForegroundColor White
        Write-Host ""
        Write-Host "🚀 Para ejecutar:" -ForegroundColor Cyan
        Write-Host "   java -jar $($jarFile.FullName)" -ForegroundColor Yellow
        Write-Host ""
        Write-Host "   O usa:" -ForegroundColor Cyan
        Write-Host "   .\run.bat" -ForegroundColor Yellow
        Write-Host ""
        
        # Actualizar script run.bat
        $runBatContent = @"
@echo off
echo Ejecutando Ajedrez IA con AWS Lambda...
echo.
java -jar "$($jarFile.FullName)"
pause
"@
        $runBatContent | Out-File -FilePath "run_aws.bat" -Encoding ascii
        Write-Host "✓ Script run_aws.bat actualizado" -ForegroundColor Green
        Write-Host ""
        
        # Crear versión distribuible
        Write-Host "📦 Creando paquete distribuible..." -ForegroundColor Yellow
        $distDir = "dist"
        if (Test-Path $distDir) {
            Remove-Item -Recurse -Force $distDir
        }
        New-Item -ItemType Directory -Path $distDir | Out-Null
        
        Copy-Item -Path $jarFile.FullName -Destination "$distDir\$($jarFile.Name)"
        Copy-Item -Path "run_aws.bat" -Destination "$distDir\RUN.bat"
        
        @"
# Ajedrez IA - Versión AWS Lambda

## Requisitos
- Java 21 o superior
- Conexión a Internet (para usar la IA en AWS)

## Ejecución
1. Doble clic en RUN.bat
2. O ejecutar: java -jar $($jarFile.Name)

## Configuración
La IA se conecta automáticamente a:
$LambdaUrl

## Dificultades disponibles
- Fácil
- Medio
- Difícil
- Muy Difícil
- Extremo
- Legendario
- Magnus (Gran Maestro)

## Soporte
Para problemas, verifica:
1. Conexión a Internet
2. Firewall no bloquea AWS
3. Java está actualizado

¡Disfruta del juego!
"@ | Out-File -FilePath "$distDir\README.txt" -Encoding utf8
        
        # Comprimir
        $zipName = "Ajedrez_IA_AWS_v1.0.zip"
        if (Test-Path $zipName) {
            Remove-Item $zipName
        }
        Compress-Archive -Path "$distDir\*" -DestinationPath $zipName
        
        Write-Host "✓ Paquete distribuible creado: $zipName" -ForegroundColor Green
        Remove-Item -Recurse -Force $distDir
        
    } else {
        Write-Host "⚠️  No se encontró el archivo JAR" -ForegroundColor Yellow
    }
    
} else {
    Write-Host ""
    Write-Host "❌ ERROR EN LA COMPILACIÓN" -ForegroundColor Red
    Write-Host "===========================" -ForegroundColor Red
    Write-Host ""
    Write-Host "Revisa los errores arriba y:" -ForegroundColor Yellow
    Write-Host "1. Verifica que todas las dependencias estén en pom.xml" -ForegroundColor White
    Write-Host "2. Asegúrate de tener Java 21" -ForegroundColor White
    Write-Host "3. Ejecuta: mvn clean compile" -ForegroundColor White
    Write-Host ""
    exit 1
}

Write-Host ""
Write-Host "🌐 Conexión configurada a:" -ForegroundColor Cyan
Write-Host "   $LambdaUrl" -ForegroundColor Yellow
Write-Host ""
Write-Host "💡 Tip: La primera invocación puede tardar ~3-5 segundos (cold start)" -ForegroundColor Magenta
Write-Host ""
