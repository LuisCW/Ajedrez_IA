package com.mycompany.ajedrez_ia;

/**
 * Niveles de dificultad de la IA con sus características
 */
public enum AIDifficultyLevel {
    
    FACIL("Fácil", "easy", 
          "Principiante amigable", 
          "Comete errores ocasionales",
          0.0, 1.5),
    
    MEDIO("Medio", "medium", 
          "Jugador intermedio", 
          "Juego sólido con errores menores",
          0.3, 1.0),
    
    DIFICIL("Difícil", "hard", 
            "Jugador avanzado", 
            "Juego fuerte y consistente",
            0.5, 0.7),
    
    MUY_DIFICIL("Muy Difícil", "very_hard", 
                "Nivel de torneo", 
                "Juego casi perfecto",
                0.7, 0.3),
    
    LEGENDARIO("Legendario", "legendary", 
               "Gran Maestro", 
               "Inspirado en los mejores jugadores",
               0.85, 0.1),
    
    EXTREMO("Extremo (Magnus Carlsen)", "extreme", 
            "Campeón del Mundo", 
            "Entrenado con partidas de Magnus Carlsen",
            0.95, 0.05),
    
    PERSONALIZADO("Personalizado", "custom", 
                  "Tu némesis personal", 
                  "Juega contra la IA que aprende de TI. Se entrena con TODAS tus partidas sin importar la dificultad.",
                  0.6, 0.5);
    
    private final String displayName;
    private final String identifier;
    private final String description;
    private final String details;
    private final double strength;  // 0.0 a 1.0
    private final double temperature;  // Para variabilidad en movimientos
    
    AIDifficultyLevel(String displayName, String identifier, 
                     String description, String details,
                     double strength, double temperature) {
        this.displayName = displayName;
        this.identifier = identifier;
        this.description = description;
        this.details = details;
        this.strength = strength;
        this.temperature = temperature;
    }
    
    public String getDisplayName() {
        return displayName;
    }
    
    public String getIdentifier() {
        return identifier;
    }
    
    public String getDescription() {
        return description;
    }
    
    public String getDetails() {
        return details;
    }
    
    public double getStrength() {
        return strength;
    }
    
    public double getTemperature() {
        return temperature;
    }
    
    /**
     * Obtiene el modelo asociado a esta dificultad
     */
    public String getModelPath() {
        return "trained_models/chess_ai_" + identifier + ".keras";
    }
    
    /**
     * Obtiene el color del nivel (para UI)
     */
    public String getColorHex() {
        switch (this) {
            case FACIL: return "#4CAF50";  // Verde
            case MEDIO: return "#2196F3";  // Azul
            case DIFICIL: return "#FF9800";  // Naranja
            case MUY_DIFICIL: return "#F44336";  // Rojo
            case LEGENDARIO: return "#9C27B0";  // Púrpura
            case EXTREMO: return "#000000";  // Negro
            case PERSONALIZADO: return "#FFD700";  // Dorado
            default: return "#666666";
        }
    }
    
    /**
     * Obtiene el ELO estimado
     */
    public int getEstimatedELO() {
        switch (this) {
            case FACIL: return 1000;
            case MEDIO: return 1400;
            case DIFICIL: return 1800;
            case MUY_DIFICIL: return 2200;
            case LEGENDARIO: return 2600;
            case EXTREMO: return 2850;  // Magnus Carlsen peak
            case PERSONALIZADO: return 1600;  // Variable
            default: return 1200;
        }
    }
    
    /**
     * Encuentra nivel por identificador
     */
    public static AIDifficultyLevel fromIdentifier(String identifier) {
        for (AIDifficultyLevel level : values()) {
            if (level.identifier.equalsIgnoreCase(identifier)) {
                return level;
            }
        }
        return MEDIO;  // Por defecto
    }
    
    /**
     * Obtiene descripción completa para mostrar al usuario
     */
    public String getFullDescription() {
        return String.format("%s (ELO ~%d)\n%s\n%s",
            displayName, getEstimatedELO(), description, details);
    }
}
