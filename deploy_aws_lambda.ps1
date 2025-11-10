#!/usr/bin/env pwsh
# Script para desplegar IA de Ajedrez en AWS Lambda + S3
# PowerShell versión

param(
    [Parameter(Mandatory=$false)]
    [string]$BucketName = "ajedrez-ia-models-$(Get-Random -Minimum 1000 -Maximum 9999)",
    
    [Parameter(Mandatory=$false)]
    [string]$FunctionName = "AjedrezIA",
    
    [Parameter(Mandatory=$false)]
    [string]$Region = "us-east-1",
    
    [Parameter(Mandatory=$false)]
    [string]$Runtime = "python3.11"
)

Write-Host "🚀 DESPLIEGUE DE IA DE AJEDREZ EN AWS LAMBDA" -ForegroundColor Cyan
Write-Host "=============================================" -ForegroundColor Cyan
Write-Host ""

# Verificar AWS CLI
Write-Host "📋 Verificando AWS CLI..." -ForegroundColor Yellow
try {
    $awsVersion = aws --version 2>&1
    Write-Host "✓ AWS CLI instalado: $awsVersion" -ForegroundColor Green
} catch {
    Write-Host "❌ AWS CLI no encontrado. Instálalo desde: https://aws.amazon.com/cli/" -ForegroundColor Red
    exit 1
}

# Verificar credenciales AWS
Write-Host "🔑 Verificando credenciales AWS..." -ForegroundColor Yellow
try {
    $identity = aws sts get-caller-identity 2>&1 | ConvertFrom-Json
    Write-Host "✓ Autenticado como: $($identity.Arn)" -ForegroundColor Green
} catch {
    Write-Host "❌ No hay credenciales AWS configuradas." -ForegroundColor Red
    Write-Host "   Ejecuta: aws configure" -ForegroundColor Yellow
    exit 1
}

Write-Host ""
Write-Host "📦 PASO 1: Crear bucket S3 para modelos" -ForegroundColor Cyan
Write-Host "=========================================" -ForegroundColor Cyan

# Crear bucket S3
$bucketExists = aws s3 ls "s3://$BucketName" 2>&1
if ($LASTEXITCODE -eq 0) {
    Write-Host "✓ Bucket ya existe: $BucketName" -ForegroundColor Green
} else {
    Write-Host "Creando bucket: $BucketName en $Region..." -ForegroundColor Yellow
    if ($Region -eq "us-east-1") {
        aws s3 mb "s3://$BucketName"
    } else {
        aws s3 mb "s3://$BucketName" --region $Region
    }
    Write-Host "✓ Bucket creado" -ForegroundColor Green
}

# Subir modelos a S3
Write-Host ""
Write-Host "📤 Subiendo modelos entrenados a S3..." -ForegroundColor Yellow

$modelFiles = Get-ChildItem -Path "models" -Filter "*.keras"
$totalFiles = $modelFiles.Count
$current = 0

foreach ($model in $modelFiles) {
    $current++
    $percentage = [math]::Round(($current / $totalFiles) * 100)
    Write-Host "[$percentage%] Subiendo $($model.Name)..." -ForegroundColor Yellow
    
    aws s3 cp "$($model.FullName)" "s3://$BucketName/models/$($model.Name)" --no-progress
    
    if ($LASTEXITCODE -eq 0) {
        Write-Host "  ✓ $($model.Name) subido" -ForegroundColor Green
    } else {
        Write-Host "  ❌ Error subiendo $($model.Name)" -ForegroundColor Red
    }
}

Write-Host ""
Write-Host "📦 PASO 2: Empaquetar código Lambda" -ForegroundColor Cyan
Write-Host "====================================" -ForegroundColor Cyan

# Crear directorio temporal
$tempDir = "lambda_package_temp"
if (Test-Path $tempDir) {
    Remove-Item -Recurse -Force $tempDir
}
New-Item -ItemType Directory -Path $tempDir | Out-Null

Write-Host "Copiando código fuente..." -ForegroundColor Yellow

# Copiar archivos necesarios
Copy-Item -Path "lambda_handler.py" -Destination $tempDir
Copy-Item -Path "ai_chess" -Destination "$tempDir\ai_chess" -Recurse

# Crear archivo requirements mínimo (TensorFlow irá en Lambda Layer)
@"
numpy==1.24.3
boto3==1.34.0
"@ | Out-File -FilePath "$tempDir\requirements.txt" -Encoding utf8

Write-Host "✓ Código copiado" -ForegroundColor Green

# Empaquetar
Write-Host "Creando ZIP..." -ForegroundColor Yellow
$zipFile = "lambda_function.zip"
if (Test-Path $zipFile) {
    Remove-Item $zipFile
}

# Comprimir
Push-Location $tempDir
Compress-Archive -Path * -DestinationPath "..\$zipFile"
Pop-Location

Write-Host "✓ Paquete creado: $zipFile" -ForegroundColor Green

# Limpiar
Remove-Item -Recurse -Force $tempDir

Write-Host ""
Write-Host "🔧 PASO 3: Crear rol IAM para Lambda" -ForegroundColor Cyan
Write-Host "=====================================" -ForegroundColor Cyan

$roleName = "AjedrezIA-Lambda-Role"
$roleArn = ""

# Verificar si el rol ya existe
try {
    $existingRole = aws iam get-role --role-name $roleName 2>&1 | ConvertFrom-Json
    $roleArn = $existingRole.Role.Arn
    Write-Host "✓ Rol ya existe: $roleArn" -ForegroundColor Green
} catch {
    Write-Host "Creando rol IAM..." -ForegroundColor Yellow
    
    # Crear política de confianza
    $trustPolicy = @"
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": {
        "Service": "lambda.amazonaws.com"
      },
      "Action": "sts:AssumeRole"
    }
  ]
}
"@
    $trustPolicy | Out-File -FilePath "trust-policy.json" -Encoding utf8
    
    aws iam create-role --role-name $roleName --assume-role-policy-document file://trust-policy.json | Out-Null
    
    # Adjuntar políticas
    aws iam attach-role-policy --role-name $roleName --policy-arn "arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole"
    aws iam attach-role-policy --role-name $roleName --policy-arn "arn:aws:iam::aws:policy/AmazonS3ReadOnlyAccess"
    
    # Esperar a que el rol se propague
    Write-Host "Esperando propagación del rol (10 segundos)..." -ForegroundColor Yellow
    Start-Sleep -Seconds 10
    
    $role = aws iam get-role --role-name $roleName | ConvertFrom-Json
    $roleArn = $role.Role.Arn
    
    Remove-Item "trust-policy.json"
    Write-Host "✓ Rol creado: $roleArn" -ForegroundColor Green
}

Write-Host ""
Write-Host "🚀 PASO 4: Crear función Lambda" -ForegroundColor Cyan
Write-Host "================================" -ForegroundColor Cyan

# Verificar si la función ya existe
$functionExists = aws lambda get-function --function-name $FunctionName 2>&1
if ($LASTEXITCODE -eq 0) {
    Write-Host "Función ya existe. Actualizando código..." -ForegroundColor Yellow
    
    aws lambda update-function-code `
        --function-name $FunctionName `
        --zip-file "fileb://$zipFile" | Out-Null
    
    Write-Host "✓ Función actualizada" -ForegroundColor Green
} else {
    Write-Host "Creando nueva función Lambda..." -ForegroundColor Yellow
    
    aws lambda create-function `
        --function-name $FunctionName `
        --runtime $Runtime `
        --role $roleArn `
        --handler lambda_handler.lambda_handler `
        --zip-file "fileb://$zipFile" `
        --timeout 300 `
        --memory-size 3008 `
        --environment "Variables={MODELS_BUCKET=$BucketName}" | Out-Null
    
    Write-Host "✓ Función creada" -ForegroundColor Green
}

Write-Host ""
Write-Host "🌐 PASO 5: Configurar API Gateway" -ForegroundColor Cyan
Write-Host "==================================" -ForegroundColor Cyan

# Añadir permisos para invocación pública
try {
    aws lambda add-permission `
        --function-name $FunctionName `
        --statement-id "AllowPublicInvoke" `
        --action "lambda:InvokeFunctionUrl" `
        --principal "*" 2>&1 | Out-Null
} catch {
    Write-Host "⚠ Permiso ya existe o no se pudo agregar" -ForegroundColor Yellow
}

# Crear Function URL
Write-Host "Creando Function URL..." -ForegroundColor Yellow
try {
    $functionUrl = aws lambda create-function-url-config `
        --function-name $FunctionName `
        --auth-type NONE `
        --cors "AllowOrigins=*,AllowMethods=POST,AllowHeaders=*" | ConvertFrom-Json
    
    Write-Host "✓ URL creada: $($functionUrl.FunctionUrl)" -ForegroundColor Green
} catch {
    $functionUrlConfig = aws lambda get-function-url-config --function-name $FunctionName | ConvertFrom-Json
    Write-Host "✓ URL ya existe: $($functionUrlConfig.FunctionUrl)" -ForegroundColor Green
}

Write-Host ""
Write-Host "✅ DESPLIEGUE COMPLETADO" -ForegroundColor Green
Write-Host "========================" -ForegroundColor Green
Write-Host ""
Write-Host "📋 Información del despliegue:" -ForegroundColor Cyan
Write-Host "   • Bucket S3: $BucketName" -ForegroundColor White
Write-Host "   • Función Lambda: $FunctionName" -ForegroundColor White
Write-Host "   • Región: $Region" -ForegroundColor White
Write-Host "   • Modelos subidos: $totalFiles" -ForegroundColor White
Write-Host ""
Write-Host "🔗 Endpoint API:" -ForegroundColor Cyan
try {
    $urlConfig = aws lambda get-function-url-config --function-name $FunctionName | ConvertFrom-Json
    Write-Host "   $($urlConfig.FunctionUrl)" -ForegroundColor Yellow
    
    # Guardar en archivo
    @"
# Endpoint de la IA de Ajedrez
LAMBDA_URL=$($urlConfig.FunctionUrl)
BUCKET_NAME=$BucketName
FUNCTION_NAME=$FunctionName
REGION=$Region
"@ | Out-File -FilePath ".env.lambda" -Encoding utf8
    
    Write-Host ""
    Write-Host "✓ Configuración guardada en .env.lambda" -ForegroundColor Green
} catch {
    Write-Host "   No se pudo obtener la URL" -ForegroundColor Red
}

Write-Host ""
Write-Host "🧪 Probar con:" -ForegroundColor Cyan
Write-Host '   Invoke-RestMethod -Method Post -Uri "$env:LAMBDA_URL" -Body ''{"command":"ping"}'' -ContentType "application/json"' -ForegroundColor Yellow
Write-Host ""
Write-Host "💰 Costos estimados: ~$5-10/mes (depende del uso)" -ForegroundColor Magenta
Write-Host ""
