"""
Sistema de gestión de dificultades con múltiples modelos
Maneja diferentes niveles pre-entrenados y personalización
"""

import os
import numpy as np
from .neural_network import ChessNeuralNetwork

class DifficultyManager:
    """
    Gestiona múltiples modelos de IA con diferentes niveles de dificultad
    """
    
    # Configuración de niveles
    DIFFICULTY_CONFIGS = {
        'easy': {
            'name': 'Fácil',
            'temperature': 1.5,  # Mayor aleatoriedad
            'strength': 0.0,
            'model_name': 'chess_ai_easy.keras',
            'description': 'Principiante amigable'
        },
        'medium': {
            'name': 'Medio',
            'temperature': 1.0,
            'strength': 0.3,
            'model_name': 'chess_ai_medium.keras',
            'description': 'Jugador intermedio'
        },
        'hard': {
            'name': 'Difícil',
            'temperature': 0.7,
            'strength': 0.5,
            'model_name': 'chess_ai_hard.keras',
            'description': 'Jugador avanzado'
        },
        'very_hard': {
            'name': 'Muy Difícil',
            'temperature': 0.3,
            'strength': 0.7,
            'model_name': 'chess_ai_very_hard.keras',
            'description': 'Nivel de torneo'
        },
        'legendary': {
            'name': 'Legendario',
            'temperature': 0.1,
            'strength': 0.85,
            'model_name': 'chess_ai_legendary.keras',
            'description': 'Gran Maestro'
        },
        'extreme': {
            'name': 'Extremo (Magnus Carlsen)',
            'temperature': 0.05,
            'strength': 0.95,
            'model_name': 'chess_ai_extreme_magnus.keras',
            'description': 'Entrenado con partidas de Magnus Carlsen'
        },
        'custom': {
            'name': 'Personalizado',
            'temperature': 0.5,
            'strength': 0.6,
            'model_name': 'chess_ai_custom_player.keras',
            'description': 'Aprende de tu estilo'
        }
    }
    
    def __init__(self, models_directory='models'):
        """
        Inicializa el gestor de dificultades
        
        Args:
            models_directory: Directorio donde están los modelos
        """
        self.models_directory = models_directory
        self.loaded_models = {}
        self.current_difficulty = 'medium'
        self.current_model = None
        
        # Crear directorio si no existe
        os.makedirs(models_directory, exist_ok=True)
    
    def load_difficulty(self, difficulty):
        """
        Carga el modelo de una dificultad específica
        
        Args:
            difficulty: Identificador de dificultad ('easy', 'medium', etc.)
            
        Returns:
            True si se cargó exitosamente
        """
        if difficulty not in self.DIFFICULTY_CONFIGS:
            print(f"Dificultad desconocida: {difficulty}, usando 'medium'")
            difficulty = 'medium'
        
        config = self.DIFFICULTY_CONFIGS[difficulty]
        model_path = os.path.join(self.models_directory, config['model_name'])
        
        # Si ya está cargado, reutilizar
        if difficulty in self.loaded_models:
            self.current_model = self.loaded_models[difficulty]
            self.current_difficulty = difficulty
            print(f"✓ Modelo cargado (caché): {config['name']}")
            return True
        
        # Verificar si existe el archivo
        if not os.path.exists(model_path):
            print(f"⚠ Modelo no encontrado: {model_path}")
            print(f"  Usando modelo base o creando nuevo...")
            
            # Intentar cargar modelo base o crear uno nuevo
            if not self._create_or_copy_model(difficulty, model_path):
                return False
        
        # Cargar modelo
        try:
            model = ChessNeuralNetwork()
            model.load_model(model_path)
            
            self.loaded_models[difficulty] = model
            self.current_model = model
            self.current_difficulty = difficulty
            
            print(f"✓ Dificultad activada: {config['name']}")
            print(f"  Temperatura: {config['temperature']}")
            print(f"  Fuerza: {config['strength']}")
            
            return True
            
        except Exception as e:
            print(f"✗ Error cargando modelo {difficulty}: {e}")
            return False
    
    def load_difficulty_from_bytes(self, model_bytes_io, difficulty):
        """
        Carga un modelo desde bytes (para AWS Lambda)
        
        Args:
            model_bytes_io: BytesIO con el modelo
            difficulty: Identificador de dificultad
            
        Returns:
            True si se cargó exitosamente
        """
        if difficulty not in self.DIFFICULTY_CONFIGS:
            print(f"Dificultad desconocida: {difficulty}")
            return False
        
        try:
            import tempfile
            
            # Guardar temporalmente
            with tempfile.NamedTemporaryFile(delete=False, suffix='.keras') as tmp_file:
                tmp_file.write(model_bytes_io.read())
                tmp_path = tmp_file.name
            
            # Cargar modelo
            model = ChessNeuralNetwork()
            model.load_model(tmp_path)
            
            # Limpiar archivo temporal
            os.unlink(tmp_path)
            
            self.loaded_models[difficulty] = model
            self.current_model = model
            self.current_difficulty = difficulty
            
            config = self.DIFFICULTY_CONFIGS[difficulty]
            print(f"✓ Modelo cargado desde bytes: {config['name']}")
            
            return True
            
        except Exception as e:
            print(f"✗ Error cargando modelo desde bytes: {e}")
            return False
    
    def _create_or_copy_model(self, difficulty, target_path):
        """
        Crea un nuevo modelo o copia uno base si no existe
        """
        # Buscar cualquier modelo existente como base
        base_model_path = None
        for diff, config in self.DIFFICULTY_CONFIGS.items():
            path = os.path.join(self.models_directory, config['model_name'])
            if os.path.exists(path):
                base_model_path = path
                break
        
        if base_model_path:
            # Copiar modelo existente
            import shutil
            shutil.copy(base_model_path, target_path)
            print(f"  Modelo copiado desde: {base_model_path}")
            return True
        else:
            # Crear modelo nuevo
            print(f"  Creando modelo nuevo para {difficulty}...")
            model = ChessNeuralNetwork(num_filters=128, num_residual_blocks=5)
            model.build_model()
            model.compile_model()
            model.save_model(target_path)
            print(f"  Modelo creado (sin entrenar): {target_path}")
            print(f"  ⚠ Este modelo necesita entrenamiento")
            return True
    
    def get_move_with_difficulty(self, board_tensor, legal_moves_mask=None):
        """
        Obtiene un movimiento ajustado a la dificultad actual
        
        Args:
            board_tensor: Tensor del tablero
            legal_moves_mask: Máscara de movimientos legales
            
        Returns:
            (move_index, value)
        """
        if self.current_model is None:
            print("No hay modelo cargado, cargando medio...")
            self.load_difficulty('medium')
        
        config = self.DIFFICULTY_CONFIGS[self.current_difficulty]
        temperature = config['temperature']
        
        # Para niveles fáciles, agregar más aleatoriedad
        if self.current_difficulty == 'easy':
            # Ocasionalmente hacer movimiento subóptimo
            if np.random.random() < 0.3:  # 30% de movimientos "malos"
                temperature *= 2.0
        
        move_index, value = self.current_model.predict_move(
            board_tensor,
            legal_moves_mask,
            temperature=temperature
        )
        
        return move_index, value
    
    def get_current_config(self):
        """Obtiene la configuración actual"""
        return self.DIFFICULTY_CONFIGS.get(self.current_difficulty)
    
    def list_available_difficulties(self):
        """Lista todas las dificultades disponibles"""
        print("\n" + "=" * 60)
        print("NIVELES DE DIFICULTAD DISPONIBLES")
        print("=" * 60)
        
        for diff_id, config in self.DIFFICULTY_CONFIGS.items():
            model_path = os.path.join(self.models_directory, config['model_name'])
            exists = "✓" if os.path.exists(model_path) else "✗"
            
            print(f"\n{exists} {config['name'].upper()} ({diff_id})")
            print(f"   {config['description']}")
            print(f"   Temperatura: {config['temperature']}, Fuerza: {config['strength']}")
            
            if not os.path.exists(model_path):
                print(f"   ⚠ Modelo no encontrado: {model_path}")
        
        print("\n" + "=" * 60)
    
    def get_difficulty_stats(self, difficulty):
        """
        Obtiene estadísticas sobre un nivel de dificultad
        """
        if difficulty not in self.DIFFICULTY_CONFIGS:
            return None
        
        config = self.DIFFICULTY_CONFIGS[difficulty]
        model_path = os.path.join(self.models_directory, config['model_name'])
        
        stats = {
            'name': config['name'],
            'description': config['description'],
            'temperature': config['temperature'],
            'strength': config['strength'],
            'model_exists': os.path.exists(model_path),
            'model_path': model_path
        }
        
        return stats
    
    def train_difficulty(self, difficulty, game_recorder, epochs=50):
        """
        Entrena un modelo específico de dificultad
        
        Args:
            difficulty: Nivel a entrenar
            game_recorder: GameRecorder con partidas
            epochs: Épocas de entrenamiento
        """
        from .trainer import ChessTrainer
        
        if difficulty not in self.DIFFICULTY_CONFIGS:
            print(f"Dificultad inválida: {difficulty}")
            return
        
        config = self.DIFFICULTY_CONFIGS[difficulty]
        print(f"\n{'='*60}")
        print(f"ENTRENANDO NIVEL: {config['name'].upper()}")
        print(f"{'='*60}\n")
        
        # Cargar o crear modelo
        model_path = os.path.join(self.models_directory, config['model_name'])
        
        if os.path.exists(model_path):
            print(f"Cargando modelo existente: {model_path}")
            model = ChessNeuralNetwork()
            model.load_model(model_path)
        else:
            print(f"Creando nuevo modelo...")
            # Ajustar complejidad según nivel
            if difficulty in ['easy', 'medium']:
                filters, blocks = 64, 3
            elif difficulty in ['hard', 'very_hard']:
                filters, blocks = 128, 5
            else:  # legendary, extreme
                filters, blocks = 256, 10
            
            model = ChessNeuralNetwork(num_filters=filters, num_residual_blocks=blocks)
            model.compile_model()
        
        # Entrenar
        trainer = ChessTrainer(model, game_recorder)
        history = trainer.train(epochs=epochs, batch_size=32, validation_split=0.2)
        
        # Guardar
        model.save_model(model_path)
        print(f"\n✓ Modelo guardado: {model_path}")
        
        return history
