#!/usr/bin/env bash
# Arranca el escritorio virtual, el servidor de IA y el juego.
set -u
cd /app

RESOLUCION="${RESOLUCION:-1600x900}"

# 1. Pantalla virtual y gestor de ventanas
rm -f /tmp/.X1-lock /tmp/.X11-unix/X1
Xvfb :1 -screen 0 "${RESOLUCION}x24" -nolisten tcp >/dev/null 2>&1 &
for _ in $(seq 1 50); do xdpyinfo >/dev/null 2>&1 && break; sleep 0.2; done
fluxbox >/dev/null 2>&1 &
# fluxbox puede mostrar avisos con xmessage al arrancar: se cierran para que no tapen el juego
( sleep 3; pkill -x xmessage ) >/dev/null 2>&1 &

# 2. Acceso por VNC y por el navegador (noVNC)
if [ -n "${VNC_PASSWORD:-}" ]; then
    x11vnc -storepasswd "$VNC_PASSWORD" /tmp/vncpass >/dev/null
    VNC_AUTH=(-rfbauth /tmp/vncpass)
else
    VNC_AUTH=(-nopw)
fi
x11vnc -display :1 -forever -shared -rfbport 5900 -quiet "${VNC_AUTH[@]}" >/dev/null 2>&1 &
websockify --web /usr/share/novnc 6080 localhost:5900 >/dev/null 2>&1 &

# 3. Servidor de IA (PyTorch). El juego lo arrancaría solo, pero así ya está listo al abrirlo.
mkdir -p logs games_data models
.venv/bin/python main_ai.py server &
for _ in $(seq 1 120); do (echo > /dev/tcp/127.0.0.1/5555) >/dev/null 2>&1 && break; sleep 0.5; done

echo "============================================================"
echo "  Ajedrez 3D con IA listo: abre http://localhost:6080"
echo "============================================================"

# 4. El juego. Si se cierra la ventana, vuelve a abrirse el menú.
while true; do
    # /opt/glx-lwjgl: intermediario de libGL que necesita LWJGL 2 con la Mesa actual
    LD_LIBRARY_PATH="/opt/glx-lwjgl${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}" java ${JAVA_OPTS:-} -jar Ajedrez_IA.jar
    sleep 1
done
