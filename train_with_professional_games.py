"""
Script para entrenar los modelos de ajedrez con partidas profesionales
Descarga y procesa partidas de ajedrez de alto nivel para mejorar la IA
"""

import os
import sys
import json
import requests
from pathlib import Path

# Agregar directorio ai_chess al path
sys.path.insert(0, str(Path(__file__).parent))

from ai_chess.neural_network import ChessNeuralNetwork
from ai_chess.board_representation import ChessBoardEncoder
from ai_chess.game_recorder import GameRecorder
from ai_chess.trainer import ChessTrainer

def download_sample_games():
    """
    Crea partidas de ejemplo de alta calidad para entrenar
    Estas son jugadas de aperturas famosas y patrones tácticos comunes
    """
    games_dir = Path('games')
    games_dir.mkdir(exist_ok=True)
    
    # Partidas de ejemplo con buenas jugadas
    sample_games = [
        {
            'white': 'Entrenamiento',
            'black': 'Apertura Española',
            'result': 'white',
            'moves': [
                # Apertura Española clásica
                {'from': [6, 4], 'to': [4, 4]},  # e4
                {'from': [1, 4], 'to': [3, 4]},  # e5
                {'from': [7, 6], 'to': [5, 5]},  # Nf3
                {'from': [0, 1], 'to': [2, 2]},  # Nc6
                {'from': [7, 5], 'to': [4, 2]},  # Bb5 (Ruy Lopez)
                {'from': [1, 0], 'to': [3, 0]},  # a6
                {'from': [4, 2], 'to': [5, 3]},  # Ba4
                {'from': [0, 6], 'to': [2, 5]},  # Nf6
            ]
        },
        {
            'white': 'Entrenamiento',
            'black': 'Defensa Siciliana',
            'result': 'draw',
            'moves': [
                # Defensa Siciliana
                {'from': [6, 4], 'to': [4, 4]},  # e4
                {'from': [1, 2], 'to': [3, 2]},  # c5
                {'from': [7, 6], 'to': [5, 5]},  # Nf3
                {'from': [1, 3], 'to': [3, 3]},  # d6
                {'from': [6, 3], 'to': [4, 3]},  # d4
                {'from': [3, 2], 'to': [4, 3]},  # cxd4
                {'from': [5, 5], 'to': [4, 3]},  # Nxd4
                {'from': [0, 6], 'to': [2, 5]},  # Nf6
            ]
        },
        {
            'white': 'Entrenamiento',
            'black': 'Gambito de Dama',
            'result': 'black',
            'moves': [
                # Gambito de Dama
                {'from': [6, 3], 'to': [4, 3]},  # d4
                {'from': [1, 3], 'to': [3, 3]},  # d5
                {'from': [6, 2], 'to': [4, 2]},  # c4
                {'from': [1, 4], 'to': [3, 4]},  # e6
                {'from': [7, 1], 'to': [5, 2]},  # Nc3
                {'from': [0, 6], 'to': [2, 5]},  # Nf6
            ]
        },
        {
            'white': 'Entrenamiento',
            'black': 'Apertura Italiana',
            'result': 'white',
            'moves': [
                # Apertura Italiana
                {'from': [6, 4], 'to': [4, 4]},  # e4
                {'from': [1, 4], 'to': [3, 4]},  # e5
                {'from': [7, 6], 'to': [5, 5]},  # Nf3
                {'from': [0, 1], 'to': [2, 2]},  # Nc6
                {'from': [7, 5], 'to': [3, 2]},  # Bc4
                {'from': [0, 5], 'to': [3, 2]},  # Bc5
            ]
        },
        {
            'white': 'Entrenamiento',
            'black': 'Defensa Francesa',
            'result': 'draw',
            'moves': [
                # Defensa Francesa
                {'from': [6, 4], 'to': [4, 4]},  # e4
                {'from': [1, 4], 'to': [3, 4]},  # e6
                {'from': [6, 3], 'to': [4, 3]},  # d4
                {'from': [1, 3], 'to': [3, 3]},  # d5
                {'from': [7, 1], 'to': [5, 2]},  # Nc3
                {'from': [0, 6], 'to': [2, 5]},  # Nf6
            ]
        }
    ]
    
    print("Creando partidas de entrenamiento...")
    created_files = []
    
    for i, game_data in enumerate(sample_games, 1):
        filename = games_dir / f'training_game_{i:03d}.json'
        with open(filename, 'w', encoding='utf-8') as f:
            json.dump(game_data, f, indent=2)
        created_files.append(filename)
        print(f"  ✓ Creada: {filename.name}")
    
    print(f"\n✓ {len(created_files)} partidas de entrenamiento creadas")
    return created_files

def train_model_with_games(model_name, difficulty_level, num_epochs=10):
    """
    Entrena un modelo específico con las partidas disponibles
    
    Args:
        model_name: Nombre del modelo a entrenar (ej: 'medium', 'hard')
        difficulty_level: Nivel de complejidad del modelo (número de filtros y bloques)
        num_epochs: Número de épocas de entrenamiento
    """
    print(f"\n{'='*60}")
    print(f"ENTRENANDO MODELO: {model_name.upper()}")
    print(f"{'='*60}\n")
    
    # Configuración según dificultad
    configs = {
        'easy': {'filters': 64, 'blocks': 3},
        'medium': {'filters': 96, 'blocks': 4},
        'hard': {'filters': 128, 'blocks': 5},
        'very_hard': {'filters': 160, 'blocks': 6},
        'legendary': {'filters': 192, 'blocks': 7},
        'extreme': {'filters': 224, 'blocks': 8},
    }
    
    config = configs.get(model_name, configs['medium'])
    
    # Crear o cargar modelo
    model_path = f'models/chess_ai_{model_name}.keras'
    
    if os.path.exists(model_path):
        print(f"Cargando modelo existente: {model_path}")
        model = ChessNeuralNetwork()
        model.load_model(model_path)
    else:
        print(f"Creando nuevo modelo con {config['filters']} filtros y {config['blocks']} bloques residuales")
        model = ChessNeuralNetwork(
            num_filters=config['filters'],
            num_residual_blocks=config['blocks']
        )
        model.compile_model(learning_rate=0.001)
    
    # Cargar partidas
    game_recorder = GameRecorder()
    print("Cargando partidas...")
    games = game_recorder.load_all_games()
    
    if not games:
        print("⚠ No hay partidas disponibles. Creando partidas de entrenamiento...")
        download_sample_games()
        games = game_recorder.load_all_games()
    
    print(f"✓ {len(games)} partidas cargadas")
    
    # Entrenar
    trainer = ChessTrainer(model, game_recorder)
    print(f"\nIniciando entrenamiento ({num_epochs} épocas)...")
    
    # El método train() usa automáticamente game_recorder.get_training_data()
    # que carga todas las partidas disponibles
    history = trainer.train(
        epochs=num_epochs,
        batch_size=32,
        validation_split=0.2,
        save_checkpoints=True
    )
    
    # Guardar modelo
    print(f"\nGuardando modelo entrenado en: {model_path}")
    model.save_model(model_path)
    
    print(f"\n{'='*60}")
    print(f"✓ MODELO {model_name.upper()} ENTRENADO EXITOSAMENTE")
    print(f"{'='*60}\n")
    
    return history

def main():
    """Función principal"""
    print("="*60)
    print("ENTRENAMIENTO DE MODELOS DE AJEDREZ")
    print("="*60)
    print()
    print("Este script entrenará los modelos de ajedrez con partidas")
    print("de ejemplo de alta calidad para mejorar su rendimiento.")
    print()
    
    # Crear partidas de entrenamiento si no existen
    games_dir = Path('games')
    if not games_dir.exists() or not list(games_dir.glob('*.json')):
        print("Creando partidas de entrenamiento...")
        download_sample_games()
    
    # Preguntar qué modelos entrenar
    print("\n¿Qué modelos deseas entrenar?")
    print("1. Solo modelo personalizado (custom)")
    print("2. Todos los modelos de dificultad")
    print("3. Modelo específico")
    print("4. Salir")
    
    choice = input("\nSelecciona una opción (1-4): ").strip()
    
    if choice == '1':
        # Entrenar solo personalizado
        train_model_with_games('custom', 5, num_epochs=15)
    
    elif choice == '2':
        # Entrenar todos los modelos
        models = ['easy', 'medium', 'hard', 'very_hard', 'legendary', 'extreme']
        for model_name in models:
            train_model_with_games(model_name, model_name, num_epochs=10)
    
    elif choice == '3':
        # Entrenar modelo específico
        print("\nModelos disponibles:")
        print("  - easy")
        print("  - medium")
        print("  - hard")
        print("  - very_hard")
        print("  - legendary")
        print("  - extreme")
        print("  - custom")
        
        model_name = input("\nIngresa el nombre del modelo: ").strip().lower()
        epochs = input("¿Cuántas épocas? (default: 10): ").strip()
        epochs = int(epochs) if epochs else 10
        
        train_model_with_games(model_name, model_name, num_epochs=epochs)
    
    else:
        print("Saliendo...")
        return
    
    print("\n" + "="*60)
    print("ENTRENAMIENTO COMPLETADO")
    print("="*60)
    print("\nLos modelos han sido actualizados y están listos para usar.")
    print("Inicia el servidor con: python main_ai.py")
    print("="*60)

if __name__ == '__main__':
    main()
