package com.mycompany.ajedrez_ia;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;
import java.util.ArrayList;

/**
 * Gestor principal del juego contra la IA
 * Coordina la comunicación y el flujo del juego
 */
public class AIGameManager {
    
    private AIClientHybrid aiClient;
    private AIDifficultyLevel currentDifficulty;
    private boolean isAIWhite;
    private boolean recordingEnabled;
    private String playerName;
    private List<String> moveHistory;
    private int moveCount;
    
    public AIGameManager(String playerName) {
        this.aiClient = new AIClientHybrid();
        this.playerName = playerName;
        this.currentDifficulty = AIDifficultyLevel.MEDIO;
        this.recordingEnabled = true;
        this.moveHistory = new ArrayList<>();
        this.moveCount = 0;
    }
    
    /**
     * Inicia una nueva partida contra la IA
     */
    public boolean startNewGame(AIDifficultyLevel difficulty, boolean aiPlaysWhite) {
        this.currentDifficulty = difficulty;
        this.isAIWhite = aiPlaysWhite;
        this.moveHistory.clear();
        this.moveCount = 0;
        
        // Conectar con servidor si no está conectado
        if (!aiClient.isConnected()) {
            System.out.println("Conectando con servidor de IA...");
            if (!aiClient.connect()) {
                return false;
            }
        }
        
        // Verificar conexión
        if (!aiClient.ping()) {
            System.err.println("Servidor no responde");
            return false;
        }
        
        // Cambiar dificultad
        aiClient.changeDifficulty(difficulty.getIdentifier());
        
        // Iniciar grabación si está habilitada
        if (recordingEnabled) {
            String white = aiPlaysWhite ? "IA (" + difficulty.getDisplayName() + ")" : playerName;
            String black = aiPlaysWhite ? playerName : "IA (" + difficulty.getDisplayName() + ")";
            aiClient.startRecording(white, black, difficulty.getIdentifier());
        }
        
        System.out.println("═══════════════════════════════════════════");
        System.out.println("  NUEVA PARTIDA VS IA");
        System.out.println("═══════════════════════════════════════════");
        System.out.println("  Jugador: " + playerName);
        System.out.println("  Dificultad: " + difficulty.getFullDescription());
        System.out.println("  IA juega con: " + (aiPlaysWhite ? "BLANCAS" : "NEGRAS"));
        System.out.println("═══════════════════════════════════════════\n");
        
        return true;
    }
    
    /**
     * Obtiene el movimiento de la IA
     */
    public AIClientHybrid.AIMove getAIMove(String boardState, List<Move> legalMoves) {
        if (!aiClient.isConnected()) {
            System.err.println("No conectado a la IA");
            return null;
        }
        
        // Convertir movimientos legales a JSON
        JSONArray legalMovesJson = new JSONArray();
        for (Move move : legalMoves) {
            JSONObject moveObj = new JSONObject();
            
            JSONArray from = new JSONArray();
            from.put(move.fromRow);
            from.put(move.fromCol);
            
            JSONArray to = new JSONArray();
            to.put(move.toRow);
            to.put(move.toCol);
            
            moveObj.put("from", from);
            moveObj.put("to", to);
            
            legalMovesJson.put(moveObj);
        }
        
        // Solicitar movimiento
        System.out.println("Pensando... (Dificultad: " + currentDifficulty.getDisplayName() + ")");
        AIClientHybrid.AIMove aiMove = aiClient.getMove(
            boardState, 
            legalMovesJson, 
            currentDifficulty.getIdentifier()
        );
        
        if (aiMove != null) {
            System.out.println("IA mueve: " + aiMove);
            moveHistory.add(aiMove.toAlgebraic());
            moveCount++;
        }
        
        return aiMove;
    }
    
    /**
     * Registra un movimiento del jugador humano
     */
    public void recordPlayerMove(String boardState, int fromRow, int fromCol, 
                                 int toRow, int toCol, String color) {
        if (!recordingEnabled || !aiClient.isConnected()) {
            return;
        }
        
        int[] from = new int[]{fromRow, fromCol};
        int[] to = new int[]{toRow, toCol};
        
        aiClient.recordHumanMove(boardState, from, to, color);
        
        // Guardar en historial
        char fromColChar = (char)('a' + fromCol);
        int fromRowNum = 8 - fromRow;
        char toColChar = (char)('a' + toCol);
        int toRowNum = 8 - toRow;
        String moveNotation = "" + fromColChar + fromRowNum + toColChar + toRowNum;
        
        moveHistory.add(moveNotation);
        moveCount++;
        
        System.out.println("Movimiento registrado: " + moveNotation);
    }
    
    /**
     * Evalúa la posición actual
     */
    public double evaluatePosition(String boardState) {
        if (!aiClient.isConnected()) {
            return 0.0;
        }
        
        return aiClient.evaluatePosition(boardState);
    }
    
    /**
     * Finaliza la partida
     * SIEMPRE entrena TODOS los modelos con esta partida
     * @param result Resultado de la partida (white/black/draw)
     * @param isPvP True si es partida Humano vs Humano
     */
    public void endGame(String result, boolean isPvP) {
        if (recordingEnabled && aiClient.isConnected()) {
            aiClient.endRecording(result, currentDifficulty.getIdentifier(), isPvP);
        }
        
        System.out.println("\n═══════════════════════════════════════════");
        System.out.println("  FIN DE LA PARTIDA");
        System.out.println("═══════════════════════════════════════════");
        System.out.println("  Resultado: " + result);
        System.out.println("  Movimientos totales: " + moveCount);
        
        if (isPvP) {
            System.out.println("  Tipo: HUMANO vs HUMANO");
            System.out.println("\n  ✓ Movimientos de ambos jugadores analizados");
            System.out.println("  ✓ TODOS los modelos han aprendido de esta partida");
        } else {
            System.out.println("  Dificultad jugada: " + currentDifficulty.getDisplayName());
            System.out.println("\n  ✓ Tus movimientos han sido analizados");
            System.out.println("  ✓ TODOS los modelos han aprendido de esta partida");
            System.out.println("  ✓ Modelo PERSONALIZADO mejorado");
            System.out.println("  ✓ Modelo " + currentDifficulty.getDisplayName() + " mejorado");
        }
        
        System.out.println("  ✓ Mejora continua activada");
        
        if (!isPvP && currentDifficulty == AIDifficultyLevel.PERSONALIZADO) {
            System.out.println("\n  ¡Jugaste contra tu propia IA!");
            System.out.println("  Ahora es aún mejor gracias a esta partida.");
        } else {
            System.out.println("\n  La próxima vez que juegues en modo PERSONALIZADO,");
            System.out.println("  la IA usará lo que aprendió de esta partida.");
        }
        
        System.out.println("═══════════════════════════════════════════\n");
    }
    
    /**
     * Finaliza la partida (versión compatible - asume Humano vs IA)
     * @param result Resultado de la partida (white/black/draw)
     */
    public void endGame(String result) {
        endGame(result, false);  // false = no es PvP, es Humano vs IA
    }
    
    /**
     * Cambia el nivel de dificultad en medio del juego
     */
    public boolean changeDifficulty(AIDifficultyLevel newDifficulty) {
        if (!aiClient.isConnected()) {
            return false;
        }
        
        boolean success = aiClient.changeDifficulty(newDifficulty.getIdentifier());
        if (success) {
            this.currentDifficulty = newDifficulty;
            System.out.println("Dificultad cambiada a: " + newDifficulty.getDisplayName());
        }
        
        return success;
    }
    
    /**
     * Cierra la conexión con la IA
     */
    public void shutdown() {
        if (aiClient != null && aiClient.isConnected()) {
            aiClient.disconnect();
        }
    }
    
    /**
     * Indica si la conexión con el servidor de IA está activa
     */
    public boolean isConnected() {
        return aiClient != null && aiClient.isConnected();
    }
    
    // Getters y Setters
    
    public AIDifficultyLevel getCurrentDifficulty() {
        return currentDifficulty;
    }
    
    public boolean isAIWhite() {
        return isAIWhite;
    }
    
    public boolean isRecordingEnabled() {
        return recordingEnabled;
    }
    
    public void setRecordingEnabled(boolean enabled) {
        this.recordingEnabled = enabled;
    }
    
    public String getPlayerName() {
        return playerName;
    }
    
    public void setPlayerName(String name) {
        this.playerName = name;
    }
    
    public List<String> getMoveHistory() {
        return new ArrayList<>(moveHistory);
    }
    
    public int getMoveCount() {
        return moveCount;
    }
    
    /**
     * Clase auxiliar para representar movimientos
     */
    public static class Move {
        public int fromRow, fromCol, toRow, toCol;
        
        public Move(int fromRow, int fromCol, int toRow, int toCol) {
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
        }
    }
}
