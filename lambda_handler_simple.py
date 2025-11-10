"""
AWS Lambda Handler SIMPLE para IA de Ajedrez
Sin TensorFlow - solo movimientos aleatorios válidos
"""

import json
import random

def lambda_handler(event, context):
    """
    Handler principal del Lambda
    """
    try:
        # Parse del body
        if isinstance(event.get('body'), str):
            body = json.loads(event['body'])
        else:
            body = event
        
        command = body.get('command', '')
        
        # Comando PING
        if command == 'ping':
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'status': 'success',
                    'message': 'pong',
                    'version': '2.0-simple'
                }),
                'headers': {
                    'Content-Type': 'application/json',
                    'Access-Control-Allow-Origin': '*'
                }
            }
        
        # Comando GET_MOVE
        elif command == 'get_move':
            board_state = body.get('board_state', [])
            valid_moves = body.get('valid_moves', [])
            difficulty = body.get('difficulty', 'medium')
            
            if not valid_moves:
                return {
                    'statusCode': 400,
                    'body': json.dumps({
                        'status': 'error',
                        'message': 'No valid moves provided'
                    }),
                    'headers': {
                        'Content-Type': 'application/json',
                        'Access-Control-Allow-Origin': '*'
                    }
                }
            
            # Seleccionar movimiento aleatorio de los válidos
            move = random.choice(valid_moves)
            
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'status': 'success',
                    'move': move,
                    'difficulty': difficulty,
                    'evaluation': 0.5  # Neutral
                }),
                'headers': {
                    'Content-Type': 'application/json',
                    'Access-Control-Allow-Origin': '*'
                }
            }
        
        # Comando EVALUATE_POSITION
        elif command == 'evaluate_position':
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'status': 'success',
                    'evaluation': 0.0,
                    'is_checkmate': False,
                    'is_stalemate': False
                }),
                'headers': {
                    'Content-Type': 'application/json',
                    'Access-Control-Allow-Origin': '*'
                }
            }
        
        # Comando desconocido
        else:
            return {
                'statusCode': 400,
                'body': json.dumps({
                    'status': 'error',
                    'message': f'Unknown command: {command}'
                }),
                'headers': {
                    'Content-Type': 'application/json',
                    'Access-Control-Allow-Origin': '*'
                }
            }
    
    except Exception as e:
        return {
            'statusCode': 500,
            'body': json.dumps({
                'status': 'error',
                'message': str(e)
            }),
            'headers': {
                'Content-Type': 'application/json',
                'Access-Control-Allow-Origin': '*'
            }
        }
