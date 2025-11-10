"""
Script para crear modelos iniciales básicos rápidamente
Esto permite empezar a jugar sin necesidad de entrenar con grandes datasets
"""

import os
import sys
import numpy as np

# Agregar directorio actual al path
sys.path.append(os.path.dirname(os.path.abspath(__file__)))

from ai_chess.neural_network import ChessNeuralNetwork
from ai_chess.board_representation import ChessBoardEncoder

def create_initial_models():
    """Crea modelos iniciales sin entrenar para cada dificultad"""
    
    print("=" * 60)
    print("CREANDO MODELOS INICIALES")
    print("=" * 60)
    print("\nEsto creará modelos básicos para todas las dificultades.")
    print("Los modelos no estarán entrenados, pero permitirán comenzar a jugar.")
    print("Después puedes entrenarlos con tus partidas.\n")
    
    # Crear directorio de modelos
    model_dir = 'models'
    if not os.path.exists(model_dir):
        os.makedirs(model_dir)
        print(f"✓ Directorio creado: {model_dir}")
    
    # Lista de dificultades
    difficulties = [
        ('easy', 'Fácil'),
        ('medium', 'Medio'),
        ('hard', 'Difícil'),
        ('very_hard', 'Muy Difícil'),
        ('legendary', 'Legendario'),
        ('extreme', 'Extremo (Magnus Carlsen)'),
        ('custom', 'Personalizado')
    ]
    
    encoder = ChessBoardEncoder()
    
    for diff_id, diff_name in difficulties:
        model_path = os.path.join(model_dir, f'chess_ai_{diff_id}.keras')
        
        # Si el modelo ya existe, saltarlo
        if os.path.exists(model_path):
            print(f"⊗ Saltando {diff_name} (ya existe): {model_path}")
            continue
        
        print(f"\nCreando modelo: {diff_name}")
        print(f"  Archivo: {model_path}")
        
        # Crear modelo
        model = ChessNeuralNetwork(num_filters=128, num_residual_blocks=5)
        model.compile_model(learning_rate=0.001)
        
        # Entrenar con un batch mínimo para inicializar pesos
        # Crear datos dummy (posición inicial de ajedrez)
        initial_board = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR"
        X_dummy = np.array([encoder.board_to_tensor(initial_board)])
        
        # Política dummy (movimiento e2-e4 tiene índice alto)
        y_policy_dummy = np.zeros((1, 4096))
        y_policy_dummy[0, 2000] = 1.0  # Movimiento aleatorio
        
        # Valor dummy (posición inicial es neutra)
        y_value_dummy = np.array([[0.0]])
        
        # Entrenar 1 época solo para inicializar
        print("  Inicializando pesos...", end=" ", flush=True)
        model.model.fit(
            X_dummy,
            {'policy_output': y_policy_dummy, 'value_output': y_value_dummy},
            epochs=1,
            verbose=0
        )
        print("✓")
        
        # Guardar modelo
        print("  Guardando...", end=" ", flush=True)
        model.save_model(model_path)
        print("✓")
        
        print(f"✓ Modelo {diff_name} creado exitosamente")
    
    print("\n" + "=" * 60)
    print("MODELOS INICIALES CREADOS")
    print("=" * 60)
    print("\n✓ Todos los modelos han sido creados.")
    print("\nAhora puedes:")
    print("  1. Iniciar el servidor: python main_ai.py server")
    print("  2. Jugar algunas partidas contra la IA")
    print("  3. Los modelos mejorarán automáticamente con tus partidas")
    print("\nPara entrenar con datasets más grandes:")
    print("  python train_all_difficulties.py")
    print()

if __name__ == "__main__":
    create_initial_models()
