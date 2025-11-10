"""
Script principal para entrenar y ejecutar la IA de ajedrez

Uso:
    python main_ai.py train          - Entrenar el modelo
    python main_ai.py play           - Jugar contra la IA (modo interactivo)
    python main_ai.py server         - Iniciar servidor para conexión con Java
    python main_ai.py stats          - Ver estadísticas de partidas
"""

import sys
import os
import numpy as np

# Agregar directorio actual al path
sys.path.append(os.path.dirname(os.path.abspath(__file__)))

from ai_chess.neural_network import ChessNeuralNetwork
from ai_chess.game_recorder import GameRecorder
from ai_chess.trainer import ChessTrainer
from ai_chess.java_bridge import start_bridge_server
from ai_chess.tactical_evaluator import TacticalEvaluator
from ai_chess.board_representation import ChessBoardEncoder


# =====================================================
# ENTRENAMIENTO
# =====================================================

def train_model():
    print("=" * 60)
    print("ENTRENAMIENTO DE IA DE AJEDREZ")
    print("=" * 60)

    recorder = GameRecorder('games_data')
    games = recorder.load_all_games()

    if len(games) == 0:
        print("\nNo hay partidas guardadas para entrenar.")
        print("Primero juega algunas partidas para generar datos.")
        return

    print(f"\nPartidas disponibles: {len(games)}")
    print(recorder.get_statistics())

    print("\nCreando modelo de red neuronal...")
    model = ChessNeuralNetwork(num_filters=128, num_residual_blocks=5)
    model.compile_model(learning_rate=0.001)
    model.get_model_summary()

    trainer = ChessTrainer(model, recorder)
    epochs = int(input("\nÉpocas [50]: ").strip() or "50")

    history = trainer.train(epochs=epochs, batch_size=32, validation_split=0.2)

    if history:
        trainer.evaluate()
        model_path = trainer.save_trained_model()
        print(f"\n✓ Modelo guardado en: {model_path}")
        try:
            trainer.plot_training_history(history)
        except Exception as e:
            print(f"No se pudo generar gráfica: {e}")


# =====================================================
# SERVIDOR JAVA
# =====================================================

def start_server():
    print("=" * 60)
    print("SERVIDOR DE IA - BRIDGE JAVA-PYTHON")
    print("=" * 60)

    model_dir = 'models'
    if not os.path.exists(model_dir):
        os.makedirs(model_dir)
        print(f"\nCreado directorio: {model_dir}")

    models = [f for f in os.listdir(model_dir) if f.endswith('.keras')]
    if len(models) == 0:
        print("\n⚠️  No se encontraron modelos entrenados.")
        print("Ejecuta primero: python main_ai.py train")
        return

    print(f"\n✓ Modelos encontrados: {len(models)}")
    for model_file in sorted(models):
        print(f"  - {model_file}")

    print("\nIniciando servidor en puerto 5555...\n")
    start_bridge_server(port=5555)


# =====================================================
# ESTADÍSTICAS
# =====================================================

def show_stats():
    print("=" * 60)
    print("ESTADÍSTICAS DE PARTIDAS")
    print("=" * 60)

    recorder = GameRecorder('games_data')
    print(recorder.get_statistics())

    games = recorder.load_all_games()
    if games:
        print("\nÚltimas 5 partidas:")
        print("-" * 60)
        for i, game in enumerate(games[-5:], 1):
            meta = game['metadata']
            print(f"{i}. {meta['date'][:10]} - {meta['player_white']} vs {meta['player_black']}")
            print(f"   Resultado: {meta['result']}, Movimientos: {len(game['moves'])}")


# =====================================================
# SELECCIÓN DE MOVIMIENTO MEJORADA
# =====================================================

def select_best_move(board_state, legal_moves, is_white_turn, neural_network, temperature=0.8):
    """
    Selecciona el mejor movimiento con robustez frente a fallos de la red o del bridge.
    - Usa evaluación táctica para forzar rescates si existen.
    - Intenta usar la red neuronal; si falla, hace fallback al mejor movimiento táctico.
    """
    # 1) Evaluación táctica inicial (filtro)
    filtered_moves = TacticalEvaluator.filter_bad_moves(
        board_state,
        legal_moves,
        is_white_turn,
        threshold=-2.0
    )

    if not filtered_moves:
        print("⚠️  select_best_move: No hay movimientos filtrados 'buenos'; usando todos los legales como fallback táctico.")
        filtered_moves = [(move, 0.0) for move in legal_moves]

    # Ordenar por puntuación táctica descendente
    filtered_moves.sort(key=lambda x: x[1], reverse=True)
    best_tactical_move, best_score = filtered_moves[0]

    # Si hay una señal táctica muy fuerte, elegirla directamente
    if best_score > 3:
        print(f"🧠 select_best_move: Movimiento táctico forzado seleccionado: {best_tactical_move} (score={best_score:.2f})")
        move_index = ChessBoardEncoder.encode_move(best_tactical_move[0], best_tactical_move[1])
        return move_index, best_score / 10.0, best_tactical_move

    # 2) Preparar entrada para la red neuronal
    board_tensor = ChessBoardEncoder.board_to_tensor(board_state)

    legal_moves_mask = np.zeros(4096, dtype=np.float32)
    for (move, tactical_score) in filtered_moves:
        move_idx = ChessBoardEncoder.encode_move(move[0], move[1])
        if 0 <= move_idx < 4096:
            legal_moves_mask[move_idx] = 1.0 + max(0, tactical_score * 0.1)

    # Evitar NaNs y suma cero
    mask_sum = np.sum(legal_moves_mask)
    if np.isnan(mask_sum) or mask_sum == 0:
        print("⚠️ select_best_move: máscara inválida (NaN o suma=0). Reconstruyendo máscara uniforme sobre movimientos legales.")
        legal_moves_mask = np.zeros(4096, dtype=np.float32)
        for move in legal_moves:
            move_idx = ChessBoardEncoder.encode_move(move[0], move[1])
            if 0 <= move_idx < 4096:
                legal_moves_mask[move_idx] = 1.0
        legal_moves_mask /= np.sum(legal_moves_mask)
    else:
        legal_moves_mask /= mask_sum

    # Reducir temperatura si la mejor puntuación táctica indica peligro
    if best_score < -1.5:
        temperature = 0.5
        print("🔥 select_best_move: Posición crítica detectada — reduciendo aleatoriedad")

    # 3) Llamada protegida a la red neuronal (puede fallar o devolver formato inesperado)
    try:
        move_index, value = neural_network.predict_move(
            board_tensor,
            legal_moves_mask,
            temperature=temperature
        )
    except Exception as e:
        print(f"❌ select_best_move: Exception al llamar a predict_move -> {e}")
        move_index = None
        value = None

    # 4) Validar la salida de la red
    valid_move = True
    decoded_move = None

    if not isinstance(move_index, (int, np.integer)) or move_index is None:
        print(f"❌ select_best_move: predict_move devolvió move_index inválido: {move_index!r}")
        valid_move = False
    else:
        # Decodificar y validar coordenadas
        try:
            decoded_move = ChessBoardEncoder.decode_move(int(move_index))
            ((fr, fc), (tr, tc)) = decoded_move
            coords_ok = all(0 <= x < 8 for x in [fr, fc, tr, tc])
            if not coords_ok:
                print(f"❌ select_best_move: decoded_move fuera de rango: {decoded_move}")
                valid_move = False
        except Exception as e:
            print(f"❌ select_best_move: Error decodificando move_index -> {e}")
            valid_move = False

    # 5) Si la red devolvió algo inválido, fallback al mejor movimiento táctico
    if not valid_move:
        print("↩️ select_best_move: Fallback al mejor movimiento táctico filtrado.")
        best_move = best_tactical_move
        move_index = ChessBoardEncoder.encode_move(best_move[0], best_move[1])
        # Estimar un 'value' razonable a partir de la puntuación táctica
        value = best_score / 10.0 if best_score is not None else 0.0
        decoded_move = best_move
        return move_index, value, decoded_move

    # 6) Todo OK — devolver lo elegido por la red
    print(f"✅ select_best_move: Red neuronal devolvió move_index={move_index}, move={decoded_move}, value={value}")
    return int(move_index), float(value) if value is not None else 0.0, decoded_move


# =====================================================
# PARTIDA DE EJEMPLO
# =====================================================

def create_sample_game():
    print("Creando partida de ejemplo...")
    recorder = GameRecorder('games_data')
    recorder.start_new_game('Humano', 'IA')

    initial_board = """
rnbqkbnr
pppppppp
........
........
........
........
PPPPPPPP
RNBQKBNR
    """

    moves = [
        ((6, 4), (4, 4), 'white'),  # e2-e4
        ((1, 4), (3, 4), 'black'),  # e7-e5
        ((7, 6), (5, 5), 'white'),  # Ng1-f3
        ((0, 1), (2, 2), 'black'),  # Nb8-c6
        ((7, 5), (4, 2), 'white'),  # Bf1-c4
    ]

    for move_from, move_to, color in moves:
        recorder.record_move(initial_board, move_from, move_to, color)

    recorder.end_game('draw')
    print("Partida de ejemplo creada.")


# =====================================================
# MAIN
# =====================================================

def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return

    command = sys.argv[1].lower()

    if command == 'train':
        train_model()
    elif command == 'server':
        start_server()
    elif command == 'stats':
        show_stats()
    elif command == 'sample':
        create_sample_game()
    else:
        print(f"Comando desconocido: {command}")
        print(__doc__)


if __name__ == '__main__':
    main()
