@echo off
echo ========================================
echo   Ajedrez 3D con IA (PyTorch)
echo ========================================
echo.
echo Iniciando servidor IA Python...
echo.

cd /d "%~dp0"

REM Activar entorno virtual y arrancar servidor en background
start /B cmd /c ".venv\Scripts\python.exe main_ai.py server > nul 2>&1"

REM Esperar a que el servidor cargue PyTorch y el modelo
timeout /t 8 /nobreak > nul

echo.
echo Servidor IA iniciado!
echo Abriendo juego...
echo.

REM Ejecutar el JAR
java -jar target\Ajedrez_IA-1.0-SNAPSHOT.jar

echo.
echo Juego cerrado.
pause
