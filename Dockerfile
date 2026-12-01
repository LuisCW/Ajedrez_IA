# Ajedrez 3D con IA en un contenedor: el juego Java, el servidor de IA en Python y un
# escritorio virtual que se abre desde el navegador (noVNC) en http://localhost:6080

# ---------- 1. Compilar el juego (Java 21 + Maven) ----------
FROM maven:3.9-eclipse-temurin-21 AS compilacion
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests
# La biblioteca nativa de LWJGL 2 (de 2015) pide la versión de símbolo SUNWprivate_1.1 de
# libjawt, que Java 21 ya no publica en Linux: sin parche, el lienzo 3D no arranca.
# Se quita la versión del símbolo y se marca el requisito como débil; la función sigue existiendo.
# Además se compila un intermediario de libGL que corrige la búsqueda de configuraciones GLX
# que hace LWJGL al crear el Pbuffer del lienzo (ver docker/glx_lwjgl_shim.c).
COPY docker/parchear_lwjgl.py docker/glx_lwjgl_shim.c /tmp/
RUN apt-get update && apt-get install -y --no-install-recommends patchelf python3 gcc libc6-dev \
    && rm -rf /var/lib/apt/lists/* \
    && gcc -shared -fPIC -O2 -o /build/libGL.so.1 /tmp/glx_lwjgl_shim.c -ldl \
    && cd target \
    && jar xf Ajedrez_IA-1.0-SNAPSHOT.jar liblwjgl64.so \
    && patchelf --clear-symbol-version JAWT_GetAWT liblwjgl64.so \
    && python3 /tmp/parchear_lwjgl.py liblwjgl64.so \
    && jar uf Ajedrez_IA-1.0-SNAPSHOT.jar liblwjgl64.so

# ---------- 2. Imagen final ----------
FROM eclipse-temurin:21-jre-noble

ENV DEBIAN_FRONTEND=noninteractive \
    LANG=C.UTF-8 \
    PYTHONUNBUFFERED=1 \
    DISPLAY=:1

# Python, escritorio virtual (Xvfb + fluxbox + x11vnc + noVNC) y OpenGL por software (Mesa)
RUN apt-get update && apt-get install -y --no-install-recommends \
        python3 python3-venv \
        xvfb x11-utils x11-xserver-utils fluxbox x11vnc novnc python3-websockify \
        libgl1 libgl1-mesa-dri libglu1-mesa libxrandr2 libxxf86vm1 libxcursor1 libxi6 \
        libxtst6 libxrender1 libxext6 libasound2t64 fontconfig fonts-dejavu-core procps \
    && rm -rf /var/lib/apt/lists/* \
    && printf '<meta http-equiv="refresh" content="0; url=vnc.html?autoconnect=1&resize=scale&reconnect=1">\n' \
        > /usr/share/novnc/index.html \
    && mkdir -p /root/.fluxbox \
    && printf 'background: flat\nbackground.color: #101418\n' > /root/.fluxbox/overlay

WORKDIR /app

# Dependencias de Python en .venv (el juego busca .venv/bin/python al arrancar)
COPY requirements.txt .
RUN python3 -m venv .venv \
    && .venv/bin/pip install --no-cache-dir torch --index-url https://download.pytorch.org/whl/cpu \
    && .venv/bin/pip install --no-cache-dir -r requirements.txt

# IA, modelo entrenado (r6) y buffer de repetición para el aprendizaje tras cada partida
COPY main_ai.py .
COPY ai_chess ./ai_chess
COPY models/chess_human_base.pt ./models/
COPY data/replay.npz ./data/
COPY --from=compilacion /build/target/Ajedrez_IA-1.0-SNAPSHOT.jar ./Ajedrez_IA.jar
COPY --from=compilacion /build/libGL.so.1 /opt/glx-lwjgl/libGL.so.1
COPY docker/entrypoint.sh /usr/local/bin/entrypoint.sh
RUN chmod +x /usr/local/bin/entrypoint.sh && mkdir -p games_data logs

# Lo aprendido (modelos ajustados, perfiles y partidas) se guarda en volúmenes
VOLUME ["/app/models", "/app/games_data"]

# 6080 = noVNC (navegador), 5900 = VNC (cliente VNC opcional)
EXPOSE 6080 5900

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
