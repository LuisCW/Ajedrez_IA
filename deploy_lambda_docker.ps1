# Script para deployar Lambda con TensorFlow usando Docker
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  Deployment Lambda con TensorFlow" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

# Verificar si Docker está instalado
try {
    docker --version | Out-Null
    Write-Host "✓ Docker detectado" -ForegroundColor Green
} catch {
    Write-Host "❌ Docker no está instalado o no está en PATH" -ForegroundColor Red
    Write-Host "Por favor instala Docker Desktop: https://www.docker.com/products/docker-desktop" -ForegroundColor Yellow
    exit 1
}

# Crear Dockerfile para build de dependencias
Write-Host "Creando Dockerfile para compilar dependencias..." -ForegroundColor Yellow

$dockerfileContent = @"
FROM public.ecr.aws/lambda/python:3.9

# Copiar requirements
COPY lambda_requirements.txt requirements.txt

# Instalar dependencias en /opt/python
RUN pip install -r requirements.txt -t /opt/python/ --no-cache-dir

# Copiar handler
COPY lambda_handler.py /opt/python/
COPY ai_chess/ /opt/python/ai_chess/

# Comprimir todo
RUN cd /opt && zip -r /lambda_package.zip python/
"@

$dockerfileContent | Out-File -FilePath "Dockerfile.lambda" -Encoding UTF8

# Crear lambda_requirements.txt optimizado
Write-Host "Creando lambda_requirements.txt..." -ForegroundColor Yellow
$requirements = @"
tensorflow==2.15.0
numpy==1.24.3
boto3==1.34.34
"@
$requirements | Out-File -FilePath "lambda_requirements.txt" -Encoding UTF8

# Build con Docker
Write-Host ""
Write-Host "Compilando dependencias con Docker (esto tomará varios minutos)..." -ForegroundColor Yellow
docker build -f Dockerfile.lambda -t lambda-builder .

# Extraer el ZIP
Write-Host ""
Write-Host "Extrayendo package compilado..." -ForegroundColor Yellow
docker create --name lambda-temp lambda-builder
docker cp lambda-temp:/lambda_package.zip ./lambda_package.zip
docker rm lambda-temp

$zipSize = (Get-Item lambda_package.zip).Length / 1MB
Write-Host "  Tamaño del package: $([math]::Round($zipSize, 2)) MB" -ForegroundColor Gray

# Actualizar Lambda
Write-Host ""
Write-Host "Actualizando función Lambda..." -ForegroundColor Yellow
aws lambda update-function-code `
    --function-name AjedrezIA `
    --zip-file fileb://lambda_package.zip `
    --region us-east-1

Write-Host ""
Write-Host "Esperando que Lambda se actualice..." -ForegroundColor Yellow
Start-Sleep -Seconds 15

# Probar
Write-Host ""
Write-Host "Probando Lambda..." -ForegroundColor Yellow
try {
    $response = Invoke-RestMethod -Uri "https://7wp3pcksockj7gh7hkxbtxnagi0hybah.lambda-url.us-east-1.on.aws/" `
        -Method Post `
        -Body '{"command":"ping"}' `
        -ContentType "application/json"
    
    Write-Host "✓ Lambda respondió correctamente!" -ForegroundColor Green
    Write-Host "Respuesta: $($response | ConvertTo-Json)" -ForegroundColor Cyan
} catch {
    Write-Host "⚠ Error probando Lambda: $_" -ForegroundColor Yellow
    Write-Host "Revisa los logs con: aws logs tail /aws/lambda/AjedrezIA --follow" -ForegroundColor Gray
}

Write-Host ""
Write-Host "============================================" -ForegroundColor Green
Write-Host "  Deployment completado!" -ForegroundColor Green
Write-Host "============================================" -ForegroundColor Green
Write-Host ""
Write-Host "Ahora puedes ejecutar el juego:" -ForegroundColor White
Write-Host "  java -jar target\Ajedrez_IA-1.0-SNAPSHOT.jar" -ForegroundColor Yellow
Write-Host ""

# Limpiar
Remove-Item Dockerfile.lambda -Force
Write-Host "Archivos de deployment disponibles:" -ForegroundColor Cyan
Write-Host "  - lambda_package.zip ($([math]::Round($zipSize, 2)) MB)" -ForegroundColor Gray
Write-Host "  - lambda_requirements.txt" -ForegroundColor Gray
