"""
Cliente para conectar Java con AWS Lambda
Reemplaza la conexión socket local por HTTP requests a Lambda
"""

import requests
import json
from typing import Dict, Any, Optional

class AWSLambdaClient:
    """
    Cliente que se comunica con AWS Lambda en lugar de servidor local
    """
    
    def __init__(self, lambda_url: str, timeout: int = 30):
        """
        Inicializa el cliente Lambda
        
        Args:
            lambda_url: URL del endpoint Lambda
            timeout: Timeout para requests en segundos
        """
        self.lambda_url = lambda_url.rstrip('/')
        self.timeout = timeout
        self.session = requests.Session()
        
    def invoke(self, command: str, **kwargs) -> Dict[str, Any]:
        """
        Invoca la función Lambda con un comando
        
        Args:
            command: Comando a ejecutar (get_move, evaluate_position, etc.)
            **kwargs: Parámetros adicionales del comando
            
        Returns:
            Respuesta de Lambda como diccionario
        """
        payload = {
            'command': command,
            **kwargs
        }
        
        try:
            response = self.session.post(
                self.lambda_url,
                json=payload,
                timeout=self.timeout,
                headers={'Content-Type': 'application/json'}
            )
            
            response.raise_for_status()
            return response.json()
            
        except requests.exceptions.Timeout:
            return {
                'status': 'error',
                'message': 'Lambda timeout - la IA tardó demasiado'
            }
        except requests.exceptions.RequestException as e:
            return {
                'status': 'error',
                'message': f'Error de conexión con Lambda: {str(e)}'
            }
    
    def get_move(self, board_state, legal_moves, difficulty='medium', is_white_turn=True) -> Dict[str, Any]:
        """
        Solicita un movimiento a la IA
        """
        return self.invoke(
            'get_move',
            board_state=board_state,
            legal_moves=legal_moves,
            difficulty=difficulty,
            is_white_turn=is_white_turn
        )
    
    def evaluate_position(self, board_state, difficulty='medium') -> Dict[str, Any]:
        """
        Evalúa una posición del tablero
        """
        return self.invoke(
            'evaluate_position',
            board_state=board_state,
            difficulty=difficulty
        )
    
    def ping(self) -> bool:
        """
        Verifica que Lambda esté disponible
        
        Returns:
            True si Lambda responde correctamente
        """
        try:
            response = self.invoke('ping')
            return response.get('status') == 'ok'
        except Exception:
            return False

# Ejemplo de uso
if __name__ == '__main__':
    # Leer URL de Lambda desde archivo .env.lambda
    import os
    
    lambda_url = os.getenv('LAMBDA_URL')
    
    if not lambda_url:
        try:
            with open('.env.lambda', 'r') as f:
                for line in f:
                    if line.startswith('LAMBDA_URL='):
                        lambda_url = line.split('=')[1].strip()
                        break
        except FileNotFoundError:
            print("❌ No se encontró archivo .env.lambda")
            print("   Ejecuta primero: .\\deploy_aws_lambda.ps1")
            exit(1)
    
    if not lambda_url:
        print("❌ URL de Lambda no configurada")
        exit(1)
    
    print(f"🔗 Conectando a: {lambda_url}")
    client = AWSLambdaClient(lambda_url)
    
    # Probar ping
    print("\n📡 Probando conexión...")
    if client.ping():
        print("✅ Lambda respondió correctamente")
        
        # Probar evaluación de posición inicial
        print("\n🎯 Probando evaluación de posición...")
        initial_board = [
            ['r', 'n', 'b', 'q', 'k', 'b', 'n', 'r'],
            ['p', 'p', 'p', 'p', 'p', 'p', 'p', 'p'],
            ['.', '.', '.', '.', '.', '.', '.', '.'],
            ['.', '.', '.', '.', '.', '.', '.', '.'],
            ['.', '.', '.', '.', '.', '.', '.', '.'],
            ['.', '.', '.', '.', '.', '.', '.', '.'],
            ['P', 'P', 'P', 'P', 'P', 'P', 'P', 'P'],
            ['R', 'N', 'B', 'Q', 'K', 'B', 'N', 'R']
        ]
        
        result = client.evaluate_position(initial_board, difficulty='medium')
        if result['status'] == 'ok':
            print(f"✅ Evaluación: {result['evaluation']:.3f}")
        else:
            print(f"❌ Error: {result['message']}")
        
    else:
        print("❌ Lambda no responde")
        print("   Verifica:")
        print("   1. URL es correcta")
        print("   2. Lambda está desplegada")
        print("   3. Tienes conexión a Internet")
