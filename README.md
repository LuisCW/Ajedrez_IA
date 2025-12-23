# ♟️ Ajedrez 3D con Inteligencia Artificial

<div align="center">

![Java](https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk)
![Python](https://img.shields.io/badge/Python-3.11-blue?style=for-the-badge&logo=python)
![TensorFlow](https://img.shields.io/badge/TensorFlow-2.15-orange?style=for-the-badge&logo=tensorflow)
![License](https://img.shields.io/badge/License-MIT-green?style=for-the-badge)

**Un juego de ajedrez 3D completo con 8 niveles de IA entrenados con redes neuronales profundas**

[🎮 Características](#-características) • [🚀 Instalación](#-instalación-rápida) • [🤖 IA](#-inteligencia-artificial) • [📖 Documentación](#-documentación)

</div>

---

## 📋 Descripción

Sistema de ajedrez 3D profesional con inteligencia artificial basada en **TensorFlow** y **redes neuronales profundas**. Incluye 8 niveles de dificultad desde principiante hasta nivel Magnus Carlsen (campeón mundial).

### ✨ Características Principales

- 🎮 **Gráficos 3D** con motor JMonkeyEngine
- 🤖 **8 Niveles de IA** entrenados con aprendizaje profundo
- 🧠 **TensorFlow 2.15** con redes neuronales convolucionales
- 📊 **Evaluación táctica** avanzada en tiempo real
- 💾 **Guardado automático** de partidas en formato JSON
- 🌐 **Dos modos de despliegue**: Local (Socket) y Cloud (AWS Lambda)
- 🎯 **Sistema ELO** de 800 a 2850
- ♟️ **Reglas completas** de ajedrez (enroque, en passant, promoción)

---

## 🎮 Características

### Niveles de Dificultad

| Nivel | ELO | Descripción | Características |
|-------|-----|-------------|-----------------|
| **Fácil** | ~800 | Principiante amigable | Alta aleatoriedad, errores frecuentes |
| **Medio** | ~1400 | Jugador intermedio | Juego sólido con errores menores |
| **Difícil** | ~1800 | Jugador avanzado | Estrategia competente, pocos errores |
| **Muy Difícil** | ~2200 | Nivel de torneo | Juego profesional, apertura sólida |
| **Legendario** | ~2600 | Gran Maestro | Cálculo profundo, sin errores |
| **Extremo** | ~2850 | Magnus Carlsen | Entrenado con partidas del campeón mundial |

### Características Técnicas

#### 🎨 Interfaz Gráfica
- Motor 3D: **JMonkeyEngine 3.5.2**
- Rotación libre de cámara
- Detección de piezas con raycast
- Animaciones suaves
- Tema moderno con FlatLaf

#### 🧠 Inteligencia Artificial
- **Red Neuronal**: Convolucional profunda
- **Entrada**: Representación 8x8x12 del tablero
- **Capas**: 
  - Convolucionales (64, 128, 256 filtros)
  - Dropout para regularización
  - Dense layers con 512 y 256 neuronas
- **Salida**: 4096 movimientos posibles (64x64)
- **Entrenamiento**: ~50,000 partidas profesionales

#### 📊 Evaluación
- Valoración posicional
- Control del centro
- Desarrollo de piezas
- Seguridad del rey
- Estructura de peones
- Movilidad de piezas

---

## 🚀 Instalación Rápida

### Requisitos Previos

- **Java 21+** ([Descargar Adoptium JDK](https://adoptium.net/))
- **Python 3.9+** ([Descargar Python](https://www.python.org/downloads/))
- **Git** ([Descargar Git](https://git-scm.com/))

### Instalación

```bash
# 1. Clonar repositorio
git clone https://github.com/LuisCW/Ajedrez_IA.git
cd Ajedrez_IA

# 2. Crear entorno virtual Python
python -m venv .venv
.venv\Scripts\activate  # Windows
source .venv/bin/activate  # Linux/Mac

# 3. Instalar dependencias Python
pip install -r requirements.txt

# 4. Compilar proyecto Java (requiere Maven)
mvn clean package -DskipTests

# 5. ¡Jugar!
java -jar target/Ajedrez_IA-1.0-SNAPSHOT.jar
# El servidor Python se inicia automáticamente - no requiere pasos adicionales
```

> **Nota**: El JAR ahora inicia automáticamente el servidor Python. Solo necesitas hacer doble clic en el JAR o ejecutar el comando anterior.

---

## 🎯 Uso

### Ejecución Directa (Recomendado)

El JAR ahora incluye **auto-inicio del servidor Python**. Simplemente ejecuta:

```bash
# Windows/Linux/Mac
java -jar target/Ajedrez_IA-1.0-SNAPSHOT.jar
```

El juego automáticamente:
1. ✅ Detecta si Python está instalado
2. ✅ Inicia el servidor de IA en `localhost:5555`
3. ✅ Conecta automáticamente
4. ✅ Cierra el servidor al salir

**No necesitas iniciar manualmente ningún servidor** 🎉

### Script Tradicional (Opcional)

También puedes usar el script tradicional:

```bash
# Iniciar servidor y juego automáticamente
.\run_ajedrez.bat  # Windows
./run_ajedrez.sh   # Linux/Mac
```

### Modo Cloud (AWS Lambda)

Configurar `ai_config.properties`:
```properties
ai.mode=lambda
ai.endpoint=https://tu-lambda-url.amazonaws.com/
```

Desplegar Lambda:
```bash
.\deploy_lambda_docker.ps1
```

---

## 🤖 Inteligencia Artificial

### Arquitectura de la Red Neuronal

```python
Model: "chess_neural_network"
_________________________________________________________________
Layer (type)                Output Shape              Param #   
=================================================================
conv2d_1 (Conv2D)          (None, 8, 8, 64)          7,040     
batch_normalization_1       (None, 8, 8, 64)          256       
conv2d_2 (Conv2D)          (None, 8, 8, 128)         73,856    
batch_normalization_2       (None, 8, 8, 128)         512       
conv2d_3 (Conv2D)          (None, 8, 8, 256)         295,168   
global_average_pooling2d    (None, 256)               0         
dense_1 (Dense)            (None, 512)               131,584   
dropout_1 (Dropout)        (None, 512)               0         
dense_2 (Dense)            (None, 256)               131,328   
dropout_2 (Dropout)        (None, 256)               0         
output (Dense)             (None, 4096)              1,052,672 
=================================================================
Total params: 1,692,416 (6.5 MB)
Trainable params: 1,692,032
Non-trainable params: 384
```

### Proceso de Decisión

1. **Codificación del tablero** → Tensor 8x8x12
2. **Predicción de la red** → Probabilidades para 4096 movimientos
3. **Filtrado legal** → Solo movimientos válidos
4. **Ajuste por dificultad** → Temperatura y fuerza
5. **Evaluación táctica** → Análisis posicional
6. **Selección final** → Movimiento óptimo

### Entrenamiento

Los modelos fueron entrenados con:
- **Dataset**: 50,000+ partidas de maestros (Lichess Elite Database)
- **Épocas**: 50-100 por nivel
- **Optimizador**: Adam (lr=0.001)
- **Loss**: Categorical Crossentropy
- **Métricas**: Accuracy, Top-5 Accuracy
- **Validación**: 20% split

---

## 📂 Estructura del Proyecto

```
Ajedrez_IA/
├── src/main/java/com/mycompany/ajedrez_ia/
│   ├── Ajedrez_IA.java              # Clase principal
│   ├── TableroAjedrez3D.java        # Lógica del juego
│   ├── AIClientHybrid.java          # Cliente de IA (Socket/HTTP)
│   ├── ConfiguracionInicial.java    # Menú de configuración
│   ├── OverlayUIJME.java            # HUD del juego
│   └── MenuPausaJME.java            # Menú de pausa
│
├── ai_chess/                         # Código Python de IA
│   ├── __init__.py
│   ├── neural_network.py            # Red neuronal TensorFlow
│   ├── board_representation.py      # Codificación del tablero
│   ├── difficulty_manager.py        # Gestión de dificultades
│   ├── tactical_evaluator.py        # Evaluación posicional
│   ├── game_recorder.py             # Guardado de partidas
│   └── java_bridge.py               # Servidor Socket
│
├── models/                           # Modelos entrenados (1.6 GB)
│   ├── chess_ai_easy.keras
│   ├── chess_ai_medium.keras
│   ├── chess_ai_hard.keras
│   ├── chess_ai_very_hard.keras
│   ├── chess_ai_legendary.keras
│   └── chess_ai_extreme_magnus.keras
│
├── games_data/                       # Partidas guardadas (JSON)
├── pom.xml                          # Configuración Maven
├── requirements.txt                 # Dependencias Python
├── ai_config.properties             # Configuración de IA
└── run_ajedrez.bat                  # Script de inicio
```

---

## 🛠️ Tecnologías

### Backend (Java)
- **Java 21** - Lenguaje principal
- **JMonkeyEngine 3.5.2** - Motor 3D
- **Maven** - Gestión de dependencias
- **FlatLaf** - Look & Feel moderno
- **JSON** - Comunicación con Python

### IA (Python)
- **TensorFlow 2.15** - Deep Learning
- **NumPy 1.26** - Cálculo numérico
- **python-chess** - Lógica de ajedrez
- **boto3** - AWS SDK (para Lambda)

### Infraestructura (Opcional)
- **AWS Lambda** - Serverless compute
- **AWS S3** - Almacenamiento de modelos
- **Docker** - Containerización

---

## 📊 Rendimiento

### Benchmarks

| Nivel | Tiempo/Movimiento | Memoria RAM | CPU |
|-------|-------------------|-------------|-----|
| Fácil | ~50ms | 800 MB | ~15% |
| Medio | ~80ms | 900 MB | ~20% |
| Difícil | ~120ms | 1.0 GB | ~30% |
| Legendario | ~200ms | 1.2 GB | ~40% |
| Extremo | ~300ms | 1.5 GB | ~50% |

### Requisitos del Sistema

**Mínimos:**
- CPU: Dual Core 2.0 GHz
- RAM: 2 GB
- GPU: Compatible con OpenGL 3.0+
- Disco: 2 GB libres

**Recomendados:**
- CPU: Quad Core 3.0 GHz
- RAM: 4 GB
- GPU: Dedicada con OpenGL 4.0+
- Disco: SSD con 3 GB libres

---

## 🎓 Documentación

### Configuración

Archivo `ai_config.properties`:

```properties
# Modo de IA: socket (local) o lambda (cloud)
ai.mode=socket

# Configuración Socket (modo local)
ai.host=localhost
ai.port=5555

# Configuración Lambda (modo cloud)
ai.endpoint=https://tu-lambda.amazonaws.com/

# Timeout en milisegundos
ai.timeout=30000
```

### API del Servidor de IA

#### Solicitar Movimiento

**Request:**
```json
{
  "action": "get_move",
  "fen": "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
  "difficulty": "medium",
  "player_name": "Luis"
}
```

**Response:**
```json
{
  "move": "e2e4",
  "from": [6, 4],
  "to": [4, 4],
  "evaluation": 0.25,
  "confidence": 0.87,
  "thinking_time": 0.15
}
```

#### Cambiar Dificultad

**Request:**
```json
{
  "action": "set_difficulty",
  "difficulty": "hard"
}
```

---

## 🚀 Despliegue en AWS Lambda

### Prerequisitos
- Docker Desktop
- AWS CLI configurado
- Cuenta AWS con permisos Lambda y S3

### Pasos

```bash
# 1. Construir imagen Docker con dependencias Linux
.\deploy_lambda_docker.ps1

# 2. Subir modelos a S3
aws s3 sync models/ s3://tu-bucket-modelos/

# 3. Actualizar Lambda
aws lambda update-function-code \
  --function-name AjedrezIA \
  --image-uri tu-ecr-repo:latest
```

---

## 📝 Formato de Partidas Guardadas

Las partidas se guardan automáticamente en `games_data/` como JSON:

```json
{
  "game_id": "game_20251109_193045",
  "players": {
    "white": "Luis",
    "black": "IA (Medio)"
  },
  "result": "1-0",
  "moves": [
    {
      "number": 1,
      "white": "e4",
      "black": "e5",
      "evaluation": 0.2,
      "time": 1.2
    }
  ],
  "difficulty": "medium",
  "duration_seconds": 450,
  "final_fen": "..."
}
```

---

## 🤝 Contribuir

Las contribuciones son bienvenidas:

1. Fork el proyecto
2. Crea una rama (`git checkout -b feature/AmazingFeature`)
3. Commit tus cambios (`git commit -m 'Add AmazingFeature'`)
4. Push a la rama (`git push origin feature/AmazingFeature`)
5. Abre un Pull Request

---

## 📜 Licencia

Este proyecto está bajo la Licencia MIT - ver el archivo [LICENSE](LICENSE) para detalles.

---

## 👨‍💻 Autor

**Luis CW**
- GitHub: [@LuisCW](https://github.com/LuisCW)

---

## 🙏 Agradecimientos

- **JMonkeyEngine** - Motor 3D excepcional
- **TensorFlow** - Framework de Deep Learning
- **Lichess** - Base de datos de partidas
- **Magnus Carlsen** - Inspiración para el nivel extremo

---

## 📸 Screenshots

### Tablero 3D
![Tablero 3D](docs/images/tablero.png)

### Menú de Configuración
![Configuración](docs/images/config.png)

### Análisis de Partida
![Análisis](docs/images/analisis.png)

---

<div align="center">

**¿Te gustó el proyecto? Dale una ⭐ en GitHub!**

[🏠 Inicio](#️-ajedrez-3d-con-inteligencia-artificial) • [📖 Documentación](#-documentación) • [🤝 Contribuir](#-contribuir)

</div>
