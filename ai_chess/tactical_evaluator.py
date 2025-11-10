"""
Evaluador Táctico AVANZADO para la IA de Ajedrez
PRIORIDAD: Proteger piezas valiosas, evitar sacrificios innecesarios,
y mejorar la seguridad del rey y estructura de peones.
"""

import numpy as np

class TacticalEvaluator:
    """
    Sistema táctico con prioridad absoluta en proteger piezas y posiciones sólidas
    """

    PIECE_VALUES = {
        'P': 1, 'N': 3, 'B': 3.2, 'R': 5, 'Q': 9, 'K': 100,
        'p': 1, 'n': 3, 'b': 3.2, 'r': 5, 'q': 9, 'k': 100
    }

    # ========== UTILIDADES BÁSICAS ==========

    @staticmethod
    def parse_board(board_state):
        """Convierte el tablero a matriz si es string"""
        if isinstance(board_state, str):
            lines = board_state.strip().split('\n')
            board = []
            for line in lines[:8]:
                row = []
                for char in line.replace(' ', ''):
                    if char in TacticalEvaluator.PIECE_VALUES or char == '.':
                        row.append(char)
                if len(row) == 8:
                    board.append(row)
            while len(board) < 8:
                board.append(['.'] * 8)
            return board
        return board_state

    @staticmethod
    def is_white(piece):
        return piece.isupper() and piece != '.'

    # ========== DETECCIÓN DE ATAQUES ==========

    @staticmethod
    def get_attackers(board, row, col, attacking_color):
        """Encuentra todas las piezas que atacan una casilla"""
        attackers = []
        for r in range(8):
            for c in range(8):
                piece = board[r][c]
                if piece == '.':
                    continue

                is_attacker_white = TacticalEvaluator.is_white(piece)
                if (attacking_color == 'white' and not is_attacker_white) or \
                   (attacking_color == 'black' and is_attacker_white):
                    continue

                if TacticalEvaluator.can_attack(board, r, c, row, col):
                    attackers.append((piece, r, c))
        return attackers

    @staticmethod
    def can_attack(board, from_r, from_c, to_r, to_c):
        """Verifica si una pieza puede atacar una casilla (sin ignorar bloqueos ni aliados)"""
        if from_r == to_r and from_c == to_c:
            return False

        piece = board[from_r][from_c].upper()
        is_white = TacticalEvaluator.is_white(board[from_r][from_c])
        target_piece = board[to_r][to_c]

        # Peones
        if piece == 'P':
            direction = -1 if is_white else 1
            return from_r + direction == to_r and abs(from_c - to_c) == 1

        # Caballos
        if piece == 'N':
            dr, dc = abs(from_r - to_r), abs(from_c - to_c)
            return (dr == 2 and dc == 1) or (dr == 1 and dc == 2)

        # Reyes
        if piece == 'K':
            return abs(from_r - to_r) <= 1 and abs(from_c - to_c) <= 1

        # Alfiles, Torres, Damas
        if piece in ['B', 'R', 'Q']:
            if not TacticalEvaluator.has_clear_path(board, from_r, from_c, to_r, to_c, piece):
                return False

            # No puede atacar una pieza aliada
            if target_piece != '.' and TacticalEvaluator.is_white(target_piece) == is_white:
                return False
            return True

        return False

    @staticmethod
    def has_clear_path(board, from_r, from_c, to_r, to_c, piece):
        """Verifica que no haya piezas en el camino"""
        dr = to_r - from_r
        dc = to_c - from_c

        is_diagonal = abs(dr) == abs(dc) and dr != 0
        is_horizontal = dr == 0 and dc != 0
        is_vertical = dc == 0 and dr != 0

        if piece == 'B' and not is_diagonal:
            return False
        if piece == 'R' and not (is_horizontal or is_vertical):
            return False

        step_r = 0 if dr == 0 else (1 if dr > 0 else -1)
        step_c = 0 if dc == 0 else (1 if dc > 0 else -1)

        curr_r, curr_c = from_r + step_r, from_c + step_c
        while (curr_r, curr_c) != (to_r, to_c):
            if not (0 <= curr_r < 8 and 0 <= curr_c < 8):
                return False
            if board[curr_r][curr_c] != '.':
                return False
            curr_r += step_r
            curr_c += step_c
        return True

    # ========== ANÁLISIS DE AMENAZAS ==========

    @staticmethod
    def find_critical_threats(board, my_color):
        """Detecta piezas propias amenazadas sin defensa suficiente"""
        threats = []
        opponent_color = 'black' if my_color == 'white' else 'white'

        for r in range(8):
            for c in range(8):
                piece = board[r][c]
                if piece == '.':
                    continue

                is_my_piece = (my_color == 'white' and TacticalEvaluator.is_white(piece)) or \
                              (my_color == 'black' and not TacticalEvaluator.is_white(piece))
                if not is_my_piece:
                    continue

                attackers = TacticalEvaluator.get_attackers(board, r, c, opponent_color)
                defenders = TacticalEvaluator.get_attackers(board, r, c, my_color)
                if not attackers:
                    continue

                value = TacticalEvaluator.PIECE_VALUES[piece]
                is_critical = False

                # Sin defensores
                if len(defenders) == 0:
                    is_critical = True
                # Superada en número
                elif len(attackers) > len(defenders):
                    is_critical = True
                # Atacada por pieza menor
                else:
                    smallest_attacker = min(attackers, key=lambda x: TacticalEvaluator.PIECE_VALUES[x[0]])
                    if TacticalEvaluator.PIECE_VALUES[smallest_attacker[0]] < value:
                        is_critical = True

                if is_critical:
                    threats.append((piece, r, c, value, True))

        threats.sort(key=lambda x: x[3], reverse=True)
        return threats

    # ========== MOVIMIENTOS DEFENSIVOS ==========

    @staticmethod
    def move_saves_threatened_piece(board, move, threats, my_color):
        """Verifica si el movimiento salva una pieza amenazada o defiende otra"""
        (from_r, from_c), (to_r, to_c) = move
        opponent_color = 'black' if my_color == 'white' else 'white'

        for piece, tr, tc, value, _ in threats:
            if (from_r, from_c) == (tr, tc):
                temp_board = [row[:] for row in board]
                temp_board[to_r][to_c] = temp_board[from_r][from_c]
                temp_board[from_r][from_c] = '.'

                new_attackers = TacticalEvaluator.get_attackers(temp_board, to_r, to_c, opponent_color)
                new_defenders = TacticalEvaluator.get_attackers(temp_board, to_r, to_c, my_color)
                is_safe = len(new_attackers) == 0 or len(new_defenders) >= len(new_attackers)

                if is_safe:
                    return True, value

        # ¿Defiende otra pieza amenazada?
        temp_board = [row[:] for row in board]
        temp_board[to_r][to_c] = temp_board[from_r][from_c]
        temp_board[from_r][from_c] = '.'

        for piece, tr, tc, value, _ in threats:
            if (tr, tc) != (from_r, from_c):
                new_defenders = TacticalEvaluator.get_attackers(temp_board, tr, tc, my_color)
                attackers = TacticalEvaluator.get_attackers(temp_board, tr, tc, opponent_color)
                if len(new_defenders) >= len(attackers):
                    return True, value * 0.5
        return False, 0

    # ========== EVALUACIÓN DE INTERCAMBIOS ==========

    @staticmethod
    def evaluate_exchange(board, from_r, from_c, to_r, to_c):
        """Evalúa el resultado probable de un intercambio"""
        moving_piece = board[from_r][from_c]
        captured_piece = board[to_r][to_c]
        if captured_piece == '.':
            return 0

        moving_value = TacticalEvaluator.PIECE_VALUES[moving_piece]
        captured_value = TacticalEvaluator.PIECE_VALUES[captured_piece]
        score = captured_value

        piece_color = 'white' if TacticalEvaluator.is_white(moving_piece) else 'black'
        opponent_color = 'black' if piece_color == 'white' else 'white'

        temp_board = [row[:] for row in board]
        temp_board[to_r][to_c] = moving_piece
        temp_board[from_r][from_c] = '.'

        attackers = TacticalEvaluator.get_attackers(temp_board, to_r, to_c, opponent_color)
        if attackers:
            smallest_attacker = min(attackers, key=lambda x: TacticalEvaluator.PIECE_VALUES[x[0]])
            recapture_value = TacticalEvaluator.PIECE_VALUES[smallest_attacker[0]]
            if recapture_value <= moving_value:
                score -= moving_value
        return score

    # ========== EVALUACIÓN POSICIONAL (REY Y PEONES) ==========

    @staticmethod
    def evaluate_king_safety_and_pawns(board, is_white_turn):
        """Evalúa seguridad del rey y estructura de peones"""
        score = 0
        my_color = 'white' if is_white_turn else 'black'
        my_king = 'K' if my_color == 'white' else 'k'
        my_pawns = 'P' if my_color == 'white' else 'p'

        # Posición del rey
        for r in range(8):
            for c in range(8):
                if board[r][c] == my_king:
                    # Penaliza rey expuesto
                    if (my_color == 'white' and r < 5) or (my_color == 'black' and r > 2):
                        score -= 0.5
                    break

        # Peones doblados o aislados
        for c in range(8):
            pawn_count = sum(1 for r in range(8) if board[r][c] == my_pawns)
            if pawn_count > 1:
                score -= 0.2 * (pawn_count - 1)
            # Aislados
            if c > 0 and c < 7:
                left = any(board[r][c - 1] == my_pawns for r in range(8))
                right = any(board[r][c + 1] == my_pawns for r in range(8))
                if not left and not right and pawn_count > 0:
                    score -= 0.2
        return score

    # ========== FILTRO PRINCIPAL ==========

    @staticmethod
    def filter_bad_moves(board, legal_moves, is_white_turn=True, threshold=-2.0):
        """Evalúa y prioriza movimientos seguros y tácticamente sólidos"""
        board = TacticalEvaluator.parse_board(board)
        my_color = 'white' if is_white_turn else 'black'

        critical_threats = TacticalEvaluator.find_critical_threats(board, my_color)
        rescue_moves = []
        normal_moves = []

        for move in legal_moves:
            saves_piece, saved_value = TacticalEvaluator.move_saves_threatened_piece(board, move, critical_threats, my_color)
            (from_r, from_c), (to_r, to_c) = move
            moving_piece = board[from_r][from_c]
            # Si la casilla de origen está vacía, ignorar el movimiento
            if moving_piece == '.':
                continue

            exchange = TacticalEvaluator.evaluate_exchange(board, from_r, from_c, to_r, to_c)
            temp_board = [row[:] for row in board]
            temp_board[to_r][to_c] = moving_piece
            temp_board[from_r][from_c] = '.'

            opponent_color = 'black' if my_color == 'white' else 'white'
            new_attackers = TacticalEvaluator.get_attackers(temp_board, to_r, to_c, opponent_color)
            new_defenders = TacticalEvaluator.get_attackers(temp_board, to_r, to_c, my_color)
            moving_value = TacticalEvaluator.PIECE_VALUES[moving_piece]

            penalty = 0
            if new_attackers:
                smallest_attacker = min(new_attackers, key=lambda x: TacticalEvaluator.PIECE_VALUES[x[0]])
                attacker_value = TacticalEvaluator.PIECE_VALUES[smallest_attacker[0]]
                if len(new_defenders) < len(new_attackers) or attacker_value < moving_value:
                    penalty = -moving_value * 1.2

            positional = TacticalEvaluator.evaluate_king_safety_and_pawns(temp_board, is_white_turn)
            final_score = exchange + penalty + positional
            if saves_piece:
                final_score += saved_value * 2.0
                rescue_moves.append((move, final_score))
            else:
                normal_moves.append((move, final_score))

        all_moves = rescue_moves + normal_moves
        good_moves = [(m, s) for m, s in all_moves if s >= threshold]

        if not good_moves:
            good_moves = sorted(all_moves, key=lambda x: x[1], reverse=True)[:5]
        return good_moves
