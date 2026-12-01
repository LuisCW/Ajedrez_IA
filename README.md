# ♟️ Ajedrez 3D con una IA que juega como un humano

<div align="center">

![Java](https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk)
![Python](https://img.shields.io/badge/Python-3.10+-blue?style=for-the-badge&logo=python)
![PyTorch](https://img.shields.io/badge/PyTorch-2.x-red?style=for-the-badge&logo=pytorch)
![Docker](https://img.shields.io/badge/Docker-listo-2496ED?style=for-the-badge&logo=docker)
![License](https://img.shields.io/badge/Licencia-MIT-green?style=for-the-badge)

**Juego de ajedrez 3D (Java) con una red neuronal en PyTorch, entrenada con partidas reales de Lichess, que imita a jugadores de distintos niveles de Elo y aprende de cada partida contra ti.**

📄 [Artículo del proyecto (PDF)](docs/Articulo_Ajedrez_IA.pdf) · 🐳 [Ejecutar con Docker](#-ejecutar-con-docker-recomendado) · 🔁 [Reproducir los resultados](#-reproducir-los-resultados-del-artículo)

</div>

---

## Contenido

- [Qué hace](#-qué-hace)
- [Resultados](#-resultados)
- [Ejecutar con Docker (recomendado)](#-ejecutar-con-docker-recomendado)
- [Ejecutar sin Docker](#-ejecutar-sin-docker)
- [Cómo funciona la IA](#-cómo-funciona-la-ia)
- [Reproducir los resultados del artículo](#-reproducir-los-resultados-del-artículo)
- [Estructura del proyecto](#-estructura-del-proyecto)
- [Protocolo del servidor de IA](#-protocolo-del-servidor-de-ia)
- [Tecnologías](#-tecnologías)
- [Autores](#-autores)

---

## 🎯 Qué hace

Los motores de ajedrez clásicos juegan para ganar, y "bajarles el nivel" con jugadas al azar produce errores que ningún humano cometería. Este proyecto entrena **una sola red** que recibe la posición **y el Elo que debe imitar**: pedirle "juega como un 900" o "como un 2000" produce las jugadas, y los errores, típicos de ese nivel.

- **Juego 3D** en Java (JMonkeyEngine): reglas completas (enroque, al paso, promoción, tablas), reloj, historial de jugadas y piezas modeladas en 3D.
- **IA en Python con PyTorch**: red residual condicionada por Elo, entrenada con más de 30 millones de posiciones de Lichess en una GPU gratuita de Google Colab. PyTorch se usa para la red, el entrenamiento, la evaluación y para elegir cada jugada durante la partida.
- **Estima tu nivel** a partir de tus jugadas y lo guarda en tu perfil.
- **Aprende tras cada partida**: tus jugadas, etiquetadas con tu Elo estimado, afinan la red sin olvidar lo aprendido de Lichess; el nivel *Personalizado* aprende además tu estilo.
- **PostgreSQL** (opcional) guarda partidas, jugadas, la evolución de tu Elo y cada ajuste de la red.

### Niveles

| Nivel | Imita a un jugador de | Cómo elige la jugada |
|---|---|---|
| **Fácil** | ~800 Elo | Muestrea la política de un principiante, con sus errores |
| **Medio** | ~1200 Elo | Jugador de club ocasional |
| **Difícil** | ~1600 Elo | Jugador de club sólido, algo menos de aleatoriedad |
| **Muy difícil** | ~2000 Elo | Jugador fuerte, poca aleatoriedad |
| **Legendario** | ~2300 Elo | Comprueba sus 5 mejores candidatas con la cabeza de valor |
| **Extremo** | ~2500 Elo | Mira además la mejor respuesta del rival; casi determinista |
| **Personalizado** | tú | Tu "vector de estilo", entrenado solo con tus partidas |

> Una red de imitación de este tamaño juega de forma creíble hasta ~1900–2000 Elo. *Legendario* y *Extremo* son claramente más fuertes que el resto, pero no llegan al nivel de un Gran Maestro.

---

## 📊 Resultados

La métrica es el **acierto top-1**: el porcentaje de posiciones en las que la jugada más probable de la red coincide con la que hizo el humano. Como referencia, los modelos Maia (McIlroy-Young et al., 2020) rondan el 50 %.

| Modelo | Red | Datos de entrenamiento | Validación independiente (2013) | Validación del mes (2024) |
|---|---|---|---|---|
| Prueba de humo (CPU) | 96×6 | 660 mil posiciones, 120 pasos | 11,4 % | — |
| Solo CPU (4 h) | 96×6 | 866 mil posiciones | 27,7 % | — |
| r1 | 96×6 | Lichess 2024-01 | 46,3 % | 45,7 % |
| r2 | 96×6 | 2024-01 (sigue r1) | 47,5 % | 46,7 % |
| r3 | 96×6 | 2024-01 (sigue r2) | 48,2 % | 47,0 % |
| r4 | 96×6 | 2024-02 (sigue r3) | 47,7 % | 47,3 % |
| r5 | 128×8 | 2024-02 | 47,1 % | 47,3 % |
| **r6** | **128×8** | **2024-02 + 2024-03 (sigue r5)** | **48,3 %** | **48,7 %** |

El modelo **r6** (2,76 M de parámetros) es el que trae el juego en `models/chess_human_base.pt`. Responde en 12–214 ms por jugada en una CPU portátil, según el nivel. Detalles, figuras y discusión en el [artículo](docs/Articulo_Ajedrez_IA.pdf).

---

## 🐳 Ejecutar con Docker (recomendado)

No hace falta instalar Java, Python ni PostgreSQL: el contenedor trae el juego, la IA con el modelo r6 y una base de datos, y **se juega desde el navegador**.

**Requisitos:** [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows/Mac; en Windows necesita WSL 2) o Docker Engine con Compose (Linux). Unos 3 GB libres.

```bash
git clone https://github.com/LuisCW/Ajedrez_IA.git
cd Ajedrez_IA
docker compose up --build
```

Cuando aparezca `Ajedrez 3D con IA listo: abre http://localhost:6080`, abre **<http://localhost:6080>** en el navegador. Verás el menú del juego: elige nivel, color y tiempo, y pulsa **Jugar**.

- La primera vez tarda unos 10 minutos en construir la imagen (descarga PyTorch y compila el juego). Las siguientes arranca en segundos.
- Lo que la IA aprende de tus partidas, tus perfiles y la base de datos se guardan en volúmenes de Docker: sobreviven a `docker compose down`.
- Si cierras la ventana del juego, el menú se vuelve a abrir solo.

| Acción | Comando |
|---|---|
| Arrancar en segundo plano | `docker compose up -d` |
| Ver los registros | `docker compose logs -f ajedrez` |
| Detener | `docker compose down` |
| Borrar también lo aprendido y la base de datos | `docker compose down -v` |
| Estadísticas de la IA y de los jugadores | `docker compose exec ajedrez .venv/bin/python main_ai.py stats` |

**Opciones** (variables de entorno o un archivo `.env` junto a `docker-compose.yml`):

| Variable | Por defecto | Para qué |
|---|---|---|
| `RESOLUCION` | `1600x900` | Tamaño del escritorio virtual |
| `VNC_PASSWORD` | *(vacía)* | Contraseña para noVNC/VNC. Los puertos solo escuchan en `127.0.0.1` |
| `POSTGRES_PASSWORD` | `ajedrez` | Contraseña de la base de datos interna (no se expone fuera de Docker) |
| `JAVA_OPTS` | `-Dajedrez.msaa=0 -Dajedrez.fps=30 -Dajedrez.audio=false` | Opciones del juego (antialiasing, tope de imágenes por segundo, audio) |

> **Rendimiento.** Dentro de Docker no hay tarjeta gráfica: el 3D se dibuja por software (Mesa). Es suficiente para jugar al ajedrez, pero se ve más fluido ejecutándolo sin Docker. También puedes conectarte con cualquier cliente VNC a `localhost:5900`.

---

## 💻 Ejecutar sin Docker

**Requisitos:** Java 21+, Maven y Python 3.10+.

```bash
git clone https://github.com/LuisCW/Ajedrez_IA.git
cd Ajedrez_IA

# IA (Python)
python -m venv .venv
.venv\Scripts\activate                 # Windows   (Linux/Mac: source .venv/bin/activate)
pip install torch --index-url https://download.pytorch.org/whl/cpu
pip install -r requirements.txt

# Para ejecutar la IA
python main_ai.py server

# Juego (Java)
mvn clean package -DskipTests
java -jar target/Ajedrez_IA-1.0-SNAPSHOT.jar
```

**PostgreSQL (opcional).** Sin base de datos todo funciona igual y las partidas se guardan en `games_data/`. Para activarla:

```bash
copy .env.example .env          # Linux/Mac: cp .env.example .env   — y pon tus contraseñas
python main_ai.py db setup      # crea el usuario, las bases ajedrez_ia y ajedrez_ia_test y las tablas
python main_ai.py db migrate    # importa lo que ya hubiera en games_data/
```

**Pruebas:** `python -m pytest tests` (las de base de datos se saltan si no hay PostgreSQL configurado).

---

## 🧠 Cómo funciona la IA

La red neuronal está implementada en **PyTorch** (`ai_chess/model.py`), igual que el entrenamiento (`train.py`), la elección de jugadas (`engine.py`) y el aprendizaje tras cada partida (`online_learner.py`). El juego Java no ejecuta la red: le pide cada jugada al servidor de IA en Python por un socket local.

```
posición: 20 planos de 8×8 ──► convolución 3×3 ──► 8 bloques residuales ──┬──► política: 64×64 = 4096 jugadas
(vista desde quien mueve)                           (128 canales)          ├──► coronación: 4 piezas
                                                         ▲                 └──► resultado: derrota / tablas / victoria
Elo propio ──┐                                           │
             ├──► embeddings (2×32) + MLP ──► c ──► FiLM: (1+γ)·h + β en cada bloque
Elo rival ───┘
```

- **Entrada.** 12 planos de piezas, 4 de enroque, 1 de captura al paso, 2 de la última jugada y 1 constante. Si mueven las negras el tablero se refleja, así la red siempre "juega hacia arriba".
- **Condicionamiento por Elo (FiLM).** 18 cubos de 100 puntos (<800 … ≥2400) para quien mueve y para el rival, más un índice para el jugador personalizado. Su vector modula cada bloque residual por canal; FiLM empieza en cero, así que al inicio la red es una ResNet normal.
- **Datos.** Partidas de [Lichess](https://database.lichess.org) puntuadas, blitz/rápidas/clásicas, sin bots y sin jugadas con menos de 30 s en el reloj; 600 000 posiciones por cubo de Elo para que los niveles escasos no queden ahogados por los intermedios.
- **Entrenamiento.** Entropía cruzada de política + 0,5 × resultado + 0,25 × coronación; AdamW, lotes de 1024, calentamiento y coseno, precisión mixta; guarda el progreso cada 10 minutos y se reanuda a mitad de un fragmento.
- **Jugar.** Se enmascaran las jugadas ilegales y se muestrea con la temperatura del nivel; Legendario y Extremo comprueban sus candidatas con la cabeza de resultado.
- **Aprendizaje tras cada partida** (en segundo plano):
  1. Guarda la partida y **estima tu Elo** (qué cubo explica mejor tus jugadas, acumulando evidencia entre partidas).
  2. **Ajuste general:** pocos pasos con tasa baja mezclando 16 de tus jugadas con 48 posiciones de Lichess (`data/replay.npz`) por lote. Si el acierto sobre Lichess cae más de 2 puntos, el cambio se descarta.
  3. **Ajuste personalizado:** entrena solo tu vector de estilo, con el resto de la red congelada.

  El modelo base nunca se sobrescribe: lo aprendido va a `models/chess_human_online.pt` y `models/custom_players.pt`. Para volver al estado original basta con borrar esos dos archivos.

---

## 🔁 Reproducir los resultados del artículo

Los pasos, en orden, con el entorno de [Ejecutar sin Docker](#-ejecutar-sin-docker) y PostgreSQL configurado:

**1. Base de datos y catálogo de Lichess** (validación independiente: enero de 2013)

```bash
python main_ai.py db setup
python main_ai.py db import-lichess --input https://database.lichess.org/standard/lichess_db_standard_rated_2013-01.pgn.zst
```

Cada partida queda asignada para siempre a entrenamiento o validación (1 de cada 50 a validación), así ningún modelo se evalúa con partidas que vio.

**2. Fragmentos de entrenamiento y validación**

```bash
python main_ai.py db export --out data/shards_db
```

**3. Fase en CPU** (resultados parciales: 11,4 % → 27,7 %)

```bash
python main_ai.py train --shards data/shards_db --out models/chess_human_lichess.pt --batch-size 256 --max-minutes 240
```

**4. Rondas r1–r6 en GPU.** Abre [`notebooks/ajedrez_ia_rondas.ipynb`](notebooks/ajedrez_ia_rondas.ipynb) en [Google Colab](https://colab.research.google.com) con GPU T4 y ejecuta las celdas en orden. El notebook clona este repositorio, prepara cada mes de Lichess y entrena las seis rondas con la configuración de la tabla de resultados, descargando cada modelo al terminar. (Una sesión gratuita dura ~3 h: el notebook explica cómo seguir en otra sesión.)

**5. Evaluar y registrar cada modelo**

```bash
# Copia el modelo de la ronda como modelo base y evalúalo sobre la validación de 2013
copy modelo_r6.pt models\chess_human_base.pt            # Linux/Mac: cp
python main_ai.py evaluate --shards data/shards_db       # acierto top-1 por cubo de Elo
python main_ai.py db import-run --model models/chess_human_base.pt
python main_ai.py db stats                               # compara todos los entrenamientos
```

> `evaluate` usa el modelo activo del juego: si ya jugaste partidas con ese modelo base, evalúa la versión afinada (`models/chess_human_online.pt`); bórrala para medir solo el modelo base. El número exacto de posiciones de validación puede variar ligeramente porque `db export` incluye también las jugadas de las partidas locales guardadas en la base de datos.

También se puede entrenar con un solo mes de Lichess sin base de datos:

```bash
python main_ai.py prepare-data --input https://database.lichess.org/standard/lichess_db_standard_rated_2024-01.pgn.zst
python main_ai.py train --epochs 2
python main_ai.py replay
python main_ai.py evaluate
```

---

## 📁 Estructura del proyecto

| Ruta | Contenido |
|---|---|
| `src/main/java/…/ajedrez_ia/` | Juego 3D: tablero y reglas (`TableroAjedrez3D`), piezas (`PiezasFactory`), menú, interfaz y cliente de la IA |
| `ai_chess/encoding.py` | Posición ↔ tensores, jugada ↔ índice, cubos de Elo |
| `ai_chess/model.py` | Red neuronal (ResNet + FiLM) |
| `ai_chess/lichess_data.py` | PGN de Lichess → fragmentos de entrenamiento |
| `ai_chess/lichess_catalog.py`, `db.py`, `db_cli.py`, `schema.sql` | Catálogo de Lichess y registro en PostgreSQL |
| `ai_chess/train.py`, `dataset.py` | Entrenamiento y evaluación |
| `ai_chess/engine.py` | Niveles y elección de jugada |
| `ai_chess/elo_estimator.py`, `online_learner.py` | Estimación del Elo del jugador y aprendizaje tras cada partida |
| `ai_chess/server.py` | Servidor de IA para el juego |
| `main_ai.py` | Línea de órdenes (`server`, `train`, `evaluate`, `db …`) |
| `models/chess_human_base.pt` | Modelo r6 entrenado |
| `data/replay.npz` | 200 000 posiciones de Lichess para no olvidar al aprender |
| `notebooks/` | Colab: rondas del artículo y entrenamiento general con Google Drive |
| `tests/` | Pruebas de la IA, del protocolo y de la base de datos |
| `docs/` | Artículo (Word y PDF) |
| `Dockerfile`, `docker-compose.yml`, `docker/` | Contenedor con juego, IA, escritorio en el navegador y PostgreSQL |

---

## 🔌 Protocolo del servidor de IA

Socket TCP en `localhost:5555`, un JSON por línea. Coordenadas del juego: fila 0 = fila 8 del tablero, columna 0 = columna `a`.

```json
{"command": "get_move",
 "board_state": "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
 "legal_moves": [{"from": [1, 4], "to": [3, 4]}],
 "difficulty": "medium"}
```

```json
{"status": "ok", "move": {"from": [1, 4], "to": [3, 4]}, "promotion": null, "uci": "e7e5",
 "evaluation": -0.05, "confidence": 0.31, "difficulty": "Medio"}
```

Otros comandos: `ping`, `start_game`, `record_move`, `end_game`, `change_difficulty`, `evaluate_position`, `shutdown`. El registro del servidor está en `logs/ai_server.log`.

---

## 🧰 Tecnologías

| Parte | Tecnología |
|---|---|
| Red neuronal, entrenamiento e inferencia | **PyTorch 2** (CPU en el PC; GPU T4 en Google Colab, con precisión mixta) |
| Reglas, jugadas legales y lectura de PGN | python-chess, NumPy, zstandard (archivos `.pgn.zst` de Lichess) |
| Juego 3D | Java 21, JMonkeyEngine 3.5.2, Swing + FlatLaf, Maven |
| Datos | PostgreSQL 16 con psycopg 3 (opcional) |
| Despliegue | Docker y Docker Compose (Xvfb + noVNC para jugar desde el navegador) |

> **Nota.** Las primeras versiones del proyecto usaban TensorFlow, con un modelo sin entrenar por nivel. Se reemplazó por completo por PyTorch y una sola red condicionada por Elo; el código de TensorFlow ya no forma parte del proyecto (solo queda en el historial de git).

---

## 👥 Autores

**Luis Gabriel Peraza Muñoz** ([@LuisCW](https://github.com/LuisCW)), **Santiago Casas Moreno** y **Sergio Carrillo Cabrera** — Universidad Nacional de Colombia.

## 🙏 Agradecimientos

- [Lichess](https://lichess.org) por su base de datos abierta de partidas.
- [Maia Chess](https://maiachess.com), cuya idea de imitar a humanos por nivel de Elo inspira este modelo.
- [JMonkeyEngine](https://jmonkeyengine.org).

## 📜 Licencia

MIT — ver [LICENSE](LICENSE).
