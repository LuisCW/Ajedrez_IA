"""
Script para entrenar todos los niveles de dificultad
Entrena modelos separados para cada nivel
"""

import sys
import os

sys.path.append(os.path.dirname(os.path.abspath(__file__)))

from ai_chess.difficulty_manager import DifficultyManager
from ai_chess.game_recorder import GameRecorder
from ai_chess.neural_network import ChessNeuralNetwork
from ai_chess.trainer import ChessTrainer

def train_all_difficulties():
    """
    Entrena todos los niveles de dificultad
    """
    print("=" * 70)
    print("ENTRENAMIENTO DE TODOS LOS NIVELES DE DIFICULTAD")
    print("=" * 70)
    
    recorder = GameRecorder('games_data')
    difficulty_manager = DifficultyManager()
    
    # Verificar que hay datos
    games = recorder.load_all_games()
    if len(games) == 0:
        print("\n⚠ No hay partidas guardadas.")
        print("Opciones:")
        print("  1. Jugar algunas partidas para generar datos")
        print("  2. Descargar partidas de grandes maestros:")
        print("     python ai_chess/download_datasets.py")
        return
    
    print(f"\n✓ {len(games)} partidas disponibles para entrenamiento\n")
    
    # Niveles a entrenar
    difficulties = [
        ('easy', 30, 64, 3),
        ('medium', 40, 96, 4),
        ('hard', 50, 128, 5),
        ('very_hard', 60, 160, 6),
        ('legendary', 80, 256, 8),
        ('extreme', 100, 256, 10)
    ]
    
    for difficulty, epochs, filters, blocks in difficulties:
        config = DifficultyManager.DIFFICULTY_CONFIGS[difficulty]
        
        print("\n" + "=" * 70)
        print(f"ENTRENANDO: {config['name'].upper()}")
        print("=" * 70)
        print(f"Descripción: {config['description']}")
        print(f"Épocas: {epochs}")
        print(f"Filtros: {filters}, Bloques: {blocks}")
        print("-" * 70)
        
        # Crear modelo
        model = ChessNeuralNetwork(num_filters=filters, num_residual_blocks=blocks)
        model.compile_model(learning_rate=0.001)
        
        # Entrenar
        trainer = ChessTrainer(model, recorder)
        history = trainer.train(epochs=epochs, batch_size=32, validation_split=0.2)
        
        # Guardar
        model_path = os.path.join('trained_models', config['model_name'])
        model.save_model(model_path)
        
        print(f"\n✓ Modelo guardado: {model_path}")
        
        # Evaluar
        print("\nEvaluando modelo...")
        trainer.evaluate()
        
        print("\n" + "=" * 70)
        print(f"✓ COMPLETADO: {config['name'].upper()}")
        print("=" * 70 + "\n")
    
    print("\n" + "╔" + "=" * 68 + "╗")
    print("║" + " " * 20 + "ENTRENAMIENTO COMPLETADO" + " " * 24 + "║")
    print("╚" + "=" * 68 + "╝")
    print("\nTodos los niveles han sido entrenados.")
    print("Puedes iniciar el servidor con: python main_ai.py server")

def train_single_difficulty(difficulty):
    """
    Entrena un solo nivel de dificultad
    
    Args:
        difficulty: Nivel a entrenar
    """
    recorder = GameRecorder('games_data')
    difficulty_manager = DifficultyManager()
    
    # Configuración por nivel
    config_map = {
        'easy': (30, 64, 3),
        'medium': (40, 96, 4),
        'hard': (50, 128, 5),
        'very_hard': (60, 160, 6),
        'legendary': (80, 256, 8),
        'extreme': (100, 256, 10),
        'custom': (50, 128, 5)
    }
    
    if difficulty not in config_map:
        print(f"Dificultad desconocida: {difficulty}")
        return
    
    epochs, filters, blocks = config_map[difficulty]
    
    # Entrenar
    history = difficulty_manager.train_difficulty(
        difficulty,
        recorder,
        epochs=epochs
    )
    
    if history:
        print(f"\n✓ Entrenamiento completado para: {difficulty}")

def train_custom_from_player():
    """
    Entrena el modelo personalizado solo con partidas del jugador
    """
    print("=" * 70)
    print("ENTRENAMIENTO DE MODELO PERSONALIZADO")
    print("=" * 70)
    
    player_name = input("\nNombre del jugador: ").strip()
    
    if not player_name:
        print("Nombre inválido")
        return
    
    recorder = GameRecorder('games_data')
    all_games = recorder.load_all_games()
    
    # Filtrar partidas del jugador
    player_games = [
        g for g in all_games
        if player_name.lower() in g['metadata']['player_white'].lower() or
           player_name.lower() in g['metadata']['player_black'].lower()
    ]
    
    if len(player_games) == 0:
        print(f"\n⚠ No se encontraron partidas de {player_name}")
        print("Juega algunas partidas primero para generar tu modelo personalizado.")
        return
    
    print(f"\n✓ Encontradas {len(player_games)} partidas de {player_name}")
    
    # Crear modelo personalizado
    model = ChessNeuralNetwork(num_filters=128, num_residual_blocks=5)
    model.compile_model(learning_rate=0.001)
    
    # Crear recorder temporal con solo las partidas del jugador
    temp_recorder = GameRecorder('games_data')
    
    # Entrenar
    trainer = ChessTrainer(model, temp_recorder)
    
    print(f"\nEntrenando modelo personalizado para {player_name}...")
    X, y_policy, y_value = temp_recorder.get_training_data(player_games)
    
    import numpy as np
    history = model.model.fit(
        X,
        {'policy_output': y_policy, 'value_output': y_value},
        epochs=50,
        batch_size=16,
        validation_split=0.2,
        verbose=1
    )
    
    # Guardar
    model_path = 'trained_models/chess_ai_custom_player.keras'
    model.save_model(model_path)
    
    print(f"\n✓ Modelo personalizado guardado: {model_path}")
    print(f"Este modelo ha aprendido del estilo de juego de {player_name}")

def main():
    """Función principal"""
    if len(sys.argv) < 2:
        print("""
Uso: python train_all_difficulties.py <comando>

Comandos:
    all          - Entrenar todos los niveles
    <level>      - Entrenar un nivel específico (easy, medium, hard, etc.)
    custom       - Entrenar modelo personalizado
    
Niveles disponibles:
    easy, medium, hard, very_hard, legendary, extreme, custom
        """)
        return
    
    command = sys.argv[1].lower()
    
    if command == 'all':
        train_all_difficulties()
    elif command == 'custom':
        train_custom_from_player()
    elif command in ['easy', 'medium', 'hard', 'very_hard', 'legendary', 'extreme']:
        train_single_difficulty(command)
    else:
        print(f"Comando desconocido: {command}")

if __name__ == '__main__':
    main()
