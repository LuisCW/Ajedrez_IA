"""
Representación del tablero de ajedrez para la IA
Convierte el estado del juego en matrices numéricas que la red neuronal puede procesar
"""

import numpy as np

class ChessBoardEncoder:
    """
    Codifica el tablero de ajedrez en una representación numérica
    Usa 12 planos (6 tipos de piezas x 2 colores) + información adicional
    """
    
    # Mapeo de piezas a índices
    PIECE_TO_INDEX = {
        'P': 0,  # Peón blanco
        'N': 1,  # Caballo blanco
        'B': 2,  # Alfil blanco
        'R': 3,  # Torre blanca
        'Q': 4,  # Reina blanca
        'K': 5,  # Rey blanco
        'p': 6,  # Peón negro
        'n': 7,  # Caballo negro
        'b': 8,  # Alfil negro
        'r': 9,  # Torre negro
        'q': 10, # Reina negra
        'k': 11  # Rey negro
    }
    
    @staticmethod
    def evaluate_material_and_development(board_state, move_number=1):
        piece_values = {
            'P': 1, 'N': 3, 'B': 3.1, 'R': 5, 'Q': 9, 'K': 0,
            'p': -1, 'n': -3, 'b': -3.1, 'r': -5, 'q': -9, 'k': 0
        }
        development_bonus = 0
        if isinstance(board_state, str):
            board_state = ChessBoardEncoder._parse_board_string(board_state)
        white_material = 0
        black_material = 0
        for row in range(8):
            for col in range(8):
                piece = board_state[row][col]
                if piece in piece_values:
                    value = piece_values[piece]
                    if value > 0:
                        white_material += value
                    else:
                        black_material += -value
                    if move_number <= 10:
                        if piece == 'N' and row < 7:
                            development_bonus += 0.2
                        if piece == 'B' and row < 7:
                            development_bonus += 0.2
                        if piece == 'n' and row > 0:
                            development_bonus -= 0.2
                        if piece == 'b' and row > 0:
                            development_bonus -= 0.2
        white_queen = any(board_state[row][col] == 'Q' for row in range(8) for col in range(8))
        black_queen = any(board_state[row][col] == 'q' for row in range(8) for col in range(8))
        if not white_queen:
            white_material -= 7
        if not black_queen:
            black_material -= 7
        score = (white_material - black_material + development_bonus) / 39.0
        score = max(-1, min(1, score))
        return score
    @staticmethod
    def board_to_tensor(board_state):
        """
        Convierte el estado del tablero a un tensor 3D (8x8x14)
        
        Args:
            board_state: String o matriz representando el tablero
            
        Returns:
            numpy array de forma (8, 8, 14)
            - 12 canales para tipos de piezas
            - 1 canal para turno actual (1=blancas, 0=negras)
            - 1 canal para información de enroque
        """
        tensor = np.zeros((8, 8, 14), dtype=np.float32)
        
        if isinstance(board_state, str):
            board_state = ChessBoardEncoder._parse_board_string(board_state)
        
        # Codificar posiciones de piezas
        for row in range(8):
            for col in range(8):
                piece = board_state[row][col]
                if piece != '.' and piece in ChessBoardEncoder.PIECE_TO_INDEX:
                    piece_idx = ChessBoardEncoder.PIECE_TO_INDEX[piece]
                    tensor[row, col, piece_idx] = 1.0
        
        return tensor
    
    @staticmethod
    def _parse_board_string(board_str):
        """
        Parsea un string del tablero en formato FEN simplificado o líneas
        """
        # Formato simple: cada línea representa una fila del tablero
        lines = board_str.strip().split('\n')
        board = []
        for line in lines[:8]:
            row = []
            for char in line.replace(' ', ''):
                if char in ChessBoardEncoder.PIECE_TO_INDEX or char == '.':
                    row.append(char)
            if len(row) == 8:
                board.append(row)
        
        # Rellenar si falta información
        while len(board) < 8:
            board.append(['.'] * 8)
        
        return board
    
    @staticmethod
    def encode_move(from_square, to_square):
        """
        Codifica un movimiento como un par de coordenadas
        
        Args:
            from_square: (row, col) origen
            to_square: (row, col) destino
            
        Returns:
            Índice único del movimiento (0-4095)
        """
        from_row, from_col = from_square
        to_row, to_col = to_square
        
        # Codificar como número único: from_square * 64 + to_square
        move_index = (from_row * 8 + from_col) * 64 + (to_row * 8 + to_col)
        return move_index
    
    @staticmethod
    def decode_move(move_index):
        """
        Decodifica un índice de movimiento a coordenadas
        
        Args:
            move_index: Índice del movimiento (0-4095)
            
        Returns:
            ((from_row, from_col), (to_row, to_col))
        """
        from_square = move_index // 64
        to_square = move_index % 64
        
        from_row, from_col = from_square // 8, from_square % 8
        to_row, to_col = to_square // 8, to_square % 8
        
        return ((from_row, from_col), (to_row, to_col))
    
    @staticmethod
    def get_legal_moves_mask(legal_moves):
        """
        Crea una máscara de movimientos legales
        
        Args:
            legal_moves: Lista de tuplas ((from_row, from_col), (to_row, to_col))
            
        Returns:
            Array binario de tamaño 4096 indicando movimientos legales
        """
        mask = np.zeros(4096, dtype=np.float32)
        for move in legal_moves:
            move_idx = ChessBoardEncoder.encode_move(move[0], move[1])
            if 0 <= move_idx < 4096:
                mask[move_idx] = 1.0
        return mask
