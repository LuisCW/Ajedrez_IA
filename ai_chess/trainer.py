"""
Sistema de entrenamiento de la IA
Entrena la red neuronal con las partidas grabadas
"""

import tensorflow as tf
from tensorflow import keras
import numpy as np
import os
from datetime import datetime

class ChessTrainer:
    """
    Entrena la red neuronal con datos de partidas humanas
    """
    
    def __init__(self, model, game_recorder):
        """
        Inicializa el entrenador
        
        Args:
            model: Instancia de ChessNeuralNetwork
            game_recorder: Instancia de GameRecorder
        """
        self.model = model
        self.game_recorder = game_recorder
        self.training_history = []
        self.checkpoint_dir = 'model_checkpoints'
        self._ensure_checkpoint_dir()
    
    def _ensure_checkpoint_dir(self):
        """Crea directorio de checkpoints si no existe"""
        if not os.path.exists(self.checkpoint_dir):
            os.makedirs(self.checkpoint_dir)
    
    def train(self, epochs=50, batch_size=32, validation_split=0.2, save_checkpoints=True):
        """
        Entrena el modelo con las partidas guardadas
        
        Args:
            epochs: Número de épocas de entrenamiento
            batch_size: Tamaño del lote
            validation_split: Proporción de datos para validación
            save_checkpoints: Si guardar checkpoints durante entrenamiento
            
        Returns:
            Historia del entrenamiento
        """
        print("=" * 60)
        print("INICIANDO ENTRENAMIENTO")
        print("=" * 60)
        
        # Cargar datos de entrenamiento
        print("\nCargando datos de partidas...")
        X, y_policy, y_value = self.game_recorder.get_training_data()
        
        if len(X) == 0:
            print("Error: No hay datos de entrenamiento. Juega algunas partidas primero.")
            return None
        
        print(f"Datos cargados: {len(X)} posiciones")
        print(f"Forma de entrada: {X.shape}")
        print(f"Forma de salida (política): {y_policy.shape}")
        print(f"Forma de salida (valor): {y_value.shape}")
        
        # Callbacks
        callbacks = [
            keras.callbacks.EarlyStopping(
                monitor='val_loss',
                patience=10,
                restore_best_weights=True,
                verbose=1
            ),
            keras.callbacks.ReduceLROnPlateau(
                monitor='val_loss',
                factor=0.5,
                patience=5,
                min_lr=1e-7,
                verbose=1
            ),
            keras.callbacks.TensorBoard(
                log_dir=f'logs/{datetime.now().strftime("%Y%m%d-%H%M%S")}',
                histogram_freq=1
            )
        ]
        
        if save_checkpoints:
            checkpoint_path = os.path.join(
                self.checkpoint_dir,
                f'checkpoint_{{epoch:02d}}_{{val_loss:.4f}}.keras'
            )
            callbacks.append(
                keras.callbacks.ModelCheckpoint(
                    checkpoint_path,
                    monitor='val_loss',
                    save_best_only=True,
                    verbose=1
                )
            )
        
        # Entrenar
        print(f"\nEntrenando por {epochs} épocas...")
        print("-" * 60)
        
        history = self.model.model.fit(
            X,
            {'policy_output': y_policy, 'value_output': y_value},
            epochs=epochs,
            batch_size=batch_size,
            validation_split=validation_split,
            callbacks=callbacks,
            verbose=1
        )
        
        self.training_history.append(history.history)
        
        print("\n" + "=" * 60)
        print("ENTRENAMIENTO COMPLETADO")
        print("=" * 60)
        
        return history
    
    def train_incremental(self, new_games, epochs=10, batch_size=32):
        """
        Entrenamiento incremental con nuevas partidas
        Útil para aprendizaje continuo sin reentrenar desde cero
        
        Args:
            new_games: Lista de nuevas partidas
            epochs: Número de épocas
            batch_size: Tamaño del lote
        """
        print(f"Entrenamiento incremental con {len(new_games)} nuevas partidas...")
        
        X, y_policy, y_value = self.game_recorder.get_training_data(new_games)
        
        if len(X) == 0:
            print("No hay datos nuevos para entrenar.")
            return
        
        history = self.model.model.fit(
            X,
            {'policy_output': y_policy, 'value_output': y_value},
            epochs=epochs,
            batch_size=batch_size,
            verbose=1
        )
        
        print("Entrenamiento incremental completado.")
        return history
    
    def evaluate(self, test_games=None):
        """
        Evalúa el modelo con partidas de prueba
        
        Args:
            test_games: Lista de partidas para evaluación (si None, usa validación)
        """
        print("\nEvaluando modelo...")
        
        if test_games is None:
            # Usar últimas partidas como test
            all_games = self.game_recorder.load_all_games()
            test_size = max(1, len(all_games) // 5)  # 20% para test
            test_games = all_games[-test_size:]
        
        X_test, y_policy_test, y_value_test = self.game_recorder.get_training_data(test_games)
        
        if len(X_test) == 0:
            print("No hay datos de prueba.")
            return
        
        results = self.model.model.evaluate(
            X_test,
            {'policy_output': y_policy_test, 'value_output': y_value_test},
            verbose=1
        )
        
        print("\nResultados de evaluación:")
        for metric_name, value in zip(self.model.model.metrics_names, results):
            print(f"  {metric_name}: {value:.4f}")
        
        return results
    
    def save_trained_model(self, filename=None):
        """
        Guarda el modelo entrenado
        
        Args:
            filename: Nombre del archivo (si None, genera automáticamente)
        """
        if filename is None:
            timestamp = datetime.now().strftime('%Y%m%d_%H%M%S')
            filename = f'chess_ai_model_{timestamp}.keras'
        
        filepath = os.path.join('trained_models', filename)
        
        # Crear directorio si no existe
        os.makedirs('trained_models', exist_ok=True)
        
        self.model.save_model(filepath)
        print(f"Modelo entrenado guardado: {filepath}")
        
        return filepath
    
    def plot_training_history(self, history=None):
        """
        Grafica el historial de entrenamiento
        
        Args:
            history: Historia de keras.callbacks.History (usa la última si None)
        """
        try:
            import matplotlib.pyplot as plt
            
            if history is None and self.training_history:
                history = self.training_history[-1]
            elif history is not None:
                history = history.history
            else:
                print("No hay historial de entrenamiento para graficar.")
                return
            
            fig, axes = plt.subplots(2, 2, figsize=(12, 10))
            
            # Loss total
            axes[0, 0].plot(history['loss'], label='Entrenamiento')
            axes[0, 0].plot(history['val_loss'], label='Validación')
            axes[0, 0].set_title('Pérdida Total')
            axes[0, 0].set_xlabel('Época')
            axes[0, 0].set_ylabel('Pérdida')
            axes[0, 0].legend()
            axes[0, 0].grid(True)
            
            # Precisión de política
            axes[0, 1].plot(history['policy_output_accuracy'], label='Entrenamiento')
            axes[0, 1].plot(history['val_policy_output_accuracy'], label='Validación')
            axes[0, 1].set_title('Precisión de Política')
            axes[0, 1].set_xlabel('Época')
            axes[0, 1].set_ylabel('Precisión')
            axes[0, 1].legend()
            axes[0, 1].grid(True)
            
            # Loss de valor
            axes[1, 0].plot(history['value_output_loss'], label='Entrenamiento')
            axes[1, 0].plot(history['val_value_output_loss'], label='Validación')
            axes[1, 0].set_title('Pérdida de Valor')
            axes[1, 0].set_xlabel('Época')
            axes[1, 0].set_ylabel('Pérdida')
            axes[1, 0].legend()
            axes[1, 0].grid(True)
            
            # MAE de valor
            axes[1, 1].plot(history['value_output_mae'], label='Entrenamiento')
            axes[1, 1].plot(history['val_value_output_mae'], label='Validación')
            axes[1, 1].set_title('Error Absoluto Medio (Valor)')
            axes[1, 1].set_xlabel('Época')
            axes[1, 1].set_ylabel('MAE')
            axes[1, 1].legend()
            axes[1, 1].grid(True)
            
            plt.tight_layout()
            
            # Guardar gráfica
            plot_path = 'training_plots'
            os.makedirs(plot_path, exist_ok=True)
            timestamp = datetime.now().strftime('%Y%m%d_%H%M%S')
            filename = os.path.join(plot_path, f'training_history_{timestamp}.png')
            plt.savefig(filename, dpi=300, bbox_inches='tight')
            print(f"Gráfica guardada: {filename}")
            
            plt.show()
            
        except ImportError:
            print("matplotlib no está instalado. Instala con: pip install matplotlib")
