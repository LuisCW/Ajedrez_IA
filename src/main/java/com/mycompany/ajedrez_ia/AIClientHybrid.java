package com.mycompany.ajedrez_ia;

import java.io.*;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Properties;
import org.json.JSONObject;
import org.json.JSONArray;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Cliente híbrido para comunicarse con la IA de ajedrez
 * Soporta tanto Socket (local) como HTTP (AWS Lambda)
 * Detecta automáticamente el modo desde ai_config.properties
 */
public class AIClientHybrid {
    
    // Modo Socket
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    
    // Modo HTTP
    private HttpClient httpClient;
    private String lambdaUrl;
    
    // Común
    private boolean connected;
    private String mode; // "socket" o "lambda"
    private String host;
    private int port;
    private static Process pythonServerProcess; // Proceso del servidor Python (compartido entre partidas)
    /** Tiempo máximo que se espera a que el servidor de IA cargue PyTorch y el modelo */
    private static final int SEGUNDOS_ESPERA_SERVIDOR = 120;

    public AIClientHybrid() {
        this.connected = false;
        loadConfig();
    }
    
    /**
     * Carga configuración desde ai_config.properties
     */
    private void loadConfig() {
        try {
            Properties props = new Properties();
            InputStream input = getClass().getClassLoader()
                .getResourceAsStream("ai_config.properties");
            
            if (input != null) {
                props.load(input);
                this.mode = props.getProperty("ai.mode", "socket");
                
                if ("lambda".equals(this.mode)) {
                    // Modo Lambda
                    String endpoint = props.getProperty("ai.endpoint", "");
                    this.lambdaUrl = endpoint;
                    this.httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(30))
                        .build();
                    System.out.println("🔗 Modo AWS Lambda: " + lambdaUrl);
                } else {
                    // Modo Socket local
                    String host_prop = props.getProperty("ai.host", "127.0.0.1");
                    String port_prop = props.getProperty("ai.port", "5555");
                    this.host = host_prop;
                    this.port = Integer.parseInt(port_prop);
                    System.out.println("🔗 Modo Socket local: " + host + ":" + port);
                }
                
                input.close();
            } else {
                // Fallback a Socket local
                this.mode = "socket";
                this.host = "127.0.0.1";
                this.port = 5555;
                System.out.println("⚠️  ai_config.properties no encontrado, usando Socket local");
            }
        } catch (IOException e) {
            System.err.println("Error cargando configuración: " + e.getMessage());
            // Fallback
            this.mode = "socket";
            this.host = "127.0.0.1";
            this.port = 5555;
        }
    }
    
    /**
     * Conecta con la IA (Socket o Lambda)
     */
    public boolean connect() {
        if ("lambda".equals(mode)) {
            return connectLambda();
        } else {
            return connectSocket();
        }
    }
    
    /**
     * Conecta con AWS Lambda (solo ping)
     */
    private boolean connectLambda() {
        try {
            JSONObject request = new JSONObject();
            request.put("command", "ping");
            
            JSONObject response = sendHttpRequest(request);
            
            if (response != null && "ok".equals(response.getString("status"))) {
                connected = true;
                System.out.println("✓ Conectado con IA en AWS Lambda");
                return true;
            } else {
                System.err.println("✗ Lambda no responde correctamente");
                connected = false;
                return false;
            }
        } catch (Exception e) {
            System.err.println("✗ Error conectando con Lambda: " + e.getMessage());
            System.err.println("  Verifica que Lambda esté desplegada y la URL sea correcta");
            connected = false;
            return false;
        }
    }
    
    /**
     * Conecta con servidor local Socket
     * Inicia automáticamente el servidor Python si no está corriendo
     */
    private boolean connectSocket() {
        // Intentar conectar primero
        try {
            socket = new Socket(host, port);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            connected = true;
            System.out.println("✓ Conectado con IA en " + host + ":" + port);
            return true;
        } catch (IOException e) {
            System.out.println("⚠️  Servidor Python no encontrado. Iniciando automáticamente...");
            
            // Si ya hay un servidor arrancando (intento anterior), se espera a ese en lugar de lanzar otro
            boolean yaArrancando = pythonServerProcess != null && pythonServerProcess.isAlive();
            if (yaArrancando || startPythonServer()) {
                // Cargar PyTorch y el modelo puede tardar más de 30 s en frío en un portátil
                System.out.println("   Esperando que el servidor inicie (puede tardar hasta un par de minutos)...");

                for (int i = 0; i < SEGUNDOS_ESPERA_SERVIDOR; i++) {
                    try {
                        Thread.sleep(1000); // Esperar 1 segundo
                        
                        // Verificar si el proceso murió
                        if (pythonServerProcess != null && !pythonServerProcess.isAlive()) {
                            System.err.println("✗ El proceso del servidor Python se detuvo inesperadamente");
                            break;
                        }
                        
                        // Intentar conectar
                        socket = new Socket(host, port);
                        out = new PrintWriter(socket.getOutputStream(), true);
                        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                        connected = true;
                        System.out.println("✓ Servidor Python iniciado y conectado en " + host + ":" + port);
                        return true;
                    } catch (IOException ex) {
                        // Mostrar progreso cada 5 segundos
                        if ((i + 1) % 5 == 0) {
                            System.out.println("   ... esperando (" + (i + 1) + "s)");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            
            System.err.println("✗ Error: No se pudo iniciar el servidor Python automáticamente");
            System.err.println("  Solución manual:");
            System.err.println("  1. Abre una terminal");
            System.err.println("  2. Ejecuta: python main_ai.py server");
            System.err.println("  3. O usa: run_ajedrez.bat");
            connected = false;
            return false;
        }
    }
    
    /**
     * Inicia el servidor Python automáticamente
     */
    private boolean startPythonServer() {
        try {
            // Detectar el directorio de trabajo
            String workingDir = System.getProperty("user.dir");
            
            // Buscar Python (intentar varias ubicaciones comunes)
            String pythonCmd = findPythonCommand();
            if (pythonCmd == null) {
                System.err.println("✗ Python no encontrado en el sistema");
                return false;
            }
            
            // Verificar que main_ai.py existe
            Path mainAiPath = Paths.get(workingDir, "main_ai.py");
            if (!Files.exists(mainAiPath)) {
                System.err.println("✗ main_ai.py no encontrado en: " + workingDir);
                return false;
            }
            
            System.out.println("   Usando Python: " + pythonCmd);
            System.out.println("   Directorio: " + workingDir);
            
            // Crear el comando para iniciar el servidor
            ProcessBuilder pb = new ProcessBuilder(pythonCmd, "main_ai.py", "server");
            pb.directory(new File(workingDir));
            pb.redirectErrorStream(true);
            // La salida va a un archivo: si nadie la lee, el proceso Python se bloquearía al llenarse el búfer
            File logDir = new File(workingDir, "logs");
            logDir.mkdirs();
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(logDir, "ai_server_console.log")));

            // Iniciar el proceso
            pythonServerProcess = pb.start();

            System.out.println("✓ Servidor Python iniciado (PID: " + pythonServerProcess.pid() + ")");

            // Al cerrar el juego se pide al servidor que termine de aprender de la última partida y salga
            final String shutdownHost = host;
            final int shutdownPort = port;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                if (pythonServerProcess != null && pythonServerProcess.isAlive()) {
                    System.out.println("Cerrando servidor Python...");
                    try (Socket s = new Socket(shutdownHost, shutdownPort);
                         PrintWriter w = new PrintWriter(s.getOutputStream(), true)) {
                        w.println("{\"command\":\"shutdown\"}");
                    } catch (IOException e) {
                        pythonServerProcess.destroy();
                    }
                }
            }));
            
            return true;
        } catch (Exception e) {
            System.err.println("✗ Error al iniciar servidor Python: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Busca el comando Python en el sistema
     */
    private String findPythonCommand() {
        // Lista de comandos Python comunes
        // El entorno virtual del proyecto va primero: es el que tiene PyTorch instalado
        String[] pythonCommands = {
            ".venv\\Scripts\\python.exe",  // Virtual environment local (Windows)
            ".venv/bin/python",            // Virtual environment local (Linux/Mac)
            "python\\python.exe",          // Python embebido (para distribución)
            "python",      // Python en PATH
            "python3",     // Python 3 en Linux/Mac
            "py"           // Python Launcher en Windows
        };
        
        for (String cmd : pythonCommands) {
            try {
                // Intentar ejecutar python --version
                ProcessBuilder pb = new ProcessBuilder(cmd, "--version");
                Process process = pb.start();
                int exitCode = process.waitFor();
                
                if (exitCode == 0) {
                    return cmd; // Encontrado
                }
            } catch (Exception e) {
                // Este comando no funciona, probar el siguiente
            }
        }
        
        return null; // No se encontró Python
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
            return response != null && response.getString("status").equals("ok");
        } catch (Exception e) {
            System.err.println("Error en ping: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Solicita un movimiento a la IA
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
            // El turno real va en el FEN; este campo solo lo usan servidores antiguos
            request.put("is_white_turn", boardState == null || !boardState.contains(" b "));

            JSONObject response = sendRequest(request);
            
            if (response != null && response.getString("status").equals("ok")) {
                JSONObject moveObj = response.getJSONObject("move");
                JSONArray fromArr = moveObj.getJSONArray("from");
                JSONArray toArr = moveObj.getJSONArray("to");
                
                int[] from = new int[]{fromArr.getInt(0), fromArr.getInt(1)};
                int[] to = new int[]{toArr.getInt(0), toArr.getInt(1)};
                double evaluation = response.getDouble("evaluation");
                double confidence = response.optDouble("confidence", 0.5);
                String promotion = response.isNull("promotion") ? null : response.optString("promotion", null);

                return new AIMove(from, to, evaluation, confidence, promotion);
            } else {
                System.err.println("Error de IA: " + (response != null ? response.getString("message") : "Sin respuesta"));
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
            
            if (response != null && response.getString("status").equals("ok")) {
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
        recordHumanMove(boardState, from, to, playerColor, null);
    }

    /**
     * Guarda un movimiento del humano para entrenamiento
     * @param boardState FEN completo de la posición antes de mover
     * @param promotion pieza de promoción ("dama", "torre", "alfil", "caballo") o null
     */
    public void recordHumanMove(String boardState, int[] from, int[] to, String playerColor, String promotion) {
        if (!connected || "lambda".equals(mode)) return; // Lambda no graba por ahora
        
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
            if (promotion != null) {
                request.put("promotion", promotion);
            }

            sendRequest(request);
        } catch (Exception e) {
            System.err.println("Error grabando movimiento: " + e.getMessage());
        }
    }
    
    /**
     * Inicia una nueva partida para grabación
     */
    public void startRecording(String playerWhite, String playerBlack, String difficulty) {
        if (!connected || "lambda".equals(mode)) return;
        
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
     */
    public void endRecording(String result, String difficulty, boolean isPvP) {
        if (!connected || "lambda".equals(mode)) return;
        
        try {
            JSONObject request = new JSONObject();
            request.put("command", "end_game");
            request.put("result", result);
            request.put("difficulty", difficulty);
            request.put("is_pvp", isPvP);
            
            JSONObject response = sendRequest(request);
            
            if (response != null && response.getString("status").equals("ok")) {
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
            return response != null && response.getString("status").equals("ok");
        } catch (Exception e) {
            System.err.println("Error cambiando dificultad: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Envía una petición (detecta automáticamente Socket o HTTP)
     */
    private JSONObject sendRequest(JSONObject request) throws Exception {
        if ("lambda".equals(mode)) {
            return sendHttpRequest(request);
        } else {
            return sendSocketRequest(request);
        }
    }
    
    /**
     * Envía petición HTTP a Lambda
     */
    private JSONObject sendHttpRequest(JSONObject request) throws Exception {
        try {
            String requestBody = request.toString();
            
            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(lambdaUrl))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .timeout(Duration.ofSeconds(30))
                .build();
            
            HttpResponse<String> httpResponse = httpClient.send(
                httpRequest,
                HttpResponse.BodyHandlers.ofString()
            );
            
            if (httpResponse.statusCode() != 200) {
                System.err.println("HTTP Error " + httpResponse.statusCode() + ": " + httpResponse.body());
                return null;
            }
            
            return new JSONObject(httpResponse.body());
            
        } catch (Exception e) {
            System.err.println("Error en petición HTTP: " + e.getMessage());
            throw e;
        }
    }
    
    /**
     * Envía petición Socket
     */
    private synchronized JSONObject sendSocketRequest(JSONObject request) throws Exception {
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
        if ("lambda".equals(mode)) {
            return connected;
        } else {
            return connected && socket != null && !socket.isClosed();
        }
    }
    
    public String getMode() {
        return mode;
    }
    
    /**
     * Clase interna para representar un movimiento de la IA
     */
    public static class AIMove {
        public final int[] from;
        public final int[] to;
        public final double evaluation;
        public final double confidence;
        /** Pieza elegida al coronar ("dama", "torre", "alfil", "caballo") o null */
        public final String promotion;

        public AIMove(int[] from, int[] to, double evaluation, double confidence) {
            this(from, to, evaluation, confidence, null);
        }

        public AIMove(int[] from, int[] to, double evaluation, double confidence, String promotion) {
            this.from = from;
            this.to = to;
            this.evaluation = evaluation;
            this.confidence = confidence;
            this.promotion = promotion;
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
    
    /**
     * Cierra la conexión y el servidor Python si fue iniciado automáticamente
     */
    public void shutdown() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
            
            if (pythonServerProcess != null && pythonServerProcess.isAlive()) {
                System.out.println("Cerrando servidor Python automático...");
                pythonServerProcess.destroy();
                pythonServerProcess.waitFor();
            }
        } catch (Exception e) {
            System.err.println("Error al cerrar recursos: " + e.getMessage());
        }
    }
}
