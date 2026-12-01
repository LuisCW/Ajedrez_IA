package com.mycompany.ajedrez_ia;

/**
 * Niveles de dificultad de la IA.
 *
 * El identificador es el que entiende el servidor Python (ai_chess/engine.py),
 * que es quien define cómo juega cada nivel: aquí solo está lo que se muestra.
 * El Elo es el nivel humano que la red intenta imitar, no una medición.
 */
public enum AIDifficultyLevel {

    FACIL("Fácil", "easy", 800,
          "Principiante", "Juega como alguien que está aprendiendo, con errores frecuentes"),

    MEDIO("Medio", "medium", 1200,
          "Aficionado", "Juego razonable con descuidos tácticos"),

    DIFICIL("Difícil", "hard", 1600,
            "Jugador de club", "Sólido; castiga los errores evidentes"),

    MUY_DIFICIL("Muy Difícil", "very_hard", 2000,
                "Jugador fuerte", "Pocos errores y buena técnica"),

    LEGENDARIO("Legendario", "legendary", 2300,
               "Experto", "Comprueba sus jugadas antes de mover"),

    EXTREMO("Extremo", "extreme", 2500,
            "El nivel más alto", "Calcula la respuesta del rival; casi no regala nada"),

    PERSONALIZADO("Personalizado", "custom", 0,
                  "Tu reflejo", "Imita tu estilo: aprende de todas tus partidas");

    private final String displayName;
    private final String identifier;
    private final int elo;
    private final String description;
    private final String details;

    AIDifficultyLevel(String displayName, String identifier, int elo, String description, String details) {
        this.displayName = displayName;
        this.identifier = identifier;
        this.elo = elo;
        this.description = description;
        this.details = details;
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

    /** Elo humano que imita el nivel (0 = variable, depende del jugador). */
    public int getEstimatedELO() {
        return elo;
    }

    /** Texto para el desplegable del menú, p. ej. "Medio  ·  imita ~1200 Elo". */
    public String getMenuLabel() {
        return elo > 0 ? displayName + "  ·  imita ~" + elo + " Elo" : displayName + "  ·  tu propio nivel";
    }

    /** Color del nivel (para UI) */
    public String getColorHex() {
        switch (this) {
            case FACIL: return "#4CAF50";
            case MEDIO: return "#2196F3";
            case DIFICIL: return "#FF9800";
            case MUY_DIFICIL: return "#F44336";
            case LEGENDARIO: return "#9C27B0";
            case EXTREMO: return "#212121";
            case PERSONALIZADO: return "#FFD700";
            default: return "#666666";
        }
    }

    /** Encuentra nivel por identificador */
    public static AIDifficultyLevel fromIdentifier(String identifier) {
        for (AIDifficultyLevel level : values()) {
            if (level.identifier.equalsIgnoreCase(identifier)) {
                return level;
            }
        }
        return MEDIO;
    }

    /** Descripción completa para mostrar al usuario */
    public String getFullDescription() {
        String nivel = elo > 0 ? " (imita ~" + elo + " Elo)" : "";
        return displayName + nivel + "\n" + description + "\n" + details;
    }
}
