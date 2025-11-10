"""
AWS Lambda Handler para IA de Ajedrez
Recibe peticiones HTTP y devuelve movimientos de la IA
"""

import json
import os
import boto3
from io import BytesIO
import numpy as np

# Importaciones locales
from ai_chess.board_representation import ChessBoardEncoder
from ai_chess.neural_network import ChessNeuralNetwork
from ai_chess.difficulty_manager import DifficultyManager
from ai_chess.tactical_evaluator import TacticalEvaluator

# Cliente S3 para descargar modelos
s3_client = boto3.client('s3')

# Variables globales para cache de modelos
MODELS_BUCKET = os.environ.get('MODELS_BUCKET', 'ajedrez-ia-models')
difficulty_manager = None
encoder = ChessBoardEncoder()

def load_model_from_s3(difficulty='medium'):
    """
    Descarga y carga el modelo desde S3
    """
    global difficulty_manager
    
    if difficulty_manager is None:
        difficulty_manager = DifficultyManager()
    
    model_key = f"models/chess_ai_{difficulty}.keras"
    
    try:
        # Descargar modelo desde S3
        response = s3_client.get_object(Bucket=MODELS_BUCKET, Key=model_key)
        model_bytes = response['Body'].read()
        
        # Cargar modelo en memoria
        model_file = BytesIO(model_bytes)
        difficulty_manager.load_difficulty_from_bytes(model_file, difficulty)
        
        print(f"✓ Modelo {difficulty} cargado desde S3")
        return True
        
    except Exception as e:
        print(f"❌ Error cargando modelo {difficulty}: {e}")
        return False

def select_best_move_with_tactics(board_state, legal_moves_tuples, is_white_turn, temperature=0.8):
    """
    Selecciona el mejor movimiento usando evaluación táctica + red neuronal
    """
    print(f"\n🎯 Lambda: Evaluando {len(legal_moves_tuples)} movimientos")
    
    # 1. Filtrar movimientos con evaluación táctica
    filtered_moves = TacticalEvaluator.filter_bad_moves(
        board_state,
        legal_moves_tuples,
        is_white_turn,
        threshold=-2.0
    )
    
    if not filtered_moves:
        filtered_moves = [(move, 0.0) for move in legal_moves_tuples]
    
    # 2. Preparar tensor del tablero
    board_tensor = encoder.board_to_tensor(board_state)
    
    # 3. Crear máscara con bonus tácticos
    legal_moves_mask = np.zeros(4096, dtype=np.float32)
    for (move, tactical_score) in filtered_moves:
        move_idx = encoder.encode_move(move[0], move[1])
        if 0 <= move_idx < 4096:
            legal_moves_mask[move_idx] = 1.0 + max(0, tactical_score * 0.1)
    
    mask_sum = np.sum(legal_moves_mask)
    if np.isnan(mask_sum) or mask_sum == 0:
        legal_moves_mask = np.zeros(4096, dtype=np.float32)
        for move in legal_moves_tuples:
            move_idx = encoder.encode_move(move[0], move[1])
            if 0 <= move_idx < 4096:
                legal_moves_mask[move_idx] = 1.0
        legal_moves_mask /= np.sum(legal_moves_mask)
    else:
        legal_moves_mask = legal_moves_mask / mask_sum
    
    # 4. Predicción con el modelo
    current_model = difficulty_manager.current_model
    if current_model is None:
        raise Exception("Modelo no cargado en Lambda")
    
    try:
        raw = current_model.predict_move(board_tensor, legal_moves_mask, temperature=temperature)
        if isinstance(raw, tuple) and len(raw) == 2:
            move_index, value = raw
        else:
            move_index = raw
            value = 0.0
    except Exception as e:
        print(f"❌ Error en predict_move: {e}")
        # Fallback táctico
        best_move, best_score = sorted(filtered_moves, key=lambda x: x[1], reverse=True)[0]
        move_index = encoder.encode_move(best_move[0], best_move[1])
        value = float(best_score) / 10.0
    
    # 5. Validar y decodificar
    if not isinstance(move_index, (int, np.integer)) or not (0 <= int(move_index) < 4096):
        best_move, best_score = sorted(filtered_moves, key=lambda x: x[1], reverse=True)[0]
        move_index = encoder.encode_move(best_move[0], best_move[1])
        value = float(best_score) / 10.0
    
    from_square, to_square = encoder.decode_move(int(move_index))
    print(f"✓ Lambda: Movimiento seleccionado: {from_square} → {to_square}")
    
    return int(move_index), float(value), from_square, to_square

def lambda_handler(event, context):
    """
    Handler principal de AWS Lambda
    
    Estructura del evento esperado:
    {
        "command": "get_move",
        "board_state": [[...], ...],
        "legal_moves": [{"from": [0,0], "to": [0,1]}, ...],
        "difficulty": "medium",
        "is_white_turn": true
    }
    """
    
    try:
        print(f"🚀 Lambda invocada: {event.get('command', 'unknown')}")
        
        # Parsear el cuerpo si viene de API Gateway
        if 'body' in event:
            body = json.loads(event['body']) if isinstance(event['body'], str) else event['body']
        else:
            body = event
        
        command = body.get('command', 'get_move')
        
        # Comandos disponibles
        if command == 'get_move':
            return handle_get_move(body)
        
        elif command == 'evaluate_position':
            return handle_evaluate_position(body)
        
        elif command == 'ping':
            return {
                'statusCode': 200,
                'headers': {'Content-Type': 'application/json'},
                'body': json.dumps({
                    'status': 'ok',
                    'message': 'Lambda Chess AI Online',
                    'version': '2.0'
                })
            }
        
        else:
            return {
                'statusCode': 400,
                'headers': {'Content-Type': 'application/json'},
                'body': json.dumps({
                    'status': 'error',
                    'message': f'Comando desconocido: {command}'
                })
            }
    
    except Exception as e:
        print(f"❌ Error en lambda_handler: {e}")
        import traceback
        traceback.print_exc()
        
        return {
            'statusCode': 500,
            'headers': {'Content-Type': 'application/json'},
            'body': json.dumps({
                'status': 'error',
                'message': str(e)
            })
        }

def handle_get_move(body):
    """
    Maneja petición de movimiento de IA
    """
    try:
        board_state = body.get('board_state')
        legal_moves = body.get('legal_moves', [])
        difficulty = body.get('difficulty', 'medium')
        is_white_turn = body.get('is_white_turn', True)
        
        # Cargar modelo si es necesario
        if difficulty_manager is None or difficulty_manager.current_difficulty != difficulty:
            load_model_from_s3(difficulty)
        
        # Convertir movimientos a tuplas
        legal_moves_tuples = []
        for move in legal_moves:
            try:
                f = tuple(move['from'])
                t = tuple(move['to'])
                legal_moves_tuples.append((f, t))
            except Exception as e:
                print(f"⚠ Movimiento inválido: {move}")
        
        if not legal_moves_tuples:
            raise Exception("No hay movimientos legales")
        
        # Obtener configuración de dificultad
        config = difficulty_manager.get_current_config()
        temperature = config.get('temperature', 0.8)
        
        # Seleccionar mejor movimiento
        move_index, value, from_square, to_square = select_best_move_with_tactics(
            board_state,
            legal_moves_tuples,
            is_white_turn,
            temperature=temperature
        )
        
        confidence = 1.0 - config['temperature'] / 2.0
        
        response_body = {
            'status': 'ok',
            'move': {
                'from': list(from_square),
                'to': list(to_square)
            },
            'evaluation': float(value),
            'confidence': float(confidence),
            'difficulty': config['name']
        }
        
        return {
            'statusCode': 200,
            'headers': {
                'Content-Type': 'application/json',
                'Access-Control-Allow-Origin': '*'  # CORS
            },
            'body': json.dumps(response_body)
        }
    
    except Exception as e:
        print(f"❌ Error en handle_get_move: {e}")
        import traceback
        traceback.print_exc()
        
        return {
            'statusCode': 500,
            'headers': {'Content-Type': 'application/json'},
            'body': json.dumps({
                'status': 'error',
                'message': str(e)
            })
        }

def handle_evaluate_position(body):
    """
    Evalúa una posición del tablero
    """
    try:
        board_state = body.get('board_state')
        difficulty = body.get('difficulty', 'medium')
        
        # Cargar modelo si es necesario
        if difficulty_manager is None or difficulty_manager.current_difficulty != difficulty:
            load_model_from_s3(difficulty)
        
        board_tensor = encoder.board_to_tensor(board_state)
        
        current_model = difficulty_manager.current_model
        try:
            _, value = current_model.predict_move(board_tensor)
        except Exception:
            value = 0.0
        
        response_body = {
            'status': 'ok',
            'evaluation': float(value),
            'difficulty': difficulty
        }
        
        return {
            'statusCode': 200,
            'headers': {
                'Content-Type': 'application/json',
                'Access-Control-Allow-Origin': '*'
            },
            'body': json.dumps(response_body)
        }
    
    except Exception as e:
        return {
            'statusCode': 500,
            'headers': {'Content-Type': 'application/json'},
            'body': json.dumps({
                'status': 'error',
                'message': str(e)
            })
        }
