@echo off
echo ========================================
echo   Ajedrez 3D con IA (TensorFlow)
echo ========================================
echo.
echo Iniciando servidor IA Python...
echo.

cd /d "%~dp0"

REM Activar entorno virtual y arrancar servidor en background
start /B cmd /c ".venv\Scripts\activate && python main_ai.py server"

REM Esperar 3 segundos para que el servidor inicie
timeout /t 3 /nobreak > nul

echo.
echo Servidor IA iniciado!
echo Abriendo juego...
echo.

REM Ejecutar el JAR
java -jar target\Ajedrez_IA-1.0-SNAPSHOT.jar

echo.
echo Juego cerrado.
pause
