"""
Red Neuronal para la IA de Ajedrez
Usa una arquitectura CNN para evaluar posiciones y predecir movimientos
"""

import tensorflow as tf
from tensorflow import keras
from tensorflow.keras import layers
import numpy as np

class ChessNeuralNetwork:
    """
    Red neuronal convolucional para jugar ajedrez
    Aprende de las partidas humanas para predecir movimientos
    """
    
    def __init__(self, input_shape=(8, 8, 14), num_filters=256, num_residual_blocks=10):
        """
        Inicializa la red neuronal
        
        Args:
            input_shape: Forma de entrada (8x8x14 por defecto)
            num_filters: Número de filtros en capas convolucionales
            num_residual_blocks: Número de bloques residuales
        """
        self.input_shape = input_shape
        self.num_filters = num_filters
        self.num_residual_blocks = num_residual_blocks
        self.model = None
        
    def build_model(self):
        """
        Construye la arquitectura de la red neuronal
        Inspirada en AlphaZero pero adaptada para aprendizaje supervisado
        """
        inputs = keras.Input(shape=self.input_shape, name='board_input')
        
        # Capa convolucional inicial
        x = layers.Conv2D(
            self.num_filters,
            kernel_size=3,
            padding='same',
            activation='relu',
            name='initial_conv'
        )(inputs)
        x = layers.BatchNormalization()(x)
        
        # Bloques residuales
        for i in range(self.num_residual_blocks):
            x = self._residual_block(x, self.num_filters, name=f'residual_{i}')
        
        # Cabeza de política (predice movimientos)
        policy = layers.Conv2D(2, kernel_size=1, padding='same', activation='relu')(x)
        policy = layers.BatchNormalization()(policy)
        policy = layers.Flatten()(policy)
        policy = layers.Dense(4096, activation='softmax', name='policy_output')(policy)
        
        # Cabeza de valor (evalúa posición)
        value = layers.Conv2D(1, kernel_size=1, padding='same', activation='relu')(x)
        value = layers.BatchNormalization()(value)
        value = layers.Flatten()(value)
        value = layers.Dense(256, activation='relu')(value)
        value = layers.Dense(1, activation='tanh', name='value_output')(value)
        
        # Modelo completo con dos salidas
        self.model = keras.Model(
            inputs=inputs,
            outputs=[policy, value],
            name='ChessNeuralNetwork'
        )
        
        return self.model
    
    def _residual_block(self, x, filters, name='residual'):
        """
        Bloque residual (inspirado en ResNet)
        """
        shortcut = x
        
        x = layers.Conv2D(filters, kernel_size=3, padding='same', name=f'{name}_conv1')(x)
        x = layers.BatchNormalization(name=f'{name}_bn1')(x)
        x = layers.Activation('relu', name=f'{name}_relu1')(x)
        
        x = layers.Conv2D(filters, kernel_size=3, padding='same', name=f'{name}_conv2')(x)
        x = layers.BatchNormalization(name=f'{name}_bn2')(x)
        
        x = layers.Add(name=f'{name}_add')([x, shortcut])
        x = layers.Activation('relu', name=f'{name}_relu2')(x)
        
        return x
    
    def compile_model(self, learning_rate=0.001):
        """
        Compila el modelo con optimizador y funciones de pérdida
        """
        if self.model is None:
            self.build_model()
        
        self.model.compile(
            optimizer=keras.optimizers.Adam(learning_rate=learning_rate),
            loss={
                'policy_output': 'categorical_crossentropy',
                'value_output': 'mse'
            },
            loss_weights={
                'policy_output': 1.0,
                'value_output': 0.5
            },
            metrics={
                'policy_output': ['accuracy', 'top_k_categorical_accuracy'],
                'value_output': ['mae']
            }
        )
        
        return self.model
    
    def predict_move(self, board_tensor, legal_moves_mask=None, temperature=1.0):
        """
        Predice el mejor movimiento dado un estado del tablero
        
        Args:
            board_tensor: Tensor del tablero (8x8x14)
            legal_moves_mask: Máscara de movimientos legales (4096,)
            temperature: Temperatura para el muestreo (mayor = más aleatorio)
            
        Returns:
            move_index: Índice del movimiento seleccionado
            value: Evaluación de la posición (-1 a 1)
        """
        if len(board_tensor.shape) == 3:
            board_tensor = np.expand_dims(board_tensor, axis=0)
        
        policy, value = self.model.predict(board_tensor, verbose=0)
        policy = policy[0]  # Remover dimensión de batch
        value = value[0][0]
        
        # Aplicar máscara de movimientos legales
        if legal_moves_mask is not None:
            policy = policy * legal_moves_mask
            policy = policy / np.sum(policy)  # Renormalizar
        
        # Aplicar temperatura
        if temperature != 1.0:
            policy = np.power(policy, 1.0 / temperature)
            policy = policy / np.sum(policy)
        
        # Seleccionar movimiento
        move_index = np.random.choice(len(policy), p=policy)
        
        return move_index, value
    
    def save_model(self, filepath):
        """Guarda el modelo entrenado"""
        self.model.save(filepath)
        print(f"Modelo guardado en: {filepath}")
    
    def load_model(self, filepath):
        """Carga un modelo previamente entrenado"""
        self.model = keras.models.load_model(filepath)
        print(f"Modelo cargado desde: {filepath}")
        return self.model
    
    def get_model_summary(self):
        """Muestra resumen del modelo"""
        if self.model is None:
            self.build_model()
        return self.model.summary()
