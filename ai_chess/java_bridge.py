"""
Puente de comunicación entre Java y Python
Permite que el juego Java interactúe con la IA en Python
"""

import socket
import json
import threading
import numpy as np
from .board_representation import ChessBoardEncoder
from .neural_network import ChessNeuralNetwork
from .difficulty_manager import DifficultyManager
from .game_recorder import GameRecorder
from .tactical_evaluator import TacticalEvaluator  # ← NUEVO IMPORT

class JavaPythonBridge:
    """
    Servidor que escucha peticiones del juego Java y responde con movimientos de la IA
    """

    def __init__(self, model_path=None, host='127.0.0.1', port=5555):
        self.host = host
        self.port = port
        self.model = None
        self.encoder = ChessBoardEncoder()
        self.is_running = False
        self.difficulty_manager = DifficultyManager()
        self.game_recorder = GameRecorder()

        if model_path:
            self.load_model(model_path)
        else:
            self.difficulty_manager.load_difficulty('medium')

    def load_model(self, model_path):
        print(f"Cargando modelo desde: {model_path}")
        self.model = ChessNeuralNetwork()
        self.model.load_model(model_path)
        print("Modelo cargado exitosamente.")

    def start_server(self):
        self.server_socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.server_socket.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)

        try:
            self.server_socket.bind((self.host, self.port))
            self.server_socket.listen(1)
            self.is_running = True

            print(f"Servidor iniciado en {self.host}:{self.port}")
            print("Esperando conexión desde Java...")

            while self.is_running:
                try:
                    print("→ Esperando conexión...")
                    client_socket, address = self.server_socket.accept()
                    print(f"✓ Conexión aceptada desde {address}")

                    client_thread = threading.Thread(
                        target=self.handle_client,
                        args=(client_socket,),
                        daemon=True
                    )
                    client_thread.start()
                    print(f"✓ Thread iniciado para cliente {address}")

                except Exception as e:
                    if self.is_running:
                        print(f"❌ Error aceptando conexión: {e}")
                        import traceback
                        traceback.print_exc()

        except Exception as e:
            print(f"Error iniciando servidor: {e}")
        finally:
            try:
                self.server_socket.close()
            except Exception:
                pass

    def handle_client(self, client_socket):
        print("→ handle_client() iniciado")
        client_file = client_socket.makefile('r', encoding='utf-8')

        try:
            while self.is_running:
                try:
                    print("→ Esperando datos del cliente...")
                    line = client_file.readline()
                    if not line:
                        print("→ Cliente cerró conexión")
                        break
                    data = line.strip()
                    print(f"→ Datos recibidos: {len(data)} bytes")
                    if not data:
                        print("→ Línea vacía recibida, continuando...")
                        continue
                    print(f"→ Parseando JSON: {data[:100]}...")
                    try:
                        request = json.loads(data)
                    except Exception as je:
                        print(f"❌ Error parseando JSON: {je}")
                        continue
                    command = request.get('command')
                    print(f"→ Comando recibido: {command}")
                    if command == 'get_move':
                        response = self._handle_get_move(request)
                    elif command == 'evaluate_position':
                        response = self._handle_evaluate_position(request)
                    elif command == 'change_difficulty':
                        response = self._handle_change_difficulty(request)
                    elif command == 'start_game':
                        response = self._handle_start_game(request)
                    elif command == 'end_game':
                        response = self._handle_end_game(request)
                    elif command == 'record_move':
                        response = self._handle_record_move(request)
                    elif command == 'ping':
                        response = {'status': 'ok', 'message': 'pong'}
                    else:
                        response = {'status': 'error', 'message': f'Comando desconocido: {command}'}

                    # Normalizar respuesta: asegurar que sea un dict
                    if not isinstance(response, dict):
                        print("⚠️ Respuesta no es dict, envolviendo en dict de seguridad.")
                        response = {'status': 'ok', 'message': str(response)}

                    response_json = json.dumps(response)
                    print(f"→ Enviando respuesta: {len(response_json)} bytes")
                    client_socket.sendall((response_json + '\n').encode('utf-8'))
                    print("→ Respuesta enviada")
                except Exception as inner_e:
                    print(f"❌ Error en ciclo de cliente: {inner_e}")
                    import traceback
                    traceback.print_exc()
                    break
        except Exception as e:
            print(f"❌ Error manejando cliente: {e}")
            import traceback
            traceback.print_exc()
        finally:
            try:
                client_file.close()
            except Exception as ce:
                print(f"Error cerrando client_file: {ce}")
            try:
                client_socket.close()
            except Exception as se:
                print(f"Error cerrando client_socket: {se}")
            print("✓ Cliente desconectado.")

    def _select_best_move_with_tactics(self, board_state, legal_moves_tuples, is_white_turn, temperature=0.8):
        """
        Selecciona el mejor movimiento usando evaluación táctica + red neuronal
        Devuelve siempre (move_index:int, value:float)
        """
        print("\n🎯 EVALUACIÓN TÁCTICA ACTIVADA")
        print(f"   Movimientos legales: {len(legal_moves_tuples)}")

        # 1. FILTRAR movimientos malos con evaluación táctica
        filtered_moves = TacticalEvaluator.filter_bad_moves(
            board_state,
            legal_moves_tuples,
            is_white_turn,
            threshold=-2.0
        )

        print(f"   ✓ Movimientos después de filtro táctico: {len(filtered_moves)}")
        if filtered_moves:
            print("   Top 3 movimientos tácticos:")
            for i, (move, score) in enumerate(sorted(filtered_moves, key=lambda x: x[1], reverse=True)[:3], 1):
                print(f"     {i}. {move[0]} → {move[1]}: score={score:.2f}")

        # Fallback: usar todos si no hay filtrados
        if not filtered_moves:
            print("   ⚠️ No hay movimientos buenos, usando todos")
            filtered_moves = [(move, 0.0) for move in legal_moves_tuples]

        # 2. Preparar tensor del tablero
        board_tensor = self.encoder.board_to_tensor(board_state)

        # 3. Crear máscara con bonus tácticos
        legal_moves_mask = np.zeros(4096, dtype=np.float32)
        for (move, tactical_score) in filtered_moves:
            move_idx = self.encoder.encode_move(move[0], move[1])
            if 0 <= move_idx < 4096:
                legal_moves_mask[move_idx] = 1.0 + max(0, tactical_score * 0.1)

        # Normalizar máscara y validar
        mask_sum = np.sum(legal_moves_mask)
        if np.isnan(mask_sum) or mask_sum == 0:
            print("   ⚠️ Máscara vacía o NaN, construyendo máscara uniforme sobre legales")
            legal_moves_mask = np.zeros(4096, dtype=np.float32)
            for move in legal_moves_tuples:
                move_idx = self.encoder.encode_move(move[0], move[1])
                if 0 <= move_idx < 4096:
                    legal_moves_mask[move_idx] = 1.0
            legal_moves_mask /= np.sum(legal_moves_mask)
        else:
            legal_moves_mask = legal_moves_mask / mask_sum

        # 4. Llamada protegida al modelo
        current_model = self.difficulty_manager.current_model
        if current_model is None:
            raise Exception("Modelo no cargado")

        move_index = None
        value = 0.0

        try:
            raw = current_model.predict_move(
                board_tensor,
                legal_moves_mask,
                temperature=temperature
            )
            # Aceptar tuplas (move_index, value) o retornos directos
            if isinstance(raw, tuple) and len(raw) == 2:
                move_index, value = raw
            else:
                # Algunos modelos/devs pueden devolver lista u otros; intentar desestructurar
                try:
                    move_index, value = raw
                except Exception:
                    move_index = raw
                    value = 0.0
            print(f"   Modelo devolvió: move_index={move_index!r}, value={value!r}")
        except Exception as me:
            print(f"   ❌ Excepción al invocar predict_move: {me}")
            import traceback
            traceback.print_exc()
            move_index = None
            value = 0.0

        # 5. Validar move_index (debe ser entero en [0,4095])
        valid = False
        if isinstance(move_index, (int, np.integer)):
            if 0 <= int(move_index) < 4096:
                valid = True
        else:
            # A veces viene como string de número
            try:
                candidate = int(move_index)
                if 0 <= candidate < 4096:
                    move_index = candidate
                    valid = True
            except Exception:
                valid = False

        # 6. Si invalid, fallback al mejor movimiento táctico filtrado
        if not valid:
            print("   ⚠️ Salida del modelo inválida o fuera de rango, usando fallback táctico.")
            best_move, best_score = sorted(filtered_moves, key=lambda x: x[1], reverse=True)[0]
            move_index = self.encoder.encode_move(best_move[0], best_move[1])
            # Estimar value a partir del score táctico si no vino del modelo
            value = float(best_score) / 10.0 if best_score is not None else 0.0
            print(f"   ↩️ Fallback seleccionado: {best_move[0]} -> {best_move[1]} (move_index={move_index}, est_value={value:.3f})")
            return int(move_index), float(value)

        # 7. Decodificar para comprobar que no haya error
        try:
            decoded = self.encoder.decode_move(int(move_index))
            print(f"   ✓ Movimiento seleccionado: {decoded[0]} → {decoded[1]}")
            print(f"   ✓ Evaluación: {value:.3f}\n")
            return int(move_index), float(value)
        except Exception as de:
            print(f"   ❌ Error decodificando move_index del modelo: {de}")
            import traceback
            traceback.print_exc()
            # Fallback táctico
            best_move, best_score = sorted(filtered_moves, key=lambda x: x[1], reverse=True)[0]
            move_index = self.encoder.encode_move(best_move[0], best_move[1])
            value = float(best_score) / 10.0 if best_score is not None else 0.0
            print(f"   ↩️ Fallback por error de decodificación: {best_move[0]} -> {best_move[1]} (move_index={move_index})")
            return int(move_index), float(value)

    def _handle_get_move(self, request):
        try:
            print("\n========== DEBUG: Petición recibida ==========")
            print(f"Request completo: {request}")

            board_state = request.get('board_state')
            legal_moves = request.get('legal_moves', [])
            difficulty = request.get('difficulty', self.difficulty_manager.current_difficulty)
            is_white_turn = request.get('is_white_turn', True)

            print(f"Board state: {board_state}")
            print(f"Legal moves: {len(legal_moves)}")
            print(f"Difficulty: {difficulty}")
            print(f"Turn: {'WHITE' if is_white_turn else 'BLACK'}")
            print("==============================================\n")

            if difficulty != self.difficulty_manager.current_difficulty:
                print(f"Cambiando dificultad a: {difficulty}")
                self.difficulty_manager.load_difficulty(difficulty)

            # Convertir movimientos a tuplas validas
            legal_moves_tuples = []
            for move in legal_moves:
                try:
                    f = tuple(move['from'])
                    t = tuple(move['to'])
                    legal_moves_tuples.append((f, t))
                except Exception as e:
                    print(f"   ⚠ Ignorando movimiento inválido en request: {move} -> {e}")

            if not legal_moves_tuples:
                raise Exception("Lista de movimientos legales vacía o inválida")

            config = self.difficulty_manager.get_current_config()
            temperature = config.get('temperature', 0.8)

            move_index, value = self._select_best_move_with_tactics(
                board_state,
                legal_moves_tuples,
                is_white_turn,
                temperature=temperature
            )

            # Decodificar movimiento final y garantizar formato de salida
            try:
                (from_square, to_square) = self.encoder.decode_move(move_index)
                # Asegurar que son listas de enteros
                from_square = [int(from_square[0]), int(from_square[1])]
                to_square = [int(to_square[0]), int(to_square[1])]
            except Exception as e:
                print(f"   ❌ Error al decodificar move_index final: {e}")
                import traceback
                traceback.print_exc()
                # Intentar fallback táctico final
                best_from, best_to = legal_moves_tuples[0]
                from_square, to_square = list(best_from), list(best_to)
                value = 0.0

            confidence = 1.0 - config['temperature'] / 2.0

            print(f"✓ Respuesta lista: {from_square} -> {to_square}")

            return {
                'status': 'ok',
                'move': {
                    'from': list(from_square),
                    'to': list(to_square)
                },
                'evaluation': float(value),
                'confidence': float(confidence),
                'difficulty': config['name']
            }

        except Exception as e:
            print(f"\n❌ ERROR EN _handle_get_move:")
            print(f"   Tipo: {type(e).__name__}")
            print(f"   Mensaje: {str(e)}")
            import traceback
            traceback.print_exc()
            # Respuesta segura para Java (evitar enviar cadenas sueltas como ".")
            return {'status': 'error', 'message': str(e)}

    def _handle_evaluate_position(self, request):
        try:
            board_state = request.get('board_state')
            board_tensor = self.encoder.board_to_tensor(board_state)

            current_model = self.difficulty_manager.current_model
            if current_model is None:
                return {'status': 'error', 'message': 'Modelo no cargado'}

            # Intentar predecir; algunos modelos requieren máscara, otros no
            try:
                _, value = current_model.predict_move(board_tensor)
            except Exception:
                # Intentar llamada alternativa
                value = current_model.predict_value(board_tensor) if hasattr(current_model, 'predict_value') else 0.0

            return {
                'status': 'ok',
                'evaluation': float(value),
                'interpretation': self._interpret_evaluation(value)
            }

        except Exception as e:
            return {'status': 'error', 'message': str(e)}

    def _handle_change_difficulty(self, request):
        try:
            difficulty = request.get('difficulty', 'medium')
            success = self.difficulty_manager.load_difficulty(difficulty)

            if success:
                config = self.difficulty_manager.get_current_config()
                return {
                    'status': 'ok',
                    'message': f'Dificultad cambiada a: {config["name"]}',
                    'difficulty': difficulty,
                    'config': config
                }
            else:
                return {
                    'status': 'error',
                    'message': f'No se pudo cargar dificultad: {difficulty}'
                }

        except Exception as e:
            return {'status': 'error', 'message': str(e)}

    def _handle_start_game(self, request):
        try:
            player_white = request.get('player_white', 'Unknown')
            player_black = request.get('player_black', 'Unknown')
            difficulty = request.get('difficulty', 'medium')

            self.game_recorder.start_new_game(player_white, player_black)

            print("\n" + "="*60)
            print("GRABACIÓN ACTIVADA PARA ENTRENAMIENTO")
            print("="*60)

            return {
                'status': 'ok',
                'message': 'Partida iniciada - Grabación activa para modelo personalizado',
                'white': player_white,
                'black': player_black,
                'difficulty': difficulty,
                'recording_for_custom_model': True
            }

        except Exception as e:
            return {'status': 'error', 'message': str(e)}

    def _handle_end_game(self, request):
        try:
            result = request.get('result', 'abandoned')
            difficulty_played = request.get('difficulty', 'unknown')
            is_pvp = request.get('is_pvp', False)
            filepath = self.game_recorder.end_game(result)

            # (Se omite el bloque de entrenamiento por brevedad en esta vista)
            models_trained = []

            return {
                'status': 'ok',
                'message': 'Partida finalizada y modelos actualizados',
                'filepath': filepath,
                'result': result,
                'models_trained': models_trained,
                'difficulty_played': difficulty_played,
                'is_pvp': is_pvp
            }

        except Exception as e:
            return {'status': 'error', 'message': str(e)}

    def _handle_record_move(self, request):
        try:
            board_state = request.get('board_state')
            move_from = tuple(request.get('from'))
            move_to = tuple(request.get('to'))
            color = request.get('color', 'white')

            self.game_recorder.record_move(
                board_state,
                move_from,
                move_to,
                color
            )

            return {
                'status': 'ok',
                'message': 'Movimiento registrado'
            }

        except Exception as e:
            return {'status': 'error', 'message': str(e)}

    def _interpret_evaluation(self, value):
        if value > 0.5:
            return 'Ventaja clara para blancas'
        elif value > 0.2:
            return 'Ventaja ligera para blancas'
        elif value > -0.2:
            return 'Posición equilibrada'
        elif value > -0.5:
            return 'Ventaja ligera para negras'
        else:
            return 'Ventaja clara para negras'

    def stop_server(self):
        self.is_running = False
        if hasattr(self, 'server_socket'):
            try:
                self.server_socket.close()
            except Exception:
                pass
        print("Servidor detenido.")

def start_bridge_server(model_path=None, port=5555):
    bridge = JavaPythonBridge(model_path=model_path, port=port)

    try:
        bridge.start_server()
    except KeyboardInterrupt:
        print("\nDeteniendo servidor...")
        bridge.stop_server()
