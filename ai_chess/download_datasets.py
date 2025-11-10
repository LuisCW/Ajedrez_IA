"""
Dataset downloader para entrenar niveles de dificultad
Descarga partidas de grandes maestros desde bases de datos públicas
"""

import os
import requests
import json
from datetime import datetime

class MasterGamesDownloader:
    """
    Descarga y procesa partidas de grandes maestros
    """
    
    # URLs de bases de datos de partidas (ejemplos)
    LICHESS_API = "https://lichess.org/api"
    
    # Jugadores famosos y sus ratings aproximados
    FAMOUS_PLAYERS = {
        'extreme': {
            'players': ['DrNykterstein', 'penguingm1'],  # Magnus Carlsen en Lichess
            'min_rating': 2800,
            'description': 'Magnus Carlsen y super GM'
        },
        'legendary': {
            'players': ['Hikaru', 'FabianoCaruana', 'DanielNaroditsky'],
            'min_rating': 2700,
            'description': 'Grandes Maestros elite'
        },
        'very_hard': {
            'players': [],  # Cualquier GM
            'min_rating': 2500,
            'description': 'Grandes Maestros'
        },
        'hard': {
            'players': [],
            'min_rating': 2200,
            'description': 'Maestros FIDE'
        },
        'medium': {
            'players': [],
            'min_rating': 1800,
            'description': 'Jugadores avanzados'
        },
        'easy': {
            'players': [],
            'min_rating': 1200,
            'description': 'Jugadores intermedios'
        }
    }
    
    def __init__(self, output_dir='master_games'):
        """
        Inicializa el descargador
        
        Args:
            output_dir: Directorio donde guardar las partidas
        """
        self.output_dir = output_dir
        os.makedirs(output_dir, exist_ok=True)
    
    def download_lichess_games(self, username, max_games=100, min_rating=2000):
        """
        Descarga partidas de un usuario de Lichess
        
        Args:
            username: Usuario de Lichess
            max_games: Máximo de partidas a descargar
            min_rating: Rating mínimo
            
        Returns:
            Lista de partidas en formato PGN
        """
        print(f"Descargando partidas de {username} desde Lichess...")
        
        url = f"{self.LICHESS_API}/games/user/{username}"
        params = {
            'max': max_games,
            'rated': 'true',
            'perfType': 'blitz,rapid,classical',
            'sort': 'dateDesc'
        }
        
        try:
            response = requests.get(url, params=params, stream=True)
            response.raise_for_status()
            
            games = []
            pgn_text = response.text
            
            # Guardar PGN
            output_file = os.path.join(self.output_dir, f'{username}_games.pgn')
            with open(output_file, 'w', encoding='utf-8') as f:
                f.write(pgn_text)
            
            print(f"✓ Partidas guardadas en: {output_file}")
            return pgn_text
            
        except Exception as e:
            print(f"✗ Error descargando partidas: {e}")
            return None
    
    def download_for_difficulty(self, difficulty, max_games=500):
        """
        Descarga partidas apropiadas para un nivel de dificultad
        
        Args:
            difficulty: Nivel de dificultad
            max_games: Máximo de partidas totales
        """
        if difficulty not in self.FAMOUS_PLAYERS:
            print(f"Dificultad desconocida: {difficulty}")
            return
        
        config = self.FAMOUS_PLAYERS[difficulty]
        print(f"\n{'='*60}")
        print(f"DESCARGANDO DATASET PARA: {difficulty.upper()}")
        print(f"Descripción: {config['description']}")
        print(f"Rating mínimo: {config['min_rating']}")
        print(f"{'='*60}\n")
        
        total_downloaded = 0
        
        for player in config['players']:
            if total_downloaded >= max_games:
                break
            
            games_to_download = min(100, max_games - total_downloaded)
            pgn = self.download_lichess_games(
                player,
                max_games=games_to_download,
                min_rating=config['min_rating']
            )
            
            if pgn:
                total_downloaded += games_to_download
        
        print(f"\n✓ Total descargado: ~{total_downloaded} partidas")
        print(f"Listo para entrenar nivel: {difficulty}")
    
    def convert_pgn_to_training_data(self, pgn_file):
        """
        Convierte un archivo PGN a formato de entrenamiento
        
        Args:
            pgn_file: Archivo PGN
            
        Returns:
            Lista de partidas en formato interno
        """
        print(f"Convirtiendo {pgn_file} a formato de entrenamiento...")
        
        try:
            import chess.pgn
            
            games = []
            with open(pgn_file, 'r', encoding='utf-8') as f:
                while True:
                    game = chess.pgn.read_game(f)
                    if game is None:
                        break
                    
                    # Convertir a nuestro formato
                    game_data = self._parse_pgn_game(game)
                    if game_data:
                        games.append(game_data)
            
            print(f"✓ Convertidas {len(games)} partidas")
            return games
            
        except ImportError:
            print("⚠ Instala python-chess para convertir PGN:")
            print("  pip install python-chess")
            return []
        except Exception as e:
            print(f"✗ Error convirtiendo PGN: {e}")
            return []
    
    def _parse_pgn_game(self, pgn_game):
        """
        Parsea una partida PGN a nuestro formato
        """
        try:
            import chess
            
            board = pgn_game.board()
            moves = []
            board_states = []
            
            for move in pgn_game.mainline_moves():
                # Guardar estado actual
                board_states.append(self._board_to_string(board))
                
                # Guardar movimiento
                from_square = move.from_square
                to_square = move.to_square
                
                from_row, from_col = 7 - (from_square // 8), from_square % 8
                to_row, to_col = 7 - (to_square // 8), to_square % 8
                
                color = 'white' if board.turn == chess.WHITE else 'black'
                
                moves.append({
                    'from': (from_row, from_col),
                    'to': (to_row, to_col),
                    'color': color
                })
                
                board.push(move)
            
            # Resultado
            result_str = pgn_game.headers.get('Result', '*')
            if result_str == '1-0':
                result = 'white'
            elif result_str == '0-1':
                result = 'black'
            else:
                result = 'draw'
            
            return {
                'metadata': {
                    'date': pgn_game.headers.get('Date', 'Unknown'),
                    'player_white': pgn_game.headers.get('White', 'Unknown'),
                    'player_black': pgn_game.headers.get('Black', 'Unknown'),
                    'result': result,
                    'total_moves': len(moves)
                },
                'moves': moves,
                'board_states': board_states
            }
            
        except Exception as e:
            print(f"Error parseando partida: {e}")
            return None
    
    def _board_to_string(self, board):
        """
        Convierte un tablero de python-chess a string
        """
        import chess
        
        board_str = ""
        for rank in range(7, -1, -1):
            for file in range(8):
                square = chess.square(file, rank)
                piece = board.piece_at(square)
                if piece:
                    board_str += piece.symbol()
                else:
                    board_str += '.'
            board_str += '\n'
        
        return board_str.strip()


def download_all_difficulties():
    """
    Descarga datasets para todos los niveles
    """
    downloader = MasterGamesDownloader()
    
    difficulties = ['extreme', 'legendary', 'very_hard', 'hard', 'medium', 'easy']
    
    for difficulty in difficulties:
        print(f"\n{'#'*60}")
        print(f"NIVEL: {difficulty.upper()}")
        print(f"{'#'*60}")
        
        downloader.download_for_difficulty(difficulty, max_games=200)
        
        print("\n" + "="*60 + "\n")


if __name__ == '__main__':
    print("""
╔══════════════════════════════════════════════════════════╗
║     DESCARGADOR DE PARTIDAS DE GRANDES MAESTROS          ║
╚══════════════════════════════════════════════════════════╝

Este script descarga partidas de grandes maestros desde Lichess
para entrenar diferentes niveles de dificultad.

NOTA: Necesitas conexión a internet.
      Las partidas son de dominio público.

    """)
    
    choice = input("¿Descargar todos los niveles? (s/n): ").lower()
    
    if choice == 's':
        download_all_difficulties()
    else:
        print("\nNiveles disponibles:")
        for i, level in enumerate(['extreme', 'legendary', 'very_hard', 'hard', 'medium', 'easy'], 1):
            print(f"  {i}. {level}")
        
        level_choice = input("\nSelecciona nivel (1-6): ")
        try:
            level_idx = int(level_choice) - 1
            levels = ['extreme', 'legendary', 'very_hard', 'hard', 'medium', 'easy']
            selected = levels[level_idx]
            
            downloader = MasterGamesDownloader()
            downloader.download_for_difficulty(selected, max_games=300)
        except:
            print("Selección inválida")
