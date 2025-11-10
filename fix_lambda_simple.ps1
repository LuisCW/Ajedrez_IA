# Script mejorado para Lambda con entorno virtual
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  Arreglando AWS Lambda (usando .venv)" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

# Crear directorio temporal
$tempDir = "lambda_package"
if (Test-Path $tempDir) {
    Remove-Item $tempDir -Recurse -Force
}
New-Item -ItemType Directory -Path $tempDir | Out-Null

Write-Host "Copiando dependencias desde .venv..." -ForegroundColor Yellow

# Copiar paquetes necesarios desde site-packages
$sitePackages = ".venv\Lib\site-packages"

# Lista de paquetes a copiar
$packages = @(
    "numpy",
    "numpy.libs",
    "numpy-*dist-info",
    "boto3",
    "boto3-*dist-info",
    "botocore",
    "botocore-*dist-info",
    "jmespath",
    "jmespath-*dist-info",
    "urllib3",
    "urllib3-*dist-info",
    "s3transfer",
    "s3transfer-*dist-info",
    "dateutil",
    "python_dateutil-*dist-info",
    "six.py",
    "six-*dist-info"
)

foreach ($package in $packages) {
    $source = Join-Path $sitePackages $package
    if (Test-Path $source) {
        Write-Host "  Copiando $package..." -ForegroundColor Gray
        Copy-Item $source $tempDir -Recurse -Force
    }
}

Write-Host "Copiando lambda_handler.py..." -ForegroundColor Yellow
Copy-Item "lambda_handler.py" "$tempDir\"

Write-Host "Creando ZIP del deployment package..." -ForegroundColor Yellow
$zipFile = "lambda_deployment.zip"
if (Test-Path $zipFile) {
    Remove-Item $zipFile -Force
}

Push-Location $tempDir
Compress-Archive -Path * -DestinationPath "..\$zipFile" -CompressionLevel Optimal
Pop-Location

$zipSize = (Get-Item $zipFile).Length / 1MB
Write-Host "  Tamaño del ZIP: $([math]::Round($zipSize, 2)) MB" -ForegroundColor Gray

Write-Host ""
Write-Host "Actualizando función Lambda..." -ForegroundColor Yellow
aws lambda update-function-code `
    --function-name AjedrezIA `
    --zip-file "fileb://$zipFile" `
    --region us-east-1 | Out-Null

Write-Host "Esperando que Lambda se actualice..." -ForegroundColor Yellow
Start-Sleep -Seconds 10

Write-Host ""
Write-Host "Probando Lambda con ping..." -ForegroundColor Yellow
$response = Invoke-RestMethod -Uri "https://7wp3pcksockj7gh7hkxbtxnagi0hybah.lambda-url.us-east-1.on.aws/" `
    -Method Post `
    -Body '{"command":"ping"}' `
    -ContentType "application/json"

Write-Host "Respuesta: $($response | ConvertTo-Json)" -ForegroundColor Cyan

# Limpiar
Write-Host ""
Write-Host "Limpiando archivos temporales..." -ForegroundColor Yellow
Remove-Item $tempDir -Recurse -Force

Write-Host ""
Write-Host "============================================" -ForegroundColor Green
Write-Host "  Lambda actualizado!" -ForegroundColor Green
Write-Host "============================================" -ForegroundColor Green
Write-Host ""
