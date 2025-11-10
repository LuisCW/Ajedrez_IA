package com.mycompany.ajedrez_ia;

import java.io.*;
import java.net.Socket;
import org.json.JSONObject;
import org.json.JSONArray;

/**
 * Cliente para comunicarse con la IA de ajedrez en Python
 * Maneja la conexión, peticiones y respuestas
 */
public class AIClient {
    
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected;
    private String host;
    private int port;
    
    public AIClient() {
        this("127.0.0.1", 5555);
    }
    
    public AIClient(String host, int port) {
        this.host = host;
        this.port = port;
        this.connected = false;
    }
    
    /**
     * Conecta con el servidor de IA en Python
     */
    public boolean connect() {
        try {
            socket = new Socket(host, port);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            connected = true;
            System.out.println("✓ Conectado con IA en " + host + ":" + port);
            return true;
        } catch (IOException e) {
            System.err.println("✗ Error conectando con IA: " + e.getMessage());
            System.err.println("  Asegúrate de que el servidor Python está corriendo:");
            System.err.println("  python main_ai.py server");
            connected = false;
            return false;
        }
    }
    
    /**
     * Verifica si el servidor está activo
     */
    public boolean ping() {
        if (!connected) return false;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "ping");
            
            JSONObject response = sendRequest(request);
            return response.getString("status").equals("ok");
        } catch (Exception e) {
            System.err.println("Error en ping: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Solicita un movimiento a la IA
     * 
     * @param boardState Estado actual del tablero
     * @param legalMoves Lista de movimientos legales
     * @param difficulty Nivel de dificultad (afecta temperatura)
     * @return Movimiento sugerido o null si hay error
     */
    public AIMove getMove(String boardState, JSONArray legalMoves, String difficulty) {
        if (!connected) {
            System.err.println("No conectado a la IA");
            return null;
        }
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "get_move");
            request.put("board_state", boardState);
            request.put("legal_moves", legalMoves);
            request.put("difficulty", difficulty);
            
            JSONObject response = sendRequest(request);
            
            if (response.getString("status").equals("ok")) {
                JSONObject moveObj = response.getJSONObject("move");
                JSONArray fromArr = moveObj.getJSONArray("from");
                JSONArray toArr = moveObj.getJSONArray("to");
                
                int[] from = new int[]{fromArr.getInt(0), fromArr.getInt(1)};
                int[] to = new int[]{toArr.getInt(0), toArr.getInt(1)};
                double evaluation = response.getDouble("evaluation");
                double confidence = response.optDouble("confidence", 0.5);
                
                return new AIMove(from, to, evaluation, confidence);
            } else {
                System.err.println("Error de IA: " + response.getString("message"));
                return null;
            }
        } catch (Exception e) {
            System.err.println("Error obteniendo movimiento: " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }
    
    /**
     * Evalúa una posición del tablero
     */
    public double evaluatePosition(String boardState) {
        if (!connected) return 0.0;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "evaluate_position");
            request.put("board_state", boardState);
            
            JSONObject response = sendRequest(request);
            
            if (response.getString("status").equals("ok")) {
                return response.getDouble("evaluation");
            }
        } catch (Exception e) {
            System.err.println("Error evaluando posición: " + e.getMessage());
        }
        
        return 0.0;
    }
    
    /**
     * Guarda un movimiento del humano para entrenamiento
     */
    public void recordHumanMove(String boardState, int[] from, int[] to, String playerColor) {
        if (!connected) return;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "record_move");
            request.put("board_state", boardState);
            
            JSONArray fromArr = new JSONArray();
            fromArr.put(from[0]);
            fromArr.put(from[1]);
            
            JSONArray toArr = new JSONArray();
            toArr.put(to[0]);
            toArr.put(to[1]);
            
            request.put("from", fromArr);
            request.put("to", toArr);
            request.put("color", playerColor);
            
            sendRequest(request);
        } catch (Exception e) {
            System.err.println("Error grabando movimiento: " + e.getMessage());
        }
    }
    
    /**
     * Inicia una nueva partida para grabación
     */
    public void startRecording(String playerWhite, String playerBlack, String difficulty) {
        if (!connected) return;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "start_game");
            request.put("player_white", playerWhite);
            request.put("player_black", playerBlack);
            request.put("difficulty", difficulty);
            
            sendRequest(request);
        } catch (Exception e) {
            System.err.println("Error iniciando grabación: " + e.getMessage());
        }
    }
    
    /**
     * Finaliza la partida y guarda los datos
     * Siempre entrena el modelo personalizado con esta partida
     * Ahora también aprende de partidas Humano vs Humano
     */
    public void endRecording(String result, String difficulty, boolean isPvP) {
        if (!connected) return;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "end_game");
            request.put("result", result);
            request.put("difficulty", difficulty);
            request.put("is_pvp", isPvP);  // Nuevo: indica si es Humano vs Humano
            
            JSONObject response = sendRequest(request);
            
            if (response.getString("status").equals("ok")) {
                if (isPvP) {
                    System.out.println("✓ Partida H vs H guardada - Todos los modelos aprenderán");
                } else {
                    System.out.println("✓ Partida guardada y modelos actualizados");
                }
            }
        } catch (Exception e) {
            System.err.println("Error finalizando grabación: " + e.getMessage());
        }
    }
    
    /**
     * Cambia el nivel de dificultad/modelo activo
     */
    public boolean changeDifficulty(String difficulty) {
        if (!connected) return false;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "change_difficulty");
            request.put("difficulty", difficulty);
            
            JSONObject response = sendRequest(request);
            return response.getString("status").equals("ok");
        } catch (Exception e) {
            System.err.println("Error cambiando dificultad: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Envía una petición y espera respuesta
     */
    private JSONObject sendRequest(JSONObject request) throws Exception {
        try {
            String requestStr = request.toString();
            out.println(requestStr);
            out.flush();
            String responseLine = in.readLine();
            if (responseLine == null) {
                disconnect();
                throw new IOException("Conexión cerrada por el servidor");
            }
            return new JSONObject(responseLine);
        } catch (IOException ioe) {
            System.err.println("Error de socket: " + ioe.getMessage());
            disconnect();
            throw ioe;
        }
    }
    
    /**
     * Cierra la conexión
     */
    public void disconnect() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
            connected = false;
            System.out.println("Desconectado de la IA");
        } catch (IOException e) {
            System.err.println("Error cerrando conexión: " + e.getMessage());
        }
    }
    
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }
    
    /**
     * Clase interna para representar un movimiento de la IA
     */
    public static class AIMove {
        public final int[] from;
        public final int[] to;
        public final double evaluation;
        public final double confidence;
        
        public AIMove(int[] from, int[] to, double evaluation, double confidence) {
            this.from = from;
            this.to = to;
            this.evaluation = evaluation;
            this.confidence = confidence;
        }
        
        @Override
        public String toString() {
            return String.format("Move: [%d,%d] -> [%d,%d] (eval: %.2f, conf: %.2f)",
                from[0], from[1], to[0], to[1], evaluation, confidence);
        }
        
        /**
         * Convierte coordenadas matriciales a notación algebraica
         */
        public String toAlgebraic() {
            char fromCol = (char)('a' + from[1]);
            int fromRow = 8 - from[0];
            char toCol = (char)('a' + to[1]);
            int toRow = 8 - to[0];
            
            return "" + fromCol + fromRow + toCol + toRow;
        }
    }
}
