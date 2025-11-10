/*
 * Cliente HTTP para conectar Java con AWS Lambda
 * Reemplaza la conexión Socket por HTTP requests
 */

package com.mycompany.ajedrez_ia.ai;

import org.json.JSONObject;
import org.json.JSONArray;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class AWSLambdaClient {
    
    private final String lambdaUrl;
    private final HttpClient httpClient;
    private static final int TIMEOUT_SECONDS = 30;
    
    /**
     * Constructor - Lee la configuración desde ai_config.properties
     */
    public AWSLambdaClient() {
        String url = null;
        
        try {
            // Leer configuración
            Properties props = new Properties();
            InputStream input = getClass().getClassLoader()
                .getResourceAsStream("ai_config.properties");
            
            if (input != null) {
                props.load(input);
                url = props.getProperty("ai.endpoint", "http://127.0.0.1:5555");
                input.close();
            }
        } catch (IOException e) {
            System.err.println("⚠️ No se pudo leer ai_config.properties, usando default");
            url = "http://127.0.0.1:5555";
        }
        
        this.lambdaUrl = url;
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .build();
        
        System.out.println("🔗 Cliente Lambda configurado: " + lambdaUrl);
    }
    
    /**
     * Obtiene un movimiento de la IA
     * 
     * @param boardState Estado del tablero (8x8)
     * @param legalMoves Lista de movimientos legales
     * @param difficulty Dificultad ("easy", "medium", "hard", etc.)
     * @param isWhiteTurn true si es turno de blancas
     * @return Movimiento de la IA o null si hay error
     */
    public AIMove getMove(String[][] boardState, List<Move> legalMoves, 
                          String difficulty, boolean isWhiteTurn) {
        try {
            // Construir JSON request
            JSONObject request = new JSONObject();
            request.put("command", "get_move");
            request.put("board_state", boardToJSON(boardState));
            request.put("legal_moves", movesToJSON(legalMoves));
            request.put("difficulty", difficulty.toLowerCase());
            request.put("is_white_turn", isWhiteTurn);
            
            // Enviar request
            JSONObject response = sendRequest(request);
            
            // Parsear respuesta
            if ("ok".equals(response.getString("status"))) {
                JSONObject moveData = response.getJSONObject("move");
                JSONArray from = moveData.getJSONArray("from");
                JSONArray to = moveData.getJSONArray("to");
                
                AIMove aiMove = new AIMove();
                aiMove.fromRow = from.getInt(0);
                aiMove.fromCol = from.getInt(1);
                aiMove.toRow = to.getInt(0);
                aiMove.toCol = to.getInt(1);
                aiMove.evaluation = response.getDouble("evaluation");
                aiMove.confidence = response.getDouble("confidence");
                
                System.out.println("✓ IA movió: [" + aiMove.fromRow + "," + aiMove.fromCol + 
                                 "] → [" + aiMove.toRow + "," + aiMove.toCol + "]");
                
                return aiMove;
            } else {
                System.err.println("❌ Error de IA: " + response.getString("message"));
                return null;
            }
            
        } catch (Exception e) {
            System.err.println("❌ Error obteniendo movimiento: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    
    /**
     * Evalúa una posición del tablero
     */
    public double evaluatePosition(String[][] boardState, String difficulty) {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "evaluate_position");
            request.put("board_state", boardToJSON(boardState));
            request.put("difficulty", difficulty.toLowerCase());
            
            JSONObject response = sendRequest(request);
            
            if ("ok".equals(response.getString("status"))) {
                return response.getDouble("evaluation");
            }
            
        } catch (Exception e) {
            System.err.println("❌ Error evaluando posición: " + e.getMessage());
        }
        
        return 0.0;
    }
    
    /**
     * Verifica que Lambda esté disponible
     */
    public boolean ping() {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "ping");
            
            JSONObject response = sendRequest(request);
            boolean ok = "ok".equals(response.getString("status"));
            
            if (ok) {
                System.out.println("✅ Lambda respondió: " + response.getString("message"));
            }
            
            return ok;
            
        } catch (Exception e) {
            System.err.println("❌ Lambda no responde: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Cambia la dificultad
     */
    public boolean changeDifficulty(String difficulty) {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "change_difficulty");
            request.put("difficulty", difficulty.toLowerCase());
            
            JSONObject response = sendRequest(request);
            return "ok".equals(response.getString("status"));
            
        } catch (Exception e) {
            System.err.println("❌ Error cambiando dificultad: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Registra inicio de partida
     */
    public void startGame(String playerWhite, String playerBlack, String difficulty) {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "start_game");
            request.put("player_white", playerWhite);
            request.put("player_black", playerBlack);
            request.put("difficulty", difficulty.toLowerCase());
            
            sendRequest(request);
            
        } catch (Exception e) {
            System.err.println("⚠️ Error registrando inicio de partida: " + e.getMessage());
        }
    }
    
    /**
     * Registra fin de partida
     */
    public void endGame(String result, String difficulty, boolean isPvP) {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "end_game");
            request.put("result", result);
            request.put("difficulty", difficulty.toLowerCase());
            request.put("is_pvp", isPvP);
            
            sendRequest(request);
            
        } catch (Exception e) {
            System.err.println("⚠️ Error registrando fin de partida: " + e.getMessage());
        }
    }
    
    // ========== MÉTODOS PRIVADOS ==========
    
    private JSONObject sendRequest(JSONObject request) throws Exception {
        String requestBody = request.toString();
        
        HttpRequest httpRequest = HttpRequest.newBuilder()
            .uri(URI.create(lambdaUrl))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(requestBody))
            .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
            .build();
        
        HttpResponse<String> httpResponse = httpClient.send(
            httpRequest, 
            HttpResponse.BodyHandlers.ofString()
        );
        
        if (httpResponse.statusCode() != 200) {
            throw new IOException("HTTP " + httpResponse.statusCode() + ": " + 
                                httpResponse.body());
        }
        
        return new JSONObject(httpResponse.body());
    }
    
    private JSONArray boardToJSON(String[][] board) {
        JSONArray jsonBoard = new JSONArray();
        for (String[] row : board) {
            JSONArray jsonRow = new JSONArray();
            for (String cell : row) {
                jsonRow.put(cell != null ? cell : ".");
            }
            jsonBoard.put(jsonRow);
        }
        return jsonBoard;
    }
    
    private JSONArray movesToJSON(List<Move> moves) {
        JSONArray jsonMoves = new JSONArray();
        for (Move move : moves) {
            JSONObject jsonMove = new JSONObject();
            jsonMove.put("from", new JSONArray(new int[]{move.fromRow, move.fromCol}));
            jsonMove.put("to", new JSONArray(new int[]{move.toRow, move.toCol}));
            jsonMoves.put(jsonMove);
        }
        return jsonMoves;
    }
    
    // ========== CLASES AUXILIARES ==========
    
    public static class Move {
        public int fromRow, fromCol, toRow, toCol;
        
        public Move(int fromRow, int fromCol, int toRow, int toCol) {
            this.fromRow = fromRow;
            this.fromCol = fromCol;
            this.toRow = toRow;
            this.toCol = toCol;
        }
    }
    
    public static class AIMove extends Move {
        public double evaluation;
        public double confidence;
        
        public AIMove() {
            super(0, 0, 0, 0);
        }
    }
    
    // ========== MAIN DE PRUEBA ==========
    
    public static void main(String[] args) {
        System.out.println("🧪 Probando cliente AWS Lambda...\n");
        
        AWSLambdaClient client = new AWSLambdaClient();
        
        // 1. Ping
        System.out.println("1️⃣ Probando ping...");
        if (client.ping()) {
            System.out.println("   ✅ Conexión exitosa\n");
        } else {
            System.out.println("   ❌ No se pudo conectar\n");
            return;
        }
        
        // 2. Evaluar posición inicial
        System.out.println("2️⃣ Evaluando posición inicial...");
        String[][] initialBoard = {
            {"r", "n", "b", "q", "k", "b", "n", "r"},
            {"p", "p", "p", "p", "p", "p", "p", "p"},
            {".", ".", ".", ".", ".", ".", ".", "."},
            {".", ".", ".", ".", ".", ".", ".", "."},
            {".", ".", ".", ".", ".", ".", ".", "."},
            {".", ".", ".", ".", ".", ".", ".", "."},
            {"P", "P", "P", "P", "P", "P", "P", "P"},
            {"R", "N", "B", "Q", "K", "B", "N", "R"}
        };
        
        double eval = client.evaluatePosition(initialBoard, "medium");
        System.out.println("   Evaluación: " + eval + "\n");
        
        // 3. Obtener movimiento
        System.out.println("3️⃣ Solicitando movimiento de apertura...");
        List<Move> legalMoves = List.of(
            new Move(6, 0, 4, 0),  // Peón a4
            new Move(6, 1, 4, 1),  // Peón b4
            new Move(6, 4, 4, 4),  // Peón e4
            new Move(7, 1, 5, 2)   // Caballo f3
        );
        
        AIMove move = client.getMove(initialBoard, legalMoves, "medium", true);
        if (move != null) {
            System.out.println("   ✅ IA sugiere: [" + move.fromRow + "," + move.fromCol + 
                             "] → [" + move.toRow + "," + move.toCol + "]");
            System.out.println("   Evaluación: " + move.evaluation);
            System.out.println("   Confianza: " + (move.confidence * 100) + "%\n");
        }
        
        System.out.println("✅ Pruebas completadas");
    }
}
