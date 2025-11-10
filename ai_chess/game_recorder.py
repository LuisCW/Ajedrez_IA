"""
Sistema de grabación y almacenamiento de partidas
Captura las jugadas del humano para entrenar la IA
"""

import json
import os
from datetime import datetime
import numpy as np

class GameRecorder:
    """
    Graba las partidas jugadas por humanos para usarlas en entrenamiento
    """
    # Graba las partidas jugadas por humanos para usarlas en entrenamiento
    
    def __init__(self, games_directory='games_data'):
        # Inicializa el grabador de partidas
        # 
        # Args:
        #     games_directory: Directorio donde se guardarán las partidas
        self.games_directory = games_directory
        self.current_game = None
        self._ensure_directory_exists()
    
    def _ensure_directory_exists(self):
        """Crea el directorio de partidas si no existe"""
        if not os.path.exists(self.games_directory):
            os.makedirs(self.games_directory)
            print(f"Directorio creado: {self.games_directory}")
    
    def start_new_game(self, player_white=None, player_black=None):
        """
        Inicia una nueva partida
        
        Args:
            player_white: Nombre del jugador con blancas
            player_black: Nombre del jugador con negras
        """
        self.current_game = {
            'metadata': {
                'date': datetime.now().isoformat(),
                'player_white': player_white or 'Unknown',
                'player_black': player_black or 'Unknown',
                'result': None  # 'white', 'black', 'draw', o None si no terminó
            },
            'moves': [],
            'board_states': [],
            'evaluations': []
        }
        print(f"Nueva partida iniciada: {player_white} vs {player_black}")
    
    def record_move(self, board_state, move_from, move_to, player_color, evaluation=None):
        """
        Registra un movimiento en la partida actual
        
        Args:
            board_state: Estado del tablero antes del movimiento
            move_from: Coordenadas de origen (row, col)
            move_to: Coordenadas de destino (row, col)
            player_color: 'white' o 'black'
            evaluation: Evaluación opcional de la posición
        """
        if self.current_game is None:
            print("Error: No hay partida activa. Usa start_new_game() primero.")
            return
        
        move_data = {
            'from': move_from,
            'to': move_to,
            'color': player_color,
            'move_number': len(self.current_game['moves']) // 2 + 1
        }
        
        self.current_game['moves'].append(move_data)
        self.current_game['board_states'].append(board_state)
        
        if evaluation is not None:
            self.current_game['evaluations'].append(evaluation)
        
        print(f"Movimiento registrado: {move_from} -> {move_to} ({player_color})")
    
    def end_game(self, result):
        """
        Finaliza la partida actual y la guarda
        
        Args:
            result: 'white', 'black', 'draw', o 'abandoned'
        """
        if self.current_game is None:
            print("Error: No hay partida activa.")
            return
        
        self.current_game['metadata']['result'] = result
        self.current_game['metadata']['total_moves'] = len(self.current_game['moves'])
        
        # Guardar partida
        filename = self._generate_filename()
        filepath = os.path.join(self.games_directory, filename)
        
        with open(filepath, 'w', encoding='utf-8') as f:
            json.dump(self.current_game, f, indent=2, ensure_ascii=False)
        
        print(f"Partida guardada: {filepath}")
        print(f"Resultado: {result}, Movimientos: {len(self.current_game['moves'])}")
        
        self.current_game = None
        return filepath
    
    def _generate_filename(self):
        """Genera un nombre de archivo único para la partida"""
        timestamp = datetime.now().strftime('%Y%m%d_%H%M%S')
        white = self.current_game['metadata']['player_white'].replace(' ', '_')
        black = self.current_game['metadata']['player_black'].replace(' ', '_')
        result = self.current_game['metadata']['result']
        
        return f"game_{timestamp}_{white}_vs_{black}_{result}.json"
    
    def load_game(self, filepath):
        """
        Carga una partida desde un archivo
        
        Args:
            filepath: Ruta al archivo de la partida
            
        Returns:
            Diccionario con los datos de la partida
        """
        with open(filepath, 'r', encoding='utf-8') as f:
            game_data = json.load(f)
        
        print(f"Partida cargada: {filepath}")
        return game_data
    
    def load_all_games(self):
        """
        Carga todas las partidas guardadas
        
        Returns:
            Lista de diccionarios con datos de partidas
        """
        games = []
        
        for filename in os.listdir(self.games_directory):
            if filename.endswith('.json'):
                filepath = os.path.join(self.games_directory, filename)
                try:
                    game = self.load_game(filepath)
                    games.append(game)
                except Exception as e:
                    print(f"Error cargando {filename}: {e}")
        
        print(f"Total de partidas cargadas: {len(games)}")
        return games
    
    def get_training_data(self, games=None):
        """
        Convierte las partidas en datos de entrenamiento
        
        Args:
            games: Lista de partidas (si None, carga todas)
            
                X.append(board_tensor)
                move_index = encoder.encode_move(move['from'], move['to'])
                policy_vector = np.zeros(4096)
                policy_vector[move_index] = 1.0
                y_policy.append(policy_vector)
                # Evaluación avanzada de la posición
                move_number = move.get('move_number', i+1)
        for game in games:
            result = game['metadata']['result']
            value_map = {'white': 1.0, 'black': -1.0, 'draw': 0.0, 'abandoned': 0.0}
            game_value = value_map.get(result, 0.0)
            for i, (board_state, move) in enumerate(zip(game['board_states'], game['moves'])):
                board_tensor = encoder.board_to_tensor(board_state)
                X.append(board_tensor)
                move_index = encoder.encode_move(move['from'], move['to'])
                policy_vector = np.zeros(4096)
                policy_vector[move_index] = 1.0
                y_policy.append(policy_vector)
                # Evaluación avanzada de la posición
                move_number = move.get('move_number', i+1)
                eval_score = ChessBoardEncoder.evaluate_material_and_development(board_state, move_number)
                # Combina la evaluación avanzada con el resultado de la partida
                move_value = 0.7 * eval_score + 0.3 * (game_value if move['color'] == 'white' else -game_value)
                y_value.append(move_value)
        return np.array(X), np.array(y_policy), np.array(y_value)
                # Combina la evaluación avanzada con el resultado de la partida
                move_value = 0.7 * eval_score + 0.3 * (game_value if move['color'] == 'white' else -game_value)
                y_value.append(move_value)
        return np.array(X), np.array(y_policy), np.array(y_value)

    def get_statistics(self):
        """
        games = self.load_all_games()
        if not games:
            return "No hay partidas guardadas."
        total_games = len(games)
        white_wins = sum(1 for g in games if g['metadata']['result'] == 'white')
        black_wins = sum(1 for g in games if g['metadata']['result'] == 'black')
        draws = sum(1 for g in games if g['metadata']['result'] == 'draw')
        total_moves = sum(len(g['moves']) for g in games)
        avg_moves = total_moves / total_games if total_games > 0 else 0
        stats = (
            f"Estadísticas de Partidas:\n"
            f"------------------------\n"
            f"Total de partidas: {total_games}\n"
            f"Victorias blancas: {white_wins} ({white_wins/total_games*100:.1f}%)\n"
            f"Victorias negras: {black_wins} ({black_wins/total_games*100:.1f}%)\n"
            f"Empates: {draws} ({draws/total_games*100:.1f}%)\n"
            f"Movimientos totales: {total_moves}\n"
            f"Promedio de movimientos por partida: {avg_moves:.1f}\n"
        )
