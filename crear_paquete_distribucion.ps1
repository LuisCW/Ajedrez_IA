# Script para crear el paquete de distribución
# Crea un ZIP con el JAR ejecutable y documentación

Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  Preparando paquete de distribución" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

# Crear directorio temporal
$distDir = "Ajedrez_IA_AWS_v1.0"
Write-Host "Creando directorio: $distDir..." -ForegroundColor Yellow

if (Test-Path $distDir) {
    Remove-Item $distDir -Recurse -Force
}
New-Item -ItemType Directory -Path $distDir | Out-Null

# Copiar archivos
Write-Host "Copiando archivos..." -ForegroundColor Yellow
Copy-Item "target\Ajedrez_IA-1.0-SNAPSHOT.jar" "$distDir\"
Copy-Item "README_DISTRIBUCION.md" "$distDir\README.md"

# Crear script de ejecución para distribución (JAR en la misma carpeta)
$runScript = @"
@echo off
echo ============================================
echo   Ajedrez 3D con IA en AWS Lambda
echo ============================================
echo.
echo Iniciando el juego...
echo.

java -jar Ajedrez_IA-1.0-SNAPSHOT.jar

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo ERROR: No se pudo ejecutar el juego.
    echo Verifica que Java este instalado correctamente.
    pause
)
"@

$runScript | Out-File "$distDir\run_ajedrez.bat" -Encoding ASCII

# Crear archivo de versión
$versionInfo = @"
Ajedrez 3D con IA AWS
Versión: 1.0
Fecha de compilación: $(Get-Date -Format "yyyy-MM-dd HH:mm:ss")
Java Version: 21
Lambda Endpoint: https://7wp3pcksockj7gh7hkxbtxnagi0hybah.lambda-url.us-east-1.on.aws/
"@

$versionInfo | Out-File "$distDir\VERSION.txt" -Encoding UTF8

# Crear ZIP
Write-Host "Creando archivo ZIP..." -ForegroundColor Yellow
$zipName = "Ajedrez_IA_AWS_v1.0.zip"

if (Test-Path $zipName) {
    Remove-Item $zipName -Force
}

Compress-Archive -Path $distDir -DestinationPath $zipName -CompressionLevel Optimal

# Limpiar directorio temporal
Write-Host "Limpiando archivos temporales..." -ForegroundColor Yellow
Remove-Item $distDir -Recurse -Force

# Mostrar información
$zipSize = (Get-Item $zipName).Length / 1MB
Write-Host ""
Write-Host "============================================" -ForegroundColor Green
Write-Host "  ¡Paquete creado exitosamente!" -ForegroundColor Green
Write-Host "============================================" -ForegroundColor Green
Write-Host ""
Write-Host "Archivo: $zipName" -ForegroundColor White
Write-Host "Tamaño: $([math]::Round($zipSize, 2)) MB" -ForegroundColor White
Write-Host ""
Write-Host "Contenido del paquete:" -ForegroundColor Cyan
Write-Host "  - Ajedrez_IA-1.0-SNAPSHOT.jar (ejecutable)" -ForegroundColor White
Write-Host "  - run_ajedrez.bat (script de ejecución)" -ForegroundColor White
Write-Host "  - README.md (documentación)" -ForegroundColor White
Write-Host "  - VERSION.txt (información de versión)" -ForegroundColor White
Write-Host ""
Write-Host "Para distribuir: Envía el archivo ZIP" -ForegroundColor Yellow
Write-Host "Para ejecutar: Descomprime y ejecuta run_ajedrez.bat" -ForegroundColor Yellow
Write-Host ""
