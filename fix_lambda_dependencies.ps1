# Script para arreglar Lambda con dependencias Python
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "  Arreglando AWS Lambda con dependencias" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host ""

# Crear directorio temporal
$tempDir = "lambda_package"
if (Test-Path $tempDir) {
    Remove-Item $tempDir -Recurse -Force
}
New-Item -ItemType Directory -Path $tempDir | Out-Null

Write-Host "Instalando dependencias Python..." -ForegroundColor Yellow
pip install --target $tempDir `
    numpy==1.24.3 `
    boto3 `
    -q

Write-Host "Copiando lambda_handler.py..." -ForegroundColor Yellow
Copy-Item "lambda_handler.py" "$tempDir\"

Write-Host "Creando ZIP del deployment package..." -ForegroundColor Yellow
$zipFile = "lambda_deployment.zip"
if (Test-Path $zipFile) {
    Remove-Item $zipFile -Force
}

# Crear ZIP desde el directorio lambda_package
Push-Location $tempDir
Compress-Archive -Path * -DestinationPath "..\$zipFile" -CompressionLevel Optimal
Pop-Location

Write-Host "Actualizando función Lambda..." -ForegroundColor Yellow
aws lambda update-function-code `
    --function-name AjedrezIA `
    --zip-file "fileb://$zipFile" `
    --region us-east-1

Write-Host ""
Write-Host "Esperando que Lambda se actualice..." -ForegroundColor Yellow
Start-Sleep -Seconds 5

Write-Host ""
Write-Host "Probando Lambda..." -ForegroundColor Yellow
$testPayload = '{"command":"ping"}'
$testPayload | Out-File -FilePath "test_payload.json" -Encoding UTF8 -NoNewline

aws lambda invoke `
    --function-name AjedrezIA `
    --payload file://test_payload.json `
    lambda_response.json `
    --region us-east-1

Write-Host ""
Write-Host "Respuesta de Lambda:" -ForegroundColor Cyan
Get-Content lambda_response.json

# Limpiar
Write-Host ""
Write-Host "Limpiando archivos temporales..." -ForegroundColor Yellow
Remove-Item $tempDir -Recurse -Force
Remove-Item test_payload.json -Force
Remove-Item lambda_response.json -Force

Write-Host ""
Write-Host "============================================" -ForegroundColor Green
Write-Host "  Lambda actualizado exitosamente!" -ForegroundColor Green
Write-Host "============================================" -ForegroundColor Green
Write-Host ""
Write-Host "Ahora puedes ejecutar el juego con Lambda:" -ForegroundColor White
Write-Host "  java -jar target\Ajedrez_IA-1.0-SNAPSHOT.jar" -ForegroundColor Yellow
Write-Host ""
