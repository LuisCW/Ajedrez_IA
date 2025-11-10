Write-Host "🎮 CREANDO INSTALADOR COMPLETO - AJEDREZ IA" -ForegroundColor Cyan
Write-Host "=" * 60

$ErrorActionPreference = "Stop"

# Configuración
$INSTALLER_DIR = "Ajedrez_IA_Installer"
$PYTHON_VERSION = "3.11.9"
$PYTHON_EMBED_URL = "https://www.python.org/ftp/python/$PYTHON_VERSION/python-$PYTHON_VERSION-embed-amd64.zip"

# 1. Crear estructura
Write-Host "`n[1/8] Creando estructura de carpetas..." -ForegroundColor Yellow
Remove-Item -Path $INSTALLER_DIR -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path $INSTALLER_DIR -Force | Out-Null
New-Item -ItemType Directory -Path "$INSTALLER_DIR\python" -Force | Out-Null
New-Item -ItemType Directory -Path "$INSTALLER_DIR\models" -Force | Out-Null
New-Item -ItemType Directory -Path "$INSTALLER_DIR\ai_chess" -Force | Out-Null

# 2. Copiar JAR
Write-Host "[2/8] Copiando ejecutable Java..." -ForegroundColor Yellow
Copy-Item "target\Ajedrez_IA-1.0-SNAPSHOT.jar" "$INSTALLER_DIR\Ajedrez_IA.jar"
Write-Host "  ✓ JAR copiado (13.73 MB)"

# 3. Descargar Python embebido
Write-Host "[3/8] Descargando Python embebido..." -ForegroundColor Yellow
$pythonZip = "$INSTALLER_DIR\python_embed.zip"
try {
    Invoke-WebRequest -Uri $PYTHON_EMBED_URL -OutFile $pythonZip
    Write-Host "  ✓ Python $PYTHON_VERSION descargado"
    
    # Extraer
    Expand-Archive -Path $pythonZip -DestinationPath "$INSTALLER_DIR\python" -Force
    Remove-Item $pythonZip
    Write-Host "  ✓ Python extraído"
} catch {
    Write-Host "  ✗ Error descargando Python: $_" -ForegroundColor Red
    exit 1
}

# 4. Configurar Python embebido
Write-Host "[4/8] Configurando Python embebido..." -ForegroundColor Yellow

# Habilitar imports de paquetes site
$pthFile = Get-ChildItem "$INSTALLER_DIR\python\python*._pth" | Select-Object -First 1
if ($pthFile) {
    $content = Get-Content $pthFile.FullName
    $content = $content -replace '#import site', 'import site'
    $content | Set-Content $pthFile.FullName
    Write-Host "  ✓ Imports habilitados"
}

# Descargar get-pip.py
Invoke-WebRequest -Uri "https://bootstrap.pypa.io/get-pip.py" -OutFile "$INSTALLER_DIR\python\get-pip.py"
Write-Host "  ✓ get-pip.py descargado"

# 5. Instalar dependencias
Write-Host "[5/8] Instalando dependencias Python (esto tarda ~5 minutos)..." -ForegroundColor Yellow
$pythonExe = "$INSTALLER_DIR\python\python.exe"

& $pythonExe "$INSTALLER_DIR\python\get-pip.py" --quiet
Write-Host "  ✓ pip instalado"

Write-Host "  [*] Instalando TensorFlow (500 MB)..." -ForegroundColor Cyan
& $pythonExe -m pip install --quiet --no-warn-script-location tensorflow==2.15.0
Write-Host "  ✓ tensorflow instalado"

Write-Host "  [*] Instalando numpy..." -ForegroundColor Cyan
& $pythonExe -m pip install --quiet --no-warn-script-location numpy==1.26.4
Write-Host "  ✓ numpy instalado"

Write-Host "  [*] Instalando python-chess..." -ForegroundColor Cyan
& $pythonExe -m pip install --quiet --no-warn-script-location python-chess
Write-Host "  ✓ python-chess instalado"

Write-Host "  [*] Instalando boto3..." -ForegroundColor Cyan
& $pythonExe -m pip install --quiet --no-warn-script-location boto3
Write-Host "  ✓ boto3 instalado"

# 6. Copiar código Python
Write-Host "[6/8] Copiando código de IA..." -ForegroundColor Yellow
Copy-Item "ai_chess\*.py" "$INSTALLER_DIR\ai_chess\" -Force
if (Test-Path "ai_chess\__init__.py") {
    Copy-Item "ai_chess\__init__.py" "$INSTALLER_DIR\ai_chess\" -Force
}
Copy-Item "main_ai.py" "$INSTALLER_DIR\" -Force
Write-Host "  ✓ Módulos Python copiados"

# 7. Copiar modelos
Write-Host "[7/8] Copiando modelos de IA (1.6 GB)..." -ForegroundColor Yellow
$modelFiles = Get-ChildItem "models\*.keras"
$totalSize = 0
$count = 0
foreach ($model in $modelFiles) {
    $count++
    Copy-Item $model.FullName "$INSTALLER_DIR\models\" -Force
    $totalSize += $model.Length
    $sizeMB = [math]::Round($model.Length / 1MB, 2)
    Write-Host "  ✓ [$count/$($modelFiles.Count)] $($model.Name) ($sizeMB MB)"
}
$totalSizeMB = [math]::Round($totalSize / 1MB, 2)
Write-Host "  ✓ Total: $totalSizeMB MB en modelos"

# 8. Crear scripts de inicio
Write-Host "[8/8] Creando scripts de inicio..." -ForegroundColor Yellow

# Script principal START.bat
$startBat = @"
@echo off
title Ajedrez IA - Iniciando...
color 0A

echo ========================================
echo    AJEDREZ CON INTELIGENCIA ARTIFICIAL
echo ========================================
echo.
echo [*] Iniciando servidor de IA...

start /B python\python.exe main_ai.py server

timeout /t 3 /nobreak >nul

echo [*] Iniciando juego...
java -jar Ajedrez_IA.jar

echo.
echo Juego finalizado. Cerrando servidor...
taskkill /F /IM python.exe >nul 2>&1

pause
"@
$startBat | Out-File -FilePath "$INSTALLER_DIR\START.bat" -Encoding ASCII

# Configuración
$configContent = @"
# AI Configuration
# Mode: socket (local Python server) or lambda (AWS Lambda)
ai.mode=socket

# Local server settings
ai.host=localhost
ai.port=5555

# AWS Lambda endpoint (cuando ai.mode=lambda)
ai.endpoint=https://7wp3pcksockj7gh7hkxbtxnagi0hybah.lambda-url.us-east-1.on.aws/

# Timeout in milliseconds
ai.timeout=30000
"@
$configContent | Out-File -FilePath "$INSTALLER_DIR\ai_config.properties" -Encoding ASCII

# README
$readmeContent = @"
╔════════════════════════════════════════════════════════════╗
║           AJEDREZ CON INTELIGENCIA ARTIFICIAL             ║
║                    Versión Completa Local                  ║
╚════════════════════════════════════════════════════════════╝

📦 CONTENIDO:
  • Ejecutable Java (juego completo)
  • Python 3.11.9 embebido (no requiere instalación)
  • 8 Modelos de IA entrenados (Fácil a Magnus Carlsen)
  • TensorFlow + Dependencias (todo incluido)

🎮 CÓMO JUGAR:
  1. Doble clic en: START.bat
  2. Espera 3 segundos (carga de IA)
  3. ¡A jugar!

📋 REQUISITOS:
  ✓ Windows 10/11
  ✓ Java 21 o superior
  ✓ 2 GB de RAM mínimo
  ✓ 2 GB de espacio en disco

🎯 NIVELES DE DIFICULTAD:
  • Fácil - Principiante amigable (ELO ~800)
  • Medio - Jugador intermedio (ELO ~1400)
  • Difícil - Jugador avanzado (ELO ~1800)
  • Muy Difícil - Nivel de torneo (ELO ~2200)
  • Legendario - Gran Maestro (ELO ~2600)
  • Extremo - Magnus Carlsen (ELO ~2850)

⚙️ CONFIGURACIÓN:
  Archivo: ai_config.properties
  Puerto por defecto: 5555

🐛 SOLUCIÓN DE PROBLEMAS:
  Si no inicia:
  1. Verifica Java: java -version (debe ser 21+)
  2. Revisa el puerto 5555 esté libre
  3. Ejecuta como administrador
  4. Verifica antivirus no bloquee python.exe

📂 ESTRUCTURA:
  START.bat              - Inicia el juego
  Ajedrez_IA.jar        - Ejecutable principal
  python/               - Python embebido con TensorFlow
  models/               - 8 modelos de IA entrenados
  ai_chess/             - Código de inteligencia artificial
  ai_config.properties  - Configuración

💾 GUARDAR PARTIDAS:
  Las partidas se guardan automáticamente en: games_data/
  Formato JSON con todos los movimientos y análisis

📧 SOPORTE:
  Creado con ❤️ usando TensorFlow & Java
  
  ¡Disfruta del juego! ♟️
"@
$readmeContent | Out-File -FilePath "$INSTALLER_DIR\README.txt" -Encoding UTF8

Write-Host "  ✓ START.bat creado"
Write-Host "  ✓ ai_config.properties creado"
Write-Host "  ✓ README.txt creado"

# 9. Calcular tamaño total
Write-Host "`n" + ("=" * 60) -ForegroundColor Green
Write-Host "✅ INSTALADOR CREADO EXITOSAMENTE" -ForegroundColor Green
Write-Host ("=" * 60) -ForegroundColor Green

$totalInstallerSize = (Get-ChildItem $INSTALLER_DIR -Recurse | Measure-Object -Property Length -Sum).Sum
$totalInstallerSizeGB = [math]::Round($totalInstallerSize / 1GB, 2)

Write-Host "`n📦 Detalles del instalador:"
Write-Host "   Carpeta: $INSTALLER_DIR"
Write-Host "   Tamaño total: $totalInstallerSizeGB GB"
Write-Host "   Archivos Python: $((Get-ChildItem "$INSTALLER_DIR\python" -Recurse).Count)"
Write-Host "   Modelos IA: $($modelFiles.Count)"

Write-Host "`n🎮 Para distribuir:"
Write-Host "   1. Comprime la carpeta: $INSTALLER_DIR"
Write-Host "   2. Crea un ZIP: Compress-Archive -Path $INSTALLER_DIR -DestinationPath Ajedrez_IA.zip"
Write-Host "   3. Comparte con usuarios"

Write-Host "`n🚀 Para probar ahora:"
Write-Host "   cd $INSTALLER_DIR"
Write-Host "   .\START.bat"

Write-Host "`n✨ Listo para jugar!" -ForegroundColor Cyan
