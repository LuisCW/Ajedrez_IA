package com.mycompany.ajedrez_ia;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.JLabel;
import java.awt.FlowLayout;
import javax.swing.JLayeredPane;

import javax.swing.JFrame;
import javax.swing.JSplitPane;

import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;

import com.jme3.app.SimpleApplication;
import com.jme3.collision.CollisionResults;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Ray;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Box;
import com.jme3.scene.shape.Cylinder;
import com.jme3.scene.shape.Sphere;
import com.jme3.light.DirectionalLight;
import com.jme3.light.AmbientLight;
import com.jme3.system.AppSettings;

import net.java.games.input.Component;

import com.jme3.asset.plugins.FileLocator;
import com.jme3.renderer.queue.RenderQueue.ShadowMode;
import com.jme3.post.FilterPostProcessor;
import com.jme3.shadow.DirectionalLightShadowFilter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TableroAjedrez3D extends SimpleApplication implements ActionListener {
    // Últimos segundos mostrados en la UI para evitar repintado excesivo
    private int ultimoSegBlancas = -1;
    private int ultimoSegNegras = -1;
    // Inicia una nueva partida (puedes personalizar la lógica)
    public void nuevaPartida() {
        java.awt.Window win = javax.swing.SwingUtilities.getWindowAncestor(overlayUI);
        if (win != null) win.dispose();
        // Detener la instancia actual del motor JME
        stop();
         // Lanzar nueva instancia en el hilo EDT, conservando modo y dificultad y color del jugador
        boolean colorJugador = !this.jugadorVistaDesdeNegras;
        javax.swing.SwingUtilities.invokeLater(() -> {
            TableroAjedrez3D app = new TableroAjedrez3D();
            app.setDificultad(this.dificultad);
            app.setTiempoLimite(this.tiempoLimite);
            app.setModoVsJugador(this.modoVsJugador);
            if (this.playingAgainstAI) {
                app.setupAIGame(this.playerName, this.aiDifficulty, colorJugador);
            }
            app.iniciar();
        });
    }


    // Cierra el tablero y abre el menú principal (debe implementar la lógica real de menú principal)
    public void abrirMenuPrincipal() {
        java.awt.Window win = javax.swing.SwingUtilities.getWindowAncestor(overlayUI);
        if (win != null) win.dispose();
        // Detener la instancia actual del motor JME
        stop();
        // Abrir el menú principal real
        javax.swing.SwingUtilities.invokeLater(() -> {
            MenuAjedrez menu = new MenuAjedrez();
            menu.setVisible(true);
        });
    }
    
    // Referencia al overlay UI Swing
    private Ajedrez3DOverlayUI overlayUI;
    
    // AssetManager de JMonkeyEngine
    protected com.jme3.asset.AssetManager assetManager;

    // Dimensiones del tablero
    private static final float TAMANIO_CASILLA = 0.25f;
    private static final float ALTURA_CASILLA = 0.02f;

    // Colores para las casillas
    private static final ColorRGBA COLOR_BLANCO = new ColorRGBA(0.9f, 0.9f, 0.8f, 1.0f);
    private static final ColorRGBA COLOR_NEGRO = new ColorRGBA(0.4f, 0.3f, 0.2f, 1.0f);
    private static final ColorRGBA COLOR_BASE = new ColorRGBA(0.35f, 0.2f, 0.05f, 1.0f);
    private static final ColorRGBA COLOR_SELECCION = new ColorRGBA(0.9f, 0.6f, 0.1f, 1.0f);
    private static final ColorRGBA COLOR_MOVIMIENTO_POSIBLE = new ColorRGBA(0.1f, 0.9f, 0.1f, 1.0f);

    // Opciones de juego
    private String dificultad = "Intermedio";
    private int tiempoLimite = 10;
    private boolean modoVsJugador = true;
    private String resolucion = "1024x768";
    
    // IA de TensorFlow
    private AIGameManager aiGameManager;
    private boolean playingAgainstAI = false;
    private AIDifficultyLevel aiDifficulty = AIDifficultyLevel.MEDIO;
    private boolean aiPlaysWhite = false;
    private String playerName = "Jugador";
    private boolean aiMoving = false;
    private boolean jugadorVistaDesdeNegras = false;

    // Nodos para organizar piezas
    private Node nodoPiezasBlancas;
    private Node nodoPiezasNegras;
    private Node nodoTablero;
    private Node nodoRaiz;

    // Matriz para representar el estado del tablero
    private Pieza[][] estadoTablero = new Pieza[8][8];

    // Mapas para almacenar las piezas cargadas
    private Map<String, Spatial> modelosPiezasBlancas = new HashMap<>();
    private Map<String, Spatial> modelosPiezasNegras = new HashMap<>();

    // Mapas para almacenar las casillas
    private Geometry[][] casillas = new Geometry[8][8];

    // Variables para el control del movimiento de piezas
    private Spatial piezaSeleccionada;
    private int filaOrigen = -1;
    private int columnaOrigen = -1;
    private boolean movimientoEnProgreso = false;
    private Material materialCasillaSeleccionada;
    private Material materialMovimientoPosible;

    // Lista de casillas resaltadas para movimientos posibles
    private List<Geometry> casillasResaltadas = new ArrayList<>();

    // Control de turnos
    private boolean turnoBlancas = true;

    // Variables de animación
    private boolean rotandoTablero = false;
    private float tiempoRotacion = 0f;
    private final float DURACION_ROTACION = 1.0f;
    private Quaternion rotacionInicial;
    private Quaternion rotacionFinal;

    // Cronómetros
    private float tiempoJugadorBlancas = 600.0f;
    private float tiempoJugadorNegras = 600.0f;
    private boolean cronometroActivo = false;

    // Estadísticas por jugador
    private int movimientosBlancas = 0;
    private int movimientosNegras = 0;
    private String ultimaJugada = "-";

    // Variables para jaque y jaque mate
    private boolean reyEnJaque = false;
    private boolean esJaqueMate = false;
    private boolean juegoTerminado = false;
    private String nombreGanador = "";

    // Piezas capturadas
    private List<Pieza> piezasBlancasCapturadas = new ArrayList<>();
    private List<Pieza> piezasNegrasCapturadas = new ArrayList<>();

    // Detección automática de tablas
    private int halfMoveClock = 0;
    private Map<String, Integer> positionCounts = new HashMap<>();
    private boolean lastMoveWasCapture = false;
    private boolean lastMoveWasPawn = false;

    // Reglas especiales de ajedrez
    private boolean reyBlancoMovido = false;
    private boolean reyNegroMovido = false;
    private boolean torreBlancaIzqMovida = false;
    private boolean torreBlancaDerMovida = false;
    private boolean torreNegraIzqMovida = false;
    private boolean torreNegraDerMovida = false;
    
    // Captura al paso
    private int[] ultimoMovimientoPeon = null;
    private boolean puedeCapturarAlPaso = false;
    
    // Promoción de peones
    private boolean esperandoPromocion = false;
    private int filaPeonPromocion = -1;
    private int columnaPeonPromocion = -1;

    // Constantes
    private static final String ACCION_SELECCIONAR = "Seleccionar";
    private static final Map<String, Integer> VALOR_PIEZAS = Map.of(
        "peon", 1,
        "caballo", 3,
        "alfil", 3,
        "torre", 5,
        "dama", 9,
        "rey", 0
    );

    public TableroAjedrez3D() {
        super();
    }

    public static void main(String[] args) {
        TableroAjedrez3D app = new TableroAjedrez3D();
        app.iniciar();
    }

    // Métodos de configuración
    public void setDificultad(String dificultad) {
        this.dificultad = dificultad;
    }

    public void setTiempoLimite(int tiempoLimite) {
        this.tiempoLimite = tiempoLimite;
        this.tiempoJugadorBlancas = tiempoLimite * 60.0f;
        this.tiempoJugadorNegras = tiempoLimite * 60.0f;
    }


    // Permite pausar/reanudar el cronómetro
    public void setCronometroActivo(boolean activo) {
        this.cronometroActivo = activo;
    }

    public void setModoVsJugador(boolean modoVsJugador) {
        this.modoVsJugador = modoVsJugador;
    }

    public void setResolucion(String resolucion) {
        this.resolucion = resolucion;
    }
    
    public void setupAIGame(String nombreJugador, AIDifficultyLevel dificultad, boolean jugadorEsBlancas) {
        this.playerName = nombreJugador;
        this.aiDifficulty = dificultad;
        this.aiPlaysWhite = !jugadorEsBlancas;
        this.playingAgainstAI = true;
        this.modoVsJugador = true;
        this.jugadorVistaDesdeNegras = !jugadorEsBlancas;
        this.turnoBlancas = true;
        
        System.out.println("════════════════════════════════════════");
        System.out.println("  CONFIGURANDO PARTIDA VS IA");
        System.out.println("════════════════════════════════════════");
        System.out.println("  Jugador: " + nombreJugador);
        System.out.println("  Dificultad: " + dificultad.getDisplayName());
        System.out.println("  Jugador juega con: " + (jugadorEsBlancas ? "BLANCAS" : "NEGRAS"));
        System.out.println("  IA juega con: " + (aiPlaysWhite ? "BLANCAS" : "NEGRAS"));
        System.out.println("════════════════════════════════════════");
    }
    
    public void setOverlayUI(Ajedrez3DOverlayUI overlayUI) {
        this.overlayUI = overlayUI;
    }

    public void iniciar() {
    AppSettings settings = new AppSettings(true);
    settings.setTitle("Ajedrez 3D con IA");
    settings.setWidth(1280);
    settings.setHeight(720);
    settings.setFullscreen(false);
    settings.setSettingsDialogImage(null);
    settings.setUseInput(true);
    setSettings(settings);
    setShowSettings(false);
    setPauseOnLostFocus(false);

    createCanvas();
    com.jme3.system.JmeCanvasContext ctx = (com.jme3.system.JmeCanvasContext) getContext();
    ctx.setSystemListener(this);
    java.awt.Canvas jmeCanvas = ctx.getCanvas();
    jmeCanvas.setPreferredSize(new java.awt.Dimension(900, 720));

    javax.swing.SwingUtilities.invokeLater(() -> {
        // LIMPIAR el overlay ANTES de cerrar ventanas
        if (overlayUI != null) {
            overlayUI.removeAll();
            overlayUI.setVisible(false);
            overlayUI.repaint();
        }
        
        // Cerrar TODAS las ventanas JFrame abiertas
        for (java.awt.Frame f : java.awt.Frame.getFrames()) {
            if (f.isDisplayable()) {
                // Limpiar el glassPane de cada frame antes de cerrar
                if (f instanceof JFrame) {
                    JFrame jf = (JFrame) f;
                    JComponent glass = (JComponent) jf.getRootPane().getGlassPane();
                    if (glass != null && glass instanceof Ajedrez3DOverlayUI) {
                        ((Ajedrez3DOverlayUI) glass).removeAll();
                        glass.setVisible(false);
                    }
                }
                f.dispose();
            }
        }
        
        overlayUI = null;
        
        JFrame frame = new JFrame("Ajedrez IA - Interfaz");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        frame.add(jmeCanvas, BorderLayout.CENTER);

        // Crear glassPane limpio
        JRootPane root = frame.getRootPane();
        JPanel panelLimpio = new JPanel();
        panelLimpio.setOpaque(false);
        root.setGlassPane(panelLimpio);

        // Crear NUEVO overlay
        overlayUI = new Ajedrez3DOverlayUI(this);
        overlayUI.setOpaque(false);
        frame.setGlassPane(overlayUI);
        frame.getGlassPane().setVisible(true);

        cronometroActivo = true;
        float tiempoBlancas = tiempoLimite * 60.0f;
        float tiempoNegras = tiempoLimite * 60.0f;
        tiempoJugadorBlancas = tiempoBlancas;
        tiempoJugadorNegras = tiempoNegras;
        overlayUI.setBlancasTimer(String.format("%d:%02d", (int)(tiempoBlancas/60), (int)(tiempoBlancas%60)));
        overlayUI.setNegrasTimer(String.format("%d:%02d", (int)(tiempoNegras/60), (int)(tiempoNegras%60)));

        frame.setSize(1280, 720);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    });
}

    @Override
    public void simpleInitApp() {
        // Limpiar y configurar UI
        guiNode.detachAllChildren();
        setDisplayStatView(false);
        setDisplayFps(false);
        inputManager.setCursorVisible(true);
        
        // Inicializar assetManager
        this.assetManager = getAssetManager();
        assetManager.registerLocator("assets/", FileLocator.class);
        
        // Configurar cámara
        cam.setLocation(new Vector3f(0, 3.5f, 5.5f));
        cam.lookAt(new Vector3f(0, 0, 0), Vector3f.UNIT_Y);
        cam.setFrustumPerspective(38f, (float) cam.getWidth() / cam.getHeight(), 0.1f, 30f);
        viewPort.setBackgroundColor(new ColorRGBA(0.15f, 0.15f, 0.15f, 1.0f));
        
        flyCam.setEnabled(false);
        inputManager.clearMappings();

        // Crear nodo raíz
        nodoRaiz = new Node("NodoRaiz");
        rootNode.attachChild(nodoRaiz);
        
        // Inicializar nodos
        nodoTablero = new Node("Tablero");
        nodoPiezasBlancas = new Node("PiezasBlancas");
        nodoPiezasNegras = new Node("PiezasNegras");
        nodoRaiz.attachChild(nodoTablero);
        nodoRaiz.attachChild(nodoPiezasBlancas);
        nodoRaiz.attachChild(nodoPiezasNegras);
        
        nodoRaiz.setLocalTranslation(0, -0.02f, 0);
        nodoRaiz.setLocalScale(2.2f);

        // Crear materiales
        materialCasillaSeleccionada = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialCasillaSeleccionada.setBoolean("UseMaterialColors", true);
        materialCasillaSeleccionada.setColor("Diffuse", new ColorRGBA(0.10f, 0.14f, 0.22f, 0.90f));
        materialCasillaSeleccionada.setColor("Ambient", COLOR_SELECCION);
        materialCasillaSeleccionada.setColor("Specular", new ColorRGBA(1f, 1f, 1f, 1f));
        materialCasillaSeleccionada.setFloat("Shininess", 128f);

        materialMovimientoPosible = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialMovimientoPosible.setBoolean("UseMaterialColors", true);
        materialMovimientoPosible.setColor("Diffuse", COLOR_MOVIMIENTO_POSIBLE);
        materialMovimientoPosible.setColor("Ambient", COLOR_MOVIMIENTO_POSIBLE);
        materialMovimientoPosible.setColor("Specular", new ColorRGBA(1f, 1f, 1f, 1f));
        materialMovimientoPosible.setFloat("Shininess", 128f);

        // Añadir iluminación
        agregarLuces();

        // Crear el tablero y piezas
        crearTablero();
        cargarModelosPiezas();
        colocarPiezasInicio();
        registrarPosicion();
        forzarOpacoEnArbol(nodoRaiz);
        
        // Rotar tablero si juega con negras
        if (jugadorVistaDesdeNegras) {
            nodoRaiz.rotate(0, FastMath.PI, 0);
        }
        
        // Configurar input
        configurarInputMouse();
        
        // Actualizar UI inicial
        actualizarUIOverlay();
        
        // Iniciar conexión con IA si es necesario
        if (playingAgainstAI) {
            iniciarConexionIA();
        }
    }

    private void agregarLuces() {
    AmbientLight luzAmbiental = new AmbientLight();
    luzAmbiental.setColor(new ColorRGBA(0.25f, 0.25f, 0.28f, 1.0f)); // Más brillante
    rootNode.addLight(luzAmbiental);

    DirectionalLight luzPrincipal = new DirectionalLight();
    luzPrincipal.setDirection(new Vector3f(-0.3f, -1.0f, -0.3f).normalizeLocal());
    luzPrincipal.setColor(new ColorRGBA(0.45f, 0.45f, 0.48f, 1.0f)); // Más brillante
    rootNode.addLight(luzPrincipal);

    DirectionalLight luzRelleno = new DirectionalLight();
    luzRelleno.setDirection(new Vector3f(0.5f, -0.6f, 0.5f).normalizeLocal());
    luzRelleno.setColor(new ColorRGBA(0.18f, 0.18f, 0.19f, 1.0f)); // Más brillante
    rootNode.addLight(luzRelleno);

    DirectionalLight luzLateral = new DirectionalLight();
    luzLateral.setDirection(new Vector3f(1.0f, -0.2f, 0.0f).normalizeLocal());
    luzLateral.setColor(new ColorRGBA(0.12f, 0.12f, 0.13f, 1.0f)); // Más brillante
    rootNode.addLight(luzLateral);
        
    DirectionalLight luzTrasera = new DirectionalLight();
    luzTrasera.setDirection(new Vector3f(-0.8f, -0.3f, 0.8f).normalizeLocal());
    luzTrasera.setColor(new ColorRGBA(0.10f, 0.10f, 0.12f, 1.0f)); // Más brillante
    rootNode.addLight(luzTrasera);

        try {
            FilterPostProcessor fpp = new FilterPostProcessor(assetManager);
            DirectionalLightShadowFilter sombra = new DirectionalLightShadowFilter(assetManager, 2048, 4);
            sombra.setLight(luzPrincipal);
            sombra.setShadowIntensity(0.35f);
            sombra.setShadowZExtend(50f);
            fpp.addFilter(sombra);
            viewPort.addProcessor(fpp);
        } catch (Exception e) {
            System.err.println("No se pudieron configurar las sombras: " + e.getMessage());
        }
    }

    private void crearTablero() {
        for (int fila = 0; fila < 8; fila++) {
            for (int columna = 0; columna < 8; columna++) {
                boolean esCasillaBlanca = (fila + columna) % 2 == 0;
                ColorRGBA color = esCasillaBlanca ? COLOR_BLANCO : COLOR_NEGRO;

                Box casilla = new Box(TAMANIO_CASILLA / 2, ALTURA_CASILLA / 2, TAMANIO_CASILLA / 2);
                Geometry geoCasilla = new Geometry("Casilla_" + fila + "_" + columna, casilla);
                casillas[fila][columna] = geoCasilla;

                Material material = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
                material.setBoolean("UseMaterialColors", true);
                material.setColor("Diffuse", color);
                material.setColor("Ambient", color);
                material.setColor("Specular", new ColorRGBA(1f, 1f, 1f, 1f));
                material.setFloat("Shininess", 64f);
                geoCasilla.setMaterial(material);
                
                geoCasilla.setUserData("colorOriginal", color.clone());

                geoCasilla.setLocalTranslation(
                        (columna - 3.5f) * TAMANIO_CASILLA,
                        0,
                        (fila - 3.5f) * TAMANIO_CASILLA);

                nodoTablero.attachChild(geoCasilla);
            }
        }

        Box baseBox = new Box(TAMANIO_CASILLA * 4 + 0.05f, ALTURA_CASILLA / 2, TAMANIO_CASILLA * 4 + 0.05f);
        Geometry geoBase = new Geometry("Base", baseBox);

        Material materialBase = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialBase.setBoolean("UseMaterialColors", true);
        materialBase.setColor("Diffuse", COLOR_BASE);
        materialBase.setColor("Ambient", COLOR_BASE);
        materialBase.setColor("Specular", new ColorRGBA(0.4f, 0.4f, 0.4f, 1f));
        materialBase.setFloat("Shininess", 32f);
        geoBase.setMaterial(materialBase);

        geoBase.setLocalTranslation(0, -ALTURA_CASILLA, 0);
        nodoTablero.attachChild(geoBase);
    }

    private void cargarModelosPiezas() {
        try {
            crearPiezasGeometricasAvanzadas();
        } catch (Exception e) {
            System.err.println("Error al cargar modelos: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void crearPiezasGeometricasAvanzadas() {
        crearPeonGeometrico();
        crearTorreGeometrica();
        crearCaballoGeometrico();
        crearAlfilGeometrico();
        crearDamaGeometrica();
        crearReyGeometrico();
    }

    private void crearPeonGeometrico() {
        Node peonBlanco = new Node("peon_blanco_modelo");
        Node peonNegro = new Node("peon_negro_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.048f, 0.006f, true);
        Geometry geoBaseB = new Geometry("peon_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("peon_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.006f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.050f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.065f, y0 + 0.012f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.018f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.058f, y0 + 0.024f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.029f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.056f, y0 + 0.034f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.042f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.055f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.034f, y0 + 0.070f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.030f, y0 + 0.084f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.026f, y0 + 0.096f));

        com.mycompany.ajedrez_ia.LatheMesh cuerpoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoCuerpoB = new Geometry("peon_cuerpo_b", cuerpoLathe);
        Geometry geoCuerpoN = new Geometry("peon_cuerpo_n", cuerpoLathe.clone());

        Sphere cabeza = new Sphere(32, 32, 0.030f);
        Geometry geoCabezaB = new Geometry("peon_cabeza_b", cabeza);
        Geometry geoCabezaN = new Geometry("peon_cabeza_n", cabeza.clone());

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoCuerpoB, geoCuerpoN);
        aplicarMaterialPiezaMejorado(geoCabezaB, geoCabezaN);

        geoBaseB.setLocalTranslation(0, 0.003f, 0);
        geoBaseN.setLocalTranslation(0, 0.003f, 0);
        geoCuerpoB.setLocalTranslation(0, 0, 0);
        geoCuerpoN.setLocalTranslation(0, 0, 0);
        geoCabezaB.setLocalTranslation(0, y0 + 0.126f, 0);
        geoCabezaN.setLocalTranslation(0, y0 + 0.126f, 0);

        peonBlanco.attachChild(geoBaseB);
        peonBlanco.attachChild(geoCuerpoB);
        peonBlanco.attachChild(geoCabezaB);
        peonNegro.attachChild(geoBaseN);
        peonNegro.attachChild(geoCuerpoN);
        peonNegro.attachChild(geoCabezaN);

        configurarSombras(peonBlanco);
        configurarSombras(peonNegro);

        modelosPiezasBlancas.put("peon", peonBlanco);
        modelosPiezasNegras.put("peon", peonNegro);
    }

    private void crearTorreGeometrica() {
        Node torreBlanca = new Node("torre_blanca_modelo");
        Node torreNegra = new Node("torre_negra_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.053f, 0.006f, true);
        Geometry geoBaseB = new Geometry("torre_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("torre_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.006f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.075f, y0 + 0.012f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.072f, y0 + 0.020f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.026f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.074f, y0 + 0.031f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.065f, y0 + 0.036f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.057f, y0 + 0.045f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.055f, y0 + 0.070f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.055f, y0 + 0.095f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.053f, y0 + 0.110f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.058f, y0 + 0.116f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.122f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.055f, y0 + 0.128f));

        com.mycompany.ajedrez_ia.LatheMesh cuerpoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoCuerpoB = new Geometry("torre_cuerpo_b", cuerpoLathe);
        Geometry geoCuerpoN = new Geometry("torre_cuerpo_n", cuerpoLathe.clone());

        Cylinder plato = new Cylinder(48, 48, 0.057f, 0.006f, true);
        Geometry geoPlatoB = new Geometry("torre_plato_b", plato);
        Geometry geoPlatoN = new Geometry("torre_plato_n", plato.clone());

        int almenas = 6;
        Box bloque = new Box(0.013f, 0.016f, 0.012f);
        Geometry[] almB = new Geometry[almenas];
        Geometry[] almN = new Geometry[almenas];
        for (int i = 0; i < almenas; i++) {
            almB[i] = new Geometry("almena_b_" + i, bloque.clone());
            almN[i] = new Geometry("almena_n_" + i, bloque.clone());
        }

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoCuerpoB, geoCuerpoN);
        aplicarMaterialPiezaMejorado(geoPlatoB, geoPlatoN);
        for (int i = 0; i < almenas; i++) {
            aplicarMaterialPiezaMejorado(almB[i], almN[i]);
        }

        geoBaseB.setLocalTranslation(0, 0.003f, 0);
        geoBaseN.setLocalTranslation(0, 0.003f, 0);
        geoCuerpoB.setLocalTranslation(0, 0, 0);
        geoCuerpoN.setLocalTranslation(0, 0, 0);
        float alturaTop = y0 + 0.128f;
        geoPlatoB.setLocalTranslation(0, alturaTop + 0.006f, 0);
        geoPlatoN.setLocalTranslation(0, alturaTop + 0.006f, 0);

        float radioAlmena = 0.047f;
        float yAlmena = alturaTop + 0.028f;
        for (int i = 0; i < almenas; i++) {
            float ang = i * FastMath.TWO_PI / almenas;
            float x = FastMath.cos(ang) * radioAlmena;
            float z = FastMath.sin(ang) * radioAlmena;
            almB[i].setLocalTranslation(x, yAlmena, z);
            almN[i].setLocalTranslation(x, yAlmena, z);
            almB[i].rotate(0, ang, 0);
            almN[i].rotate(0, ang, 0);
        }

        torreBlanca.attachChild(geoBaseB);
        torreBlanca.attachChild(geoCuerpoB);
        torreBlanca.attachChild(geoPlatoB);
        for (Geometry g : almB) torreBlanca.attachChild(g);

        torreNegra.attachChild(geoBaseN);
        torreNegra.attachChild(geoCuerpoN);
        torreNegra.attachChild(geoPlatoN);
        for (Geometry g : almN) torreNegra.attachChild(g);

        configurarSombras(torreBlanca);
        configurarSombras(torreNegra);

        modelosPiezasBlancas.put("torre", torreBlanca);
        modelosPiezasNegras.put("torre", torreNegra);
    }

    private void crearCaballoGeometrico() {
        Node caballoBlanco = new Node("caballo_blanco_modelo");
        Node caballoNegro = new Node("caballo_negro_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.053f, 0.006f, true);
        Geometry geoBaseB = new Geometry("caballo_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("caballo_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.006f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.076f, y0 + 0.014f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.074f, y0 + 0.022f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.070f, y0 + 0.030f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.076f, y0 + 0.036f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.042f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.052f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.058f, y0 + 0.070f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.052f, y0 + 0.090f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.046f, y0 + 0.106f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.050f, y0 + 0.112f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.118f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.130f));

        com.mycompany.ajedrez_ia.LatheMesh torsoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoTorsoB = new Geometry("caballo_torso_b", torsoLathe);
        Geometry geoTorsoN = new Geometry("caballo_torso_n", torsoLathe.clone());

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoTorsoB, geoTorsoN);

        java.util.List<Vector2f> cabezaOutline = new java.util.ArrayList<>();
        cabezaOutline.add(new Vector2f(0.000f, 0.000f));
        cabezaOutline.add(new Vector2f(0.020f, 0.030f));
        cabezaOutline.add(new Vector2f(0.032f, 0.070f));
        cabezaOutline.add(new Vector2f(0.024f, 0.092f));
        cabezaOutline.add(new Vector2f(0.012f, 0.112f));
        cabezaOutline.add(new Vector2f(0.026f, 0.102f));
        cabezaOutline.add(new Vector2f(0.038f, 0.112f));
        cabezaOutline.add(new Vector2f(0.050f, 0.094f));
        cabezaOutline.add(new Vector2f(0.064f, 0.062f));
        cabezaOutline.add(new Vector2f(0.056f, 0.036f));
        cabezaOutline.add(new Vector2f(0.036f, 0.016f));
        cabezaOutline.add(new Vector2f(0.016f, 0.004f));

        com.mycompany.ajedrez_ia.ExtrudeMesh cabezaMesh = new com.mycompany.ajedrez_ia.ExtrudeMesh(cabezaOutline, 0.038f);
        Geometry geoCabezaB = new Geometry("caballo_cabeza_b", cabezaMesh);
        Geometry geoCabezaN = new Geometry("caballo_cabeza_n", cabezaMesh.clone());
        aplicarMaterialPiezaMejorado(geoCabezaB, geoCabezaN);

        geoBaseB.setLocalTranslation(0, 0.003f, 0);
        geoBaseN.setLocalTranslation(0, 0.003f, 0);
        geoTorsoB.setLocalTranslation(0, 0, 0);
        geoTorsoN.setLocalTranslation(0, 0, 0);

        float yCabezaBase = y0 + 0.135f;
        geoCabezaB.setLocalTranslation(0.000f, yCabezaBase, 0.000f);
        geoCabezaB.rotate(-0.22f, 0.42f, 0.0f);
        geoCabezaB.setLocalScale(1.0f, 1.0f, 0.92f);

        geoCabezaN.setLocalTranslation(0.000f, yCabezaBase, 0.000f);
        geoCabezaN.rotate(-0.22f, 0.42f, 0.0f);
        geoCabezaN.setLocalScale(1.0f, 1.0f, 0.92f);

        caballoBlanco.attachChild(geoBaseB);
        caballoBlanco.attachChild(geoTorsoB);
        caballoBlanco.attachChild(geoCabezaB);
        caballoNegro.attachChild(geoBaseN);
        caballoNegro.attachChild(geoTorsoN);
        caballoNegro.attachChild(geoCabezaN);

        configurarSombras(caballoBlanco);
        configurarSombras(caballoNegro);

        modelosPiezasBlancas.put("caballo", caballoBlanco);
        modelosPiezasNegras.put("caballo", caballoNegro);
    }

    private void crearAlfilGeometrico() {
        Node alfilBlanco = new Node("alfil_blanco_modelo");
        Node alfilNegro = new Node("alfil_negro_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.053f, 0.006f, true);
        Geometry geoBaseB = new Geometry("alfil_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("alfil_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.006f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.076f, y0 + 0.014f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.072f, y0 + 0.022f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.028f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.074f, y0 + 0.033f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.068f, y0 + 0.038f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.050f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.058f, y0 + 0.070f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.052f, y0 + 0.095f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.120f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.038f, y0 + 0.136f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.042f, y0 + 0.141f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.036f, y0 + 0.146f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.034f, y0 + 0.158f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.175f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.185f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.024f, y0 + 0.198f));

        com.mycompany.ajedrez_ia.LatheMesh cuerpoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoCuerpoB = new Geometry("alfil_cuerpo_b", cuerpoLathe);
        Geometry geoCuerpoN = new Geometry("alfil_cuerpo_n", cuerpoLathe.clone());

        Sphere finial = new Sphere(24, 28, 0.018f);
        Geometry geoFinialB = new Geometry("alfil_finial_b", finial);
        Geometry geoFinialN = new Geometry("alfil_finial_n", finial.clone());

        Box corte = new Box(0.042f, 0.0015f, 0.032f);
        Geometry geoCorteB = new Geometry("alfil_corte_b", corte);
        Geometry geoCorteN = new Geometry("alfil_corte_n", corte.clone());
        Material matCorte = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        matCorte.setColor("Color", new ColorRGBA(0.05f, 0.05f, 0.05f, 1.0f));
        geoCorteB.setMaterial(matCorte);
        geoCorteN.setMaterial(matCorte.clone());

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoCuerpoB, geoCuerpoN);
        aplicarMaterialPiezaMejorado(geoFinialB, geoFinialN);

        geoBaseB.setLocalTranslation(0, 0.003f, 0);
        geoBaseN.setLocalTranslation(0, 0.003f, 0);
        geoCuerpoB.setLocalTranslation(0, 0, 0);
        geoCuerpoN.setLocalTranslation(0, 0, 0);
        geoFinialB.setLocalTranslation(0, y0 + 0.216f, 0);
        geoFinialN.setLocalTranslation(0, y0 + 0.216f, 0);
        geoCorteB.setLocalTranslation(0, y0 + 0.192f, 0);
        geoCorteN.setLocalTranslation(0, y0 + 0.192f, 0);
        geoCorteB.rotate(0.0f, 0.0f, FastMath.DEG_TO_RAD * 40f);
        geoCorteN.rotate(0.0f, 0.0f, FastMath.DEG_TO_RAD * 40f);

        alfilBlanco.attachChild(geoBaseB);
        alfilBlanco.attachChild(geoCuerpoB);
        alfilBlanco.attachChild(geoFinialB);
        alfilBlanco.attachChild(geoCorteB);
        alfilNegro.attachChild(geoBaseN);
        alfilNegro.attachChild(geoCuerpoN);
        alfilNegro.attachChild(geoFinialN);
        alfilNegro.attachChild(geoCorteN);

        configurarSombras(alfilBlanco);
        configurarSombras(alfilNegro);

        modelosPiezasBlancas.put("alfil", alfilBlanco);
        modelosPiezasNegras.put("alfil", alfilNegro);
    }

    private void crearDamaGeometrica() {
        Node damaBlanca = new Node("dama_blanca_modelo");
        Node damaNegra = new Node("dama_negra_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.055f, 0.006f, true);
        Geometry geoBaseB = new Geometry("dama_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("dama_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.006f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.072f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.080f, y0 + 0.015f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.077f, y0 + 0.024f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.072f, y0 + 0.032f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.078f, y0 + 0.038f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.070f, y0 + 0.044f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.066f, y0 + 0.055f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.062f, y0 + 0.075f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.056f, y0 + 0.100f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.050f, y0 + 0.118f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.054f, y0 + 0.124f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.048f, y0 + 0.130f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.145f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.160f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.036f, y0 + 0.172f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.178f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.038f, y0 + 0.184f));

        com.mycompany.ajedrez_ia.LatheMesh cuerpoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoCuerpoB = new Geometry("dama_cuerpo_b", cuerpoLathe);
        Geometry geoCuerpoN = new Geometry("dama_cuerpo_n", cuerpoLathe.clone());

        Sphere joya = new Sphere(20, 22, 0.012f);
        Geometry[] coronaB = new Geometry[8];
        Geometry[] coronaN = new Geometry[8];
        for (int i = 0; i < 8; i++) {
            coronaB[i] = new Geometry("corona" + i + "_b", joya);
            coronaN[i] = new Geometry("corona" + i + "_n", joya.clone());
        }
        
        Cylinder aroCorona = new Cylinder(32, 32, 0.037f, 0.007f, true);
        Geometry geoAroCoronaB = new Geometry("dama_aro_b", aroCorona);
        Geometry geoAroCoronaN = new Geometry("dama_aro_n", aroCorona.clone());
        aplicarMaterialPiezaMejorado(geoAroCoronaB, geoAroCoronaN);
        
        Sphere finialCorona = new Sphere(22, 26, 0.015f);
        Geometry geoFinialCoronaB = new Geometry("dama_finial_b", finialCorona);
        Geometry geoFinialCoronaN = new Geometry("dama_finial_n", finialCorona.clone());
        aplicarMaterialPiezaMejorado(geoFinialCoronaB, geoFinialCoronaN);

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoCuerpoB, geoCuerpoN);
        for (int i = 0; i < 8; i++) {
            aplicarMaterialPiezaMejorado(coronaB[i], coronaN[i]);
        }

        geoBaseB.setLocalTranslation(0, 0.003f, 0);
        geoBaseN.setLocalTranslation(0, 0.003f, 0);
        geoCuerpoB.setLocalTranslation(0, 0, 0);
        geoCuerpoN.setLocalTranslation(0, 0, 0);
        float alturaCorona = y0 + 0.202f;
        float radioCorona = 0.034f;
        geoAroCoronaB.setLocalTranslation(0, alturaCorona - 0.007f, 0);
        geoAroCoronaN.setLocalTranslation(0, alturaCorona - 0.007f, 0);
        geoFinialCoronaB.setLocalTranslation(0, alturaCorona + 0.020f, 0);
        geoFinialCoronaN.setLocalTranslation(0, alturaCorona + 0.020f, 0);
        for (int i = 0; i < 8; i++) {
            float angulo = i * FastMath.TWO_PI / 8f;
            float x = radioCorona * FastMath.cos(angulo);
            float z = radioCorona * FastMath.sin(angulo);
            coronaB[i].setLocalTranslation(x, alturaCorona, z);
            coronaB[i].rotate(0, angulo, 0);
            coronaN[i].setLocalTranslation(x, alturaCorona, z);
            coronaN[i].rotate(0, angulo, 0);
        }

        damaBlanca.attachChild(geoBaseB);
        damaBlanca.attachChild(geoCuerpoB);
        damaBlanca.attachChild(geoAroCoronaB);
        for (Geometry c : coronaB) damaBlanca.attachChild(c);
        damaBlanca.attachChild(geoFinialCoronaB);
        damaNegra.attachChild(geoBaseN);
        damaNegra.attachChild(geoCuerpoN);
        damaNegra.attachChild(geoAroCoronaN);
        for (Geometry c : coronaN) damaNegra.attachChild(c);
        damaNegra.attachChild(geoFinialCoronaN);

        configurarSombras(damaBlanca);
        configurarSombras(damaNegra);

        modelosPiezasBlancas.put("dama", damaBlanca);
        modelosPiezasNegras.put("dama", damaNegra);
    }

    private void crearReyGeometrico() {
        Node reyBlanco = new Node("rey_blanco_modelo");
        Node reyNegro = new Node("rey_negro_modelo");

        Cylinder baseCilindro = new Cylinder(32, 32, 0.058f, 0.007f, true);
        Geometry geoBaseB = new Geometry("rey_base_b", baseCilindro);
        Geometry geoBaseN = new Geometry("rey_base_n", baseCilindro.clone());

        java.util.List<com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint> perfil = new java.util.ArrayList<>();
        float y0 = 0.007f;
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.001f, y0));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.074f, y0 + 0.006f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.084f, y0 + 0.016f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.082f, y0 + 0.026f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.078f, y0 + 0.034f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.084f, y0 + 0.041f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.076f, y0 + 0.048f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.070f, y0 + 0.060f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.066f, y0 + 0.080f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.060f, y0 + 0.105f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.054f, y0 + 0.122f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.058f, y0 + 0.129f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.052f, y0 + 0.136f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.048f, y0 + 0.150f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.170f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.185f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.044f, y0 + 0.192f));
        perfil.add(new com.mycompany.ajedrez_ia.LatheMesh.ProfilePoint(0.040f, y0 + 0.199f));

        com.mycompany.ajedrez_ia.LatheMesh cuerpoLathe = new com.mycompany.ajedrez_ia.LatheMesh(perfil, 64, true, true);
        Geometry geoCuerpoB = new Geometry("rey_cuerpo_b", cuerpoLathe);
        Geometry geoCuerpoN = new Geometry("rey_cuerpo_n", cuerpoLathe.clone());

        Box brazoH = new Box(0.024f, 0.0055f, 0.0055f);
        Box brazoV = new Box(0.0055f, 0.024f, 0.0055f);
        Box centro = new Box(0.009f, 0.009f, 0.009f);
        Cylinder platoCruz = new Cylinder(28, 28, 0.024f, 0.008f, true);
        Sphere finialRey = new Sphere(20, 22, 0.012f);

        Geometry geoCruzH1B = new Geometry("cruz_h1_b", brazoH);
        Geometry geoCruzH2B = new Geometry("cruz_h2_b", brazoH.clone());
        Geometry geoCruzV1B = new Geometry("cruz_v1_b", brazoV);
        Geometry geoCruzV2B = new Geometry("cruz_v2_b", brazoV.clone());
        Geometry geoCentroCruzB = new Geometry("centro_cruz_b", centro);
        Geometry geoPlatoCruzB = new Geometry("plato_cruz_b", platoCruz);
        Geometry geoFinialReyB = new Geometry("finial_rey_b", finialRey);

        Geometry geoCruzH1N = new Geometry("cruz_h1_n", brazoH.clone());
        Geometry geoCruzH2N = new Geometry("cruz_h2_n", brazoH.clone());
        Geometry geoCruzV1N = new Geometry("cruz_v1_n", brazoV.clone());
        Geometry geoCruzV2N = new Geometry("cruz_v2_n", brazoV.clone());
        Geometry geoCentroCruzN = new Geometry("centro_cruz_n", centro.clone());
        Geometry geoPlatoCruzN = new Geometry("plato_cruz_n", platoCruz.clone());
        Geometry geoFinialReyN = new Geometry("finial_rey_n", finialRey.clone());

        aplicarMaterialPiezaMejorado(geoBaseB, geoBaseN);
        aplicarMaterialPiezaMejorado(geoCuerpoB, geoCuerpoN);
        aplicarMaterialPiezaMejorado(geoCruzH1B, geoCruzH1N);
        aplicarMaterialPiezaMejorado(geoCruzH2B, geoCruzH2N);
        aplicarMaterialPiezaMejorado(geoCruzV1B, geoCruzV1N);
        aplicarMaterialPiezaMejorado(geoCruzV2B, geoCruzV2N);
        aplicarMaterialPiezaMejorado(geoCentroCruzB, geoCentroCruzN);
        aplicarMaterialPiezaMejorado(geoPlatoCruzB, geoPlatoCruzN);
        aplicarMaterialPiezaMejorado(geoFinialReyB, geoFinialReyN);

        geoBaseB.setLocalTranslation(0, 0.0035f, 0);
        geoBaseN.setLocalTranslation(0, 0.0035f, 0);
        geoCuerpoB.setLocalTranslation(0, 0, 0);
        geoCuerpoN.setLocalTranslation(0, 0,0);

        float alturaCruz = y0 + 0.226f;
        geoCentroCruzB.setLocalTranslation(0, alturaCruz, 0);
        geoCruzH1B.setLocalTranslation(-0.024f, alturaCruz, 0);
        geoCruzH2B.setLocalTranslation(0.024f, alturaCruz, 0);
        geoCruzV1B.setLocalTranslation(0, alturaCruz + 0.024f, 0);
        geoCruzV2B.setLocalTranslation(0, alturaCruz - 0.024f, 0);
        geoPlatoCruzB.setLocalTranslation(0, alturaCruz - 0.014f, 0);
        geoFinialReyB.setLocalTranslation(0, alturaCruz + 0.036f, 0);

        geoCentroCruzN.setLocalTranslation(0, alturaCruz, 0);
        geoCruzH1N.setLocalTranslation(-0.024f, alturaCruz, 0);
        geoCruzH2N.setLocalTranslation(0.024f, alturaCruz, 0);
        geoCruzV1N.setLocalTranslation(0, alturaCruz + 0.024f, 0);
        geoCruzV2N.setLocalTranslation(0, alturaCruz - 0.024f, 0);
        geoPlatoCruzN.setLocalTranslation(0, alturaCruz - 0.014f, 0);
        geoFinialReyN.setLocalTranslation(0, alturaCruz + 0.036f, 0);

        reyBlanco.attachChild(geoBaseB);
        reyBlanco.attachChild(geoCuerpoB);
        reyBlanco.attachChild(geoCentroCruzB);
        reyBlanco.attachChild(geoCruzH1B);
        reyBlanco.attachChild(geoCruzH2B);
        reyBlanco.attachChild(geoCruzV1B);
        reyBlanco.attachChild(geoCruzV2B);
        reyBlanco.attachChild(geoPlatoCruzB);
        reyBlanco.attachChild(geoFinialReyB);

        reyNegro.attachChild(geoBaseN);
        reyNegro.attachChild(geoCuerpoN);
        reyNegro.attachChild(geoCentroCruzN);
        reyNegro.attachChild(geoCruzH1N);
        reyNegro.attachChild(geoCruzH2N);
        reyNegro.attachChild(geoCruzV1N);
        reyNegro.attachChild(geoCruzV2N);
        reyNegro.attachChild(geoPlatoCruzN);
        reyNegro.attachChild(geoFinialReyN);

        configurarSombras(reyBlanco);
        configurarSombras(reyNegro);

        modelosPiezasBlancas.put("rey", reyBlanco);
        modelosPiezasNegras.put("rey", reyNegro);
    }

    private void aplicarMaterialPiezaMejorado(Geometry geometriaBlanca, Geometry geometriaNegra) {
        Material materialBlanco = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialBlanco.setBoolean("UseMaterialColors", true);
        materialBlanco.setColor("Diffuse", new ColorRGBA(0.95f, 0.94f, 0.92f, 1.0f));
        materialBlanco.setColor("Ambient", new ColorRGBA(0.85f, 0.85f, 0.83f, 1.0f));
        materialBlanco.setColor("Specular", new ColorRGBA(0.3f, 0.3f, 0.3f, 1.0f));
        materialBlanco.setFloat("Shininess", 20f);
        materialBlanco.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
        materialBlanco.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Off);
        materialBlanco.getAdditionalRenderState().setDepthWrite(true);
        materialBlanco.getAdditionalRenderState().setDepthTest(true);
        geometriaBlanca.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Opaque);
        geometriaBlanca.setMaterial(materialBlanco);

        Material materialNegro = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialNegro.setBoolean("UseMaterialColors", true);
        materialNegro.setColor("Diffuse", new ColorRGBA(0.12f, 0.10f, 0.08f, 1.0f));
        materialNegro.setColor("Ambient", new ColorRGBA(0.35f, 0.32f, 0.30f, 1.0f));
        materialNegro.setColor("Specular", new ColorRGBA(0.15f, 0.15f, 0.15f, 1.0f));
        materialNegro.setFloat("Shininess", 20f);
        materialNegro.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
        materialNegro.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Off);
        materialNegro.getAdditionalRenderState().setDepthWrite(true);
        materialNegro.getAdditionalRenderState().setDepthTest(true);
        geometriaNegra.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Opaque);
        geometriaNegra.setMaterial(materialNegro);
    }

    private void configurarSombras(Node pieza) {
        pieza.setShadowMode(ShadowMode.CastAndReceive);
        for (Spatial hijo : pieza.getChildren()) {
            hijo.setShadowMode(ShadowMode.CastAndReceive);
        }
    }

    private void colocarPiezasInicio() {
        nodoPiezasBlancas.detachAllChildren();
        nodoPiezasNegras.detachAllChildren();

        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 8; j++) {
                estadoTablero[i][j] = null;
            }
        }

        for (int col = 0; col < 8; col++) {
            colocarPieza("peon", false, 1, col);
            colocarPieza("peon", true, 6, col);
        }

        colocarPieza("torre", false, 0, 0);
        colocarPieza("torre", false, 0, 7);
        colocarPieza("torre", true, 7, 0);
        colocarPieza("torre", true, 7, 7);

        colocarPieza("caballo", false, 0, 1);
        colocarPieza("caballo", false, 0, 6);
        colocarPieza("caballo", true, 7, 1);
        colocarPieza("caballo", true, 7, 6);

        colocarPieza("alfil", false, 0, 2);
        colocarPieza("alfil", false, 0, 5);
        colocarPieza("alfil", true, 7, 2);
        colocarPieza("alfil", true, 7, 5);

        colocarPieza("dama", false, 0, 3);
        colocarPieza("dama", true, 7, 3);

        colocarPieza("rey", false, 0, 4);
        colocarPieza("rey", true, 7, 4);
    }

    private void colocarPieza(String tipo, boolean esBlanca, int fila, int columna) {
        Node nodoPieza = new Node("pieza_" + tipo + "_" + (esBlanca ? "blanca" : "negra") + "_" + fila + "_" + columna);

        Node modelo = clonarModeloSeguro(tipo, esBlanca);
        nodoPieza.attachChild(modelo);

        nodoPieza.setLocalTranslation(
                (columna - 3.5f) * TAMANIO_CASILLA,
                ALTURA_CASILLA,
                (fila - 3.5f) * TAMANIO_CASILLA);

        if (esBlanca) {
            nodoPiezasBlancas.attachChild(nodoPieza);
        } else {
            nodoPiezasNegras.attachChild(nodoPieza);
        }

        Pieza pieza = new Pieza(tipo, esBlanca, nodoPieza);
        estadoTablero[fila][columna] = pieza;
    }

    private Node clonarModeloSeguro(String tipo, boolean esBlanca) {
        Map<String, Spatial> modelos = esBlanca ? modelosPiezasBlancas : modelosPiezasNegras;
        Spatial original = modelos.get(tipo);
        if (original == null) {
            System.err.println("ERROR: No se encontró el modelo para " + tipo);
            return new Node("modelo_faltante");
        }
        return (Node) original.clone();
    }

    private void forzarOpacoEnArbol(Spatial nodo) {
        if (nodo instanceof Geometry) {
            Geometry g = (Geometry) nodo;
            Material m = g.getMaterial();
            if (m != null) {
                m.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Off);
                m.getAdditionalRenderState().setDepthWrite(true);
                m.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
            }
            g.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Opaque);
        } else if (nodo instanceof Node) {
            Node n = (Node) nodo;
            for (Spatial hijo : n.getChildren()) {
                forzarOpacoEnArbol(hijo);
            }
        }
    }

    private void configurarInputMouse() {
        inputManager.addMapping(ACCION_SELECCIONAR, new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
        inputManager.addListener(this, ACCION_SELECCIONAR);

        inputManager.addMapping("MenuPausa", new KeyTrigger(KeyInput.KEY_ESCAPE));
        inputManager.addListener(new ActionListener() {
            @Override
            public void onAction(String name, boolean isPressed, float tpf) {
                if (name.equals("MenuPausa") && isPressed && !esperandoPromocion) {
                    if (overlayUI != null) {
                        overlayUI.mostrarMenuPausa(javax.swing.JDialog.ModalityType.MODELESS);
                    }
                }
            }
        }, "MenuPausa");
    }

    @Override
    public void onAction(String name, boolean isPressed, float tpf) {
        if (!name.equals(ACCION_SELECCIONAR) || !isPressed || esperandoPromocion || juegoTerminado) {
            return;
        }

        if (playingAgainstAI && esTurnoIA()) {
            System.out.println("[BLOQUEO] Es turno de la IA, el jugador no puede mover.");
            return;
        }

        CollisionResults results = new CollisionResults();
        Vector2f click2d = inputManager.getCursorPosition();
        Vector3f click3d = cam.getWorldCoordinates(new Vector2f(click2d.x, click2d.y), 0f).clone();
        Vector3f dir = cam.getWorldCoordinates(new Vector2f(click2d.x, click2d.y), 1f).subtractLocal(click3d).normalizeLocal();
        Ray ray = new Ray(click3d, dir);
        nodoTablero.collideWith(ray, results);

        if (results.size() > 0) {
            Geometry casillaClickeada = results.getClosestCollision().getGeometry();
            String nombre = casillaClickeada.getName();
            
            if (nombre.startsWith("Casilla_")) {
                String[] partes = nombre.split("_");
                int fila = Integer.parseInt(partes[1]);
                int columna = Integer.parseInt(partes[2]);

                if (piezaSeleccionada == null) {
                    seleccionarPieza(fila, columna);
                } else {
                    moverPieza(fila, columna);
                }
            }
        }
    }

    private void seleccionarPieza(int fila, int columna) {
        Pieza pieza = estadoTablero[fila][columna];
        
        if (pieza == null || pieza.esBlanca() != turnoBlancas) {
            return;
        }

        piezaSeleccionada = pieza.getNodo();
        filaOrigen = fila;
        columnaOrigen = columna;

        Geometry casilla = casillas[fila][columna];
        casilla.setMaterial(materialCasillaSeleccionada);

        resaltarMovimientosPosibles(fila, columna);
    }

    private void resaltarMovimientosPosibles(int fila, int columna) {
        limpiarCasillasResaltadas();

        Pieza pieza = estadoTablero[fila][columna];
        if (pieza == null) return;

        List<int[]> movimientos = new ArrayList<>();
        generarMovimientosPieza(movimientos, fila, columna, pieza);

        for (int[] mov : movimientos) {
            int filaDestino = mov[0];
            int columnaDestino = mov[1];

            Pieza piezaDestino = estadoTablero[filaDestino][columnaDestino];
            if (piezaDestino != null && piezaDestino.getTipo().equals("rey") && 
                piezaDestino.esBlanca() != pieza.esBlanca()) {
                continue;
            }

            Pieza temp = estadoTablero[filaDestino][columnaDestino];
            estadoTablero[filaDestino][columnaDestino] = pieza;
            estadoTablero[fila][columna] = null;

            int[] posRey = encontrarRey(pieza.esBlanca());
            boolean enJaque = false;
            if (posRey != null) {
                enJaque = esCasillaAtacada(posRey[0], posRey[1], pieza.esBlanca());
            }

            estadoTablero[fila][columna] = pieza;
            estadoTablero[filaDestino][columnaDestino] = temp;

            if (!enJaque) {
                Geometry casilla = casillas[filaDestino][columnaDestino];
                casilla.setMaterial(materialMovimientoPosible);
                casillasResaltadas.add(casilla);
            }
        }
    }

    private void limpiarCasillasResaltadas() {
        for (Geometry casilla : casillasResaltadas) {
            ColorRGBA colorOriginal = casilla.getUserData("colorOriginal");
            if (colorOriginal != null) {
                Material mat = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
                mat.setBoolean("UseMaterialColors", true);
                mat.setColor("Diffuse", colorOriginal);
                mat.setColor("Ambient", colorOriginal);
                mat.setColor("Specular", new ColorRGBA(1f, 1f, 1f, 1f));
                mat.setFloat("Shininess", 64f);
                casilla.setMaterial(mat);
            }
        }
        casillasResaltadas.clear();

        if (filaOrigen >= 0 && columnaOrigen >= 0) {
            Geometry casillaOrigen = casillas[filaOrigen][columnaOrigen];
            ColorRGBA colorOriginal = casillaOrigen.getUserData("colorOriginal");
            if (colorOriginal != null) {
                Material mat = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
                mat.setBoolean("UseMaterialColors", true);
                mat.setColor("Diffuse", colorOriginal);
                mat.setColor("Ambient", colorOriginal);
                mat.setColor("Specular", new ColorRGBA(1f, 1f, 1f, 1f));
                mat.setFloat("Shininess", 64f);
                casillaOrigen.setMaterial(mat);
            }
        }
    }

    private void moverPieza(int filaDestino, int columnaDestino) {
        if (piezaSeleccionada == null) return;

        Pieza piezaMovida = estadoTablero[filaOrigen][columnaOrigen];
        if (piezaMovida == null) {
            limpiarCasillasResaltadas();
            piezaSeleccionada = null;
            return;
        }

            // Detectar si el movimiento es captura al paso
            boolean esCapturaAlPaso = false;
            int filaPeonCapturado = -1, columnaPeonCapturado = -1;
            if (piezaMovida.getTipo().equals("peon") && puedeCapturarAlPaso && ultimoMovimientoPeon != null) {
                if (columnaDestino != columnaOrigen && estadoTablero[filaDestino][columnaDestino] == null) {
                    filaPeonCapturado = piezaMovida.esBlanca() ? filaDestino + 1 : filaDestino - 1;
                    columnaPeonCapturado = columnaDestino;
                    Pieza peonRival = estadoTablero[filaPeonCapturado][columnaPeonCapturado];
                    if (peonRival != null && peonRival.getTipo().equals("peon") && peonRival.esBlanca() != piezaMovida.esBlanca()) {
                        esCapturaAlPaso = true;
                    }
                }
            }
        List<int[]> movimientosPosibles = new ArrayList<>();
        generarMovimientosPieza(movimientosPosibles, filaOrigen, columnaOrigen, piezaMovida);

        boolean movimientoValido = false;
        for (int[] mov : movimientosPosibles) {
            if (mov[0] == filaDestino && mov[1] == columnaDestino) {
                Pieza temp = estadoTablero[filaDestino][columnaDestino];
                
                if (temp != null && temp.getTipo().equals("rey") && temp.esBlanca() != piezaMovida.esBlanca()) {
                    System.err.println("ERROR: Intento de capturar el rey enemigo bloqueado");
                    limpiarCasillasResaltadas();
                    piezaSeleccionada = null;
                    return;
                }
                
                estadoTablero[filaDestino][columnaDestino] = piezaMovida;
                estadoTablero[filaOrigen][columnaOrigen] = null;

                int[] posRey = encontrarRey(piezaMovida.esBlanca());
                boolean enJaque = false;
                if (posRey != null) {
                    enJaque = esCasillaAtacada(posRey[0], posRey[1], piezaMovida.esBlanca());
                }

                estadoTablero[filaOrigen][columnaOrigen] = piezaMovida;
                estadoTablero[filaDestino][columnaDestino] = temp;

                if (!enJaque) {
                    movimientoValido = true;
                }
                break;
            }
        }

        if (!movimientoValido) {
            limpiarCasillasResaltadas();
            piezaSeleccionada = null;
            return;
        }

        Pieza piezaCapturada = estadoTablero[filaDestino][columnaDestino];
        lastMoveWasCapture = (piezaCapturada != null);
        lastMoveWasPawn = piezaMovida.getTipo().equals("peon");

            // Captura al paso: solo si corresponde
            if (esCapturaAlPaso) {
                Pieza peonRival = estadoTablero[filaPeonCapturado][columnaPeonCapturado];
                if (peonRival != null) {
                    if (peonRival.esBlanca()) {
                        piezasBlancasCapturadas.add(peonRival);
                        nodoPiezasBlancas.detachChild(peonRival.getNodo());
                    } else {
                        piezasNegrasCapturadas.add(peonRival);
                        nodoPiezasNegras.detachChild(peonRival.getNodo());
                    }
                    estadoTablero[filaPeonCapturado][columnaPeonCapturado] = null;
                }
                lastMoveWasCapture = true;
            }
        if (piezaCapturada != null) {
            if (piezaCapturada.esBlanca()) {
                piezasBlancasCapturadas.add(piezaCapturada);
                nodoPiezasBlancas.detachChild(piezaCapturada.getNodo());
            } else {
                piezasNegrasCapturadas.add(piezaCapturada);
                nodoPiezasNegras.detachChild(piezaCapturada.getNodo());
            }
        }

        if (piezaMovida.getTipo().equals("rey")) {
            int desplazamiento = columnaDestino - columnaOrigen;
            if (Math.abs(desplazamiento) == 2) {
                realizarEnroque(filaDestino, columnaDestino, desplazamiento > 0);
            }
            
            if (piezaMovida.esBlanca()) {
                reyBlancoMovido = true;
            } else {
                reyNegroMovido = true;
            }
        }

        if (piezaMovida.getTipo().equals("torre")) {
            if (piezaMovida.esBlanca()) {
                if (filaOrigen == 7 && columnaOrigen == 0) torreBlancaIzqMovida = true;
                if (filaOrigen == 7 && columnaOrigen == 7) torreBlancaDerMovida = true;
            } else {
                if (filaOrigen == 0 && columnaOrigen == 0) torreNegraIzqMovida = true;
                if (filaOrigen == 0 && columnaOrigen == 7) torreNegraDerMovida = true;
            }
        }

        // Reemplaza la sección de promoción de peón en el método moverPieza()
// Aproximadamente en la línea 1086-1140

if (piezaMovida.getTipo().equals("peon")) {
    if (Math.abs(filaDestino - filaOrigen) == 2) {
        ultimoMovimientoPeon = new int[]{filaOrigen, columnaOrigen, filaDestino, columnaDestino};
        puedeCapturarAlPaso = true;
    } else {
        puedeCapturarAlPaso = false;
        ultimoMovimientoPeon = null;
    }
    
    // Si el peón llega a la última fila, mostrar menú de promoción y esperar selección
    if ((piezaMovida.esBlanca() && filaDestino == 0) || (!piezaMovida.esBlanca() && filaDestino == 7)) {
        // PRIMERO: Realizar el movimiento físico del peón
        estadoTablero[filaDestino][columnaDestino] = piezaMovida;
        estadoTablero[filaOrigen][columnaOrigen] = null;
        
        piezaSeleccionada.setLocalTranslation(
            (columnaDestino - 3.5f) * TAMANIO_CASILLA,
            ALTURA_CASILLA,
            (filaDestino - 3.5f) * TAMANIO_CASILLA);
        
        // SEGUNDO: Marcar que estamos esperando promoción
        esperandoPromocion = true;
        filaPeonPromocion = filaDestino;
        columnaPeonPromocion = columnaDestino;
        
        if (overlayUI != null) {
            String color = piezaMovida.esBlanca() ? "blancas" : "negras";
            final boolean esBlanca = piezaMovida.esBlanca();
            
            javax.swing.SwingUtilities.invokeLater(() -> {
                overlayUI.mostrarMenuPromocionPeon(color, tipoPromocion -> {
                    // TERCERO: Eliminar el peón y crear la nueva pieza
                    Pieza peonAPromover = estadoTablero[filaPeonPromocion][columnaPeonPromocion];
                    
                    if (peonAPromover != null) {
                        // Eliminar el nodo del peón del escenario
                        Node nodoPadre = peonAPromover.esBlanca() ? nodoPiezasBlancas : nodoPiezasNegras;
                        nodoPadre.detachChild(peonAPromover.getNodo());
                        
                        // Limpiar la casilla
                        estadoTablero[filaPeonPromocion][columnaPeonPromocion] = null;
                    }
                    
                    // Crear la nueva pieza promocionada
                    Node modeloNuevo = clonarModeloSeguro(tipoPromocion, esBlanca);
                    if (modeloNuevo.getName().equals("modelo_faltante")) {
                        JOptionPane.showMessageDialog(null, "No se encontró el modelo para la pieza: " + tipoPromocion,
                            "Error de promoción", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    Node nodoNuevaPieza = new Node("pieza_" + tipoPromocion + "_promocionada_" + 
                                                    filaPeonPromocion + "_" + columnaPeonPromocion);
                    nodoNuevaPieza.attachChild(modeloNuevo);

                    // Posicionar la nueva pieza
                    nodoNuevaPieza.setLocalTranslation(
                        (columnaPeonPromocion - 3.5f) * TAMANIO_CASILLA,
                        ALTURA_CASILLA,
                        (filaPeonPromocion - 3.5f) * TAMANIO_CASILLA);

                    // Crear el objeto Pieza y añadirlo al tablero
                    Pieza nuevaPieza = new Pieza(tipoPromocion, esBlanca, nodoNuevaPieza);
                    estadoTablero[filaPeonPromocion][columnaPeonPromocion] = nuevaPieza;

                    // Añadir al nodo padre correspondiente
                    Node nodoPadreNuevo = esBlanca ? nodoPiezasBlancas : nodoPiezasNegras;
                    nodoPadreNuevo.attachChild(nodoNuevaPieza);
                    
                    // Limpiar estado de selección
                    piezaSeleccionada = null;
                    limpiarCasillasResaltadas();
                    
                    // Finalizar promoción
                    esperandoPromocion = false;
                    
                    // Actualizar estadísticas
                    if (turnoBlancas) {
                        movimientosBlancas++;
                    } else {
                        movimientosNegras++;
                    }
                    
                    ultimaJugada = convertirNotacionAjedrez(filaOrigen, columnaOrigen) + "-" + 
                                  convertirNotacionAjedrez(filaPeonPromocion, columnaPeonPromocion) + 
                                  "=" + tipoPromocion.toUpperCase().charAt(0);
                    
                    // Verificar estado del juego y cambiar turno
                    verificarEstadoJuego();
                    turnoBlancas = !turnoBlancas;
                    actualizarUIOverlay();
                    
                    // Si es turno de la IA, solicitar movimiento
                    if (playingAgainstAI && esTurnoIA()) {
                        solicitarMovimientoIA();
                    }
                });
            });
        }
        return; // IMPORTANTE: Salir aquí para no ejecutar el código siguiente
    }
}
        estadoTablero[filaDestino][columnaDestino] = piezaMovida;
        estadoTablero[filaOrigen][columnaOrigen] = null;

        piezaSeleccionada.setLocalTranslation(
                (columnaDestino - 3.5f) * TAMANIO_CASILLA,
                ALTURA_CASILLA,
                (filaDestino - 3.5f) * TAMANIO_CASILLA);

        if (turnoBlancas) {
            movimientosBlancas++;
        } else {
            movimientosNegras++;
        }

        ultimaJugada = convertirNotacionAjedrez(filaOrigen, columnaOrigen) + "-" + 
                      convertirNotacionAjedrez(filaDestino, columnaDestino);

        limpiarCasillasResaltadas();
        piezaSeleccionada = null;

        if (!esperandoPromocion) {
                verificarEstadoJuego();
                turnoBlancas = !turnoBlancas;
                actualizarUIOverlay();

                // Rotar tablero en modo 2 jugadores
                if (modoVsJugador && !playingAgainstAI) {
                    iniciarAnimacionRotacionTablero();
                }

                if (playingAgainstAI && esTurnoIA()) {
                    solicitarMovimientoIA();
                }
        }
    }

    private void realizarEnroque(int fila, int columnaRey, boolean ladoCorto) {
        int columnaTorre = ladoCorto ? 7 : 0;
        int nuevaColumnaTorre = ladoCorto ? columnaRey - 1 : columnaRey + 1;

        Pieza torre = estadoTablero[fila][columnaTorre];
        if (torre != null) {
            estadoTablero[fila][nuevaColumnaTorre] = torre;
            estadoTablero[fila][columnaTorre] = null;

            torre.getNodo().setLocalTranslation(
                    (nuevaColumnaTorre - 3.5f) * TAMANIO_CASILLA,
                    ALTURA_CASILLA,
                    (fila - 3.5f) * TAMANIO_CASILLA);
        }
    }

    private void verificarEstadoJuego() {
        boolean colorActual = !turnoBlancas;
        int[] posRey = encontrarRey(colorActual);

        if (posRey != null) {
            reyEnJaque = esCasillaAtacada(posRey[0], posRey[1], colorActual);

            if (reyEnJaque) {
                if (!tieneMovimientosLegales(colorActual)) {
                    esJaqueMate = true;
                    juegoTerminado = true;
                    nombreGanador = turnoBlancas ? "BLANCAS" : "NEGRAS";
                    System.out.println("¡JAQUE MATE! Gana: " + nombreGanador);
                    // Mostrar menú Jaque Mate
                    if (overlayUI != null) {
                        javax.swing.SwingUtilities.invokeLater(() -> {
                            overlayUI.mostrarMenuVictoria(nombreGanador, "jaque");
                        });
                    }
                }
            } else {
                if (!tieneMovimientosLegales(colorActual)) {
                    juegoTerminado = true;
                    System.out.println("¡AHOGADO! Tablas.");
                    // Mostrar menú Tablas
                    if (overlayUI != null) {
                        javax.swing.SwingUtilities.invokeLater(() -> {
                            overlayUI.mostrarMenuTablas();
                        });
                    }
                }
            }
        }

        // Tablas por material insuficiente
        if (esMaterialInsuficiente()) {
            juegoTerminado = true;
            System.out.println("¡Tablas por material insuficiente!");
            if (overlayUI != null) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    overlayUI.mostrarMenuTablas();
                });
            }
        }

        if (lastMoveWasCapture || lastMoveWasPawn) {
            halfMoveClock = 0;
        } else {
            halfMoveClock++;
            if (halfMoveClock >= 100) {
                juegoTerminado = true;
                System.out.println("¡Regla de las 50 jugadas! Tablas.");
                // Mostrar menú Tablas
                if (overlayUI != null) {
                    javax.swing.SwingUtilities.invokeLater(() -> {
                        overlayUI.mostrarMenuTablas();
                    });
                }
            }
        }

        // Promoción de peón
        if (esperandoPromocion && overlayUI != null) {
            javax.swing.SwingUtilities.invokeLater(() -> {
            overlayUI.mostrarMenuPromocionPeon("blancas", null); // Ajusta el color y la acción según tu lógica
                // Procesar la elección aquí si es necesario
            });
        }

        registrarPosicion();
    }

    private boolean tieneMovimientosLegales(boolean esBlancas) {
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                Pieza pieza = estadoTablero[f][c];
                if (pieza != null && pieza.esBlanca() == esBlancas) {
                    List<int[]> movimientos = new ArrayList<>();
                    generarMovimientosPieza(movimientos, f, c, pieza);
                    
                    for (int[] mov : movimientos) {
                        Pieza temp = estadoTablero[mov[0]][mov[1]];
                        if (temp != null && temp.getTipo().equals("rey") && temp.esBlanca() != esBlancas) {
                            continue;
                        }
                        
                        estadoTablero[mov[0]][mov[1]] = pieza;
                        estadoTablero[f][c] = null;

                        int[] posRey = encontrarRey(esBlancas);
                        boolean enJaque = false;
                        if (posRey != null) {
                            enJaque = esCasillaAtacada(posRey[0], posRey[1], esBlancas);
                        }

                        estadoTablero[f][c] = pieza;
                        estadoTablero[mov[0]][mov[1]] = temp;

                        if (!enJaque) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private void registrarPosicion() {
        String posicion = generarFEN();
        positionCounts.put(posicion, positionCounts.getOrDefault(posicion, 0) + 1);
        
        if (positionCounts.get(posicion) >= 3) {
            juegoTerminado = true;
            System.out.println("¡Repetición triple! Tablas.");
            if (overlayUI != null) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    overlayUI.mostrarMenuTablas();
                });
            }
        }
    }

    // Detecta tablas por material insuficiente (rey vs rey, rey vs rey y pieza menor)
    private boolean esMaterialInsuficiente() {
        List<String> piezas = new ArrayList<>();
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                Pieza p = estadoTablero[f][c];
                if (p != null) piezas.add(p.getTipo() + (p.esBlanca() ? "B" : "N"));
            }
        }
        // Solo reyes
        if (piezas.size() == 2 && piezas.contains("reyB") && piezas.contains("reyN")) return true;
        // Rey y pieza menor vs rey
        if (piezas.size() == 3 && piezas.contains("reyB") && piezas.contains("reyN")) {
            if (piezas.contains("alfilB") || piezas.contains("alfilN") || piezas.contains("caballoB") || piezas.contains("caballoN")) return true;
        }
        // Rey y alfil vs rey y alfil (mismo color)
        if (piezas.size() == 4 && piezas.contains("reyB") && piezas.contains("reyN") && piezas.contains("alfilB") && piezas.contains("alfilN")) {
            // Aquí podrías agregar lógica para verificar si los alfiles están en el mismo color
            return true;
        }
        return false;
    }

    private String generarFEN() {
        StringBuilder fen = new StringBuilder();
        for (int fila = 0; fila < 8; fila++) {
            int emptyCount = 0;
            for (int col = 0; col < 8; col++) {
                if (estadoTablero[fila][col] == null) {
                    emptyCount++;
                } else {
                    if (emptyCount > 0) {
                        fen.append(emptyCount);
                        emptyCount = 0;
                    }
                    Pieza pieza = estadoTablero[fila][col];
                    char simbolo = getTipoFEN(pieza.getTipo());
                    fen.append(pieza.esBlanca() ? simbolo : Character.toLowerCase(simbolo));
                }
            }
            if (emptyCount > 0) {
                fen.append(emptyCount);
            }
            if (fila < 7) {
                fen.append('/');
            }
        }
        return fen.toString();
    }

    private char getTipoFEN(String tipo) {
        switch (tipo) {
            case "peon": return 'P';
            case "torre": return 'R';
            case "caballo": return 'N';
            case "alfil": return 'B';
            case "dama": return 'Q';
            case "rey": return 'K';
            default: return 'Q';
        }
    }

    private String convertirNotacionAjedrez(int fila, int columna) {
        char col = (char) ('a' + columna);
        int row = 8 - fila;
        return "" + col + row;
    }

    private void generarMovimientosPieza(List<int[]> movimientos, int fila, int columna, Pieza pieza) {
        if (pieza == null) return;
        
        switch (pieza.getTipo()) {
            case "peon":
                generarMovimientosPeon(movimientos, fila, columna, pieza.esBlanca());
                break;
            case "torre":
                generarMovimientosTorre(movimientos, fila, columna, pieza.esBlanca());
                break;
            case "caballo":
                generarMovimientosCaballo(movimientos, fila, columna, pieza.esBlanca());
                break;
            case "alfil":
                generarMovimientosAlfil(movimientos, fila, columna, pieza.esBlanca());
                break;
            case "dama":
                generarMovimientosDama(movimientos, fila, columna, pieza.esBlanca());
                break;
            case "rey":
                generarMovimientosRey(movimientos, fila, columna, pieza.esBlanca());
                break;
        }
    }

    private void generarMovimientosPeon(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        int direccion = esBlanca ? -1 : 1;
        int filaInicial = esBlanca ? 6 : 1;

        int nuevaFila = fila + direccion;
        if (nuevaFila >= 0 && nuevaFila < 8 && estadoTablero[nuevaFila][columna] == null) {
            movimientos.add(new int[]{nuevaFila, columna});

            if (fila == filaInicial) {
                int filaDoble = fila + 2 * direccion;
                if (estadoTablero[filaDoble][columna] == null) {
                    movimientos.add(new int[]{filaDoble, columna});
                }
            }
        }

        for (int dc = -1; dc <= 1; dc += 2) {
            int nuevaColumna = columna + dc;
            if (nuevaFila >= 0 && nuevaFila < 8 && nuevaColumna >= 0 && nuevaColumna < 8) {
                Pieza piezaDestino = estadoTablero[nuevaFila][nuevaColumna];
                if (piezaDestino != null && piezaDestino.esBlanca() != esBlanca) {
                    movimientos.add(new int[]{nuevaFila, nuevaColumna});
                }
                
                if (puedeCapturarAlPaso && ultimoMovimientoPeon != null) {
                    int filaCaptura = ultimoMovimientoPeon[2];
                    int colCaptura = ultimoMovimientoPeon[3];
                    if (fila == filaCaptura && nuevaColumna == colCaptura) {
                        movimientos.add(new int[]{nuevaFila, nuevaColumna});
                    }
                }
            }
        }
    }

    private void generarMovimientosTorre(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        int[][] direcciones = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] dir : direcciones) {
            int f = fila + dir[0];
            int c = columna + dir[1];
            while (f >= 0 && f < 8 && c >= 0 && c < 8) {
                Pieza piezaDestino = estadoTablero[f][c];
                if (piezaDestino == null) {
                    movimientos.add(new int[]{f, c});
                } else {
                    if (piezaDestino.esBlanca() != esBlanca) {
                        movimientos.add(new int[]{f, c});
                    }
                    break;
                }
                f += dir[0];
                c += dir[1];
            }
        }
    }

    private void generarMovimientosCaballo(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        int[][] saltos = {{-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}};
        for (int[] salto : saltos) {
            int nuevaFila = fila + salto[0];
            int nuevaColumna = columna + salto[1];
            if (nuevaFila >= 0 && nuevaFila < 8 && nuevaColumna >= 0 && nuevaColumna < 8) {
                Pieza piezaDestino = estadoTablero[nuevaFila][nuevaColumna];
                if (piezaDestino == null || piezaDestino.esBlanca() != esBlanca) {
                    movimientos.add(new int[]{nuevaFila, nuevaColumna});
                }
            }
        }
    }

    private void generarMovimientosAlfil(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        int[][] direcciones = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
        for (int[] dir : direcciones) {
            int f = fila + dir[0];
            int c = columna + dir[1];
            while (f >= 0 && f < 8 && c >= 0 && c < 8) {
                Pieza piezaDestino = estadoTablero[f][c];
                if (piezaDestino == null) {
                    movimientos.add(new int[]{f, c});
                } else {
                    if (piezaDestino.esBlanca() != esBlanca) {
                        movimientos.add(new int[]{f, c});
                    }
                    break;
                }
                f += dir[0];
                c += dir[1];
            }
        }
    }

    private void generarMovimientosDama(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        generarMovimientosTorre(movimientos, fila, columna, esBlanca);
        generarMovimientosAlfil(movimientos, fila, columna, esBlanca);
    }

    private void generarMovimientosRey(List<int[]> movimientos, int fila, int columna, boolean esBlanca) {
        for (int df = -1; df <= 1; df++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (df == 0 && dc == 0) continue;
                
                int nuevaFila = fila + df;
                int nuevaColumna = columna + dc;
                
                if (nuevaFila >= 0 && nuevaFila < 8 && nuevaColumna >= 0 && nuevaColumna < 8) {
                    Pieza piezaDestino = estadoTablero[nuevaFila][nuevaColumna];
                    if (piezaDestino == null || piezaDestino.esBlanca() != esBlanca) {
                        movimientos.add(new int[]{nuevaFila, nuevaColumna});
                    }
                }
            }
        }
        
        if (puedeEnrocarCorto(esBlanca)) {
            movimientos.add(new int[]{fila, columna + 2});
        }
        
        if (puedeEnrocarLargo(esBlanca)) {
            movimientos.add(new int[]{fila, columna - 2});
        }
    }

    private boolean puedeEnrocarCorto(boolean esBlanca) {
        int fila = esBlanca ? 7 : 0;
        
        if ((esBlanca && (reyBlancoMovido || torreBlancaDerMovida)) || 
            (!esBlanca && (reyNegroMovido || torreNegraDerMovida))) {
            return false;
        }
        
        if (reyEnJaque) return false;
        
        Pieza torre = estadoTablero[fila][7];
        if (torre == null || !torre.getTipo().equals("torre") || torre.esBlanca() != esBlanca) {
            return false;
        }
        
        for (int col = 5; col <= 6; col++) {
            if (estadoTablero[fila][col] != null) {
                return false;
            }
        }
        
        for (int col = 4; col <= 6; col++) {
            if (esCasillaAtacada(fila, col, esBlanca)) {
                return false;
            }
        }
        
        return true;
    }

    private boolean puedeEnrocarLargo(boolean esBlanca) {
        int fila = esBlanca ? 7 : 0;
        
        if ((esBlanca && (reyBlancoMovido || torreBlancaIzqMovida)) || 
            (!esBlanca && (reyNegroMovido || torreNegraIzqMovida))) {
            return false;
        }
        
        if (reyEnJaque) return false;
        
        Pieza torre = estadoTablero[fila][0];
        if (torre == null || !torre.getTipo().equals("torre") || torre.esBlanca() != esBlanca) {
            return false;
        }
        
        for (int col = 1; col <= 3; col++) {
            if (estadoTablero[fila][col] != null) {
                return false;
            }
        }
        
        for (int col = 2; col <= 4; col++) {
            if (esCasillaAtacada(fila, col, esBlanca)) {
                return false;
            }
        }
        
        return true;
    }

    private boolean esCasillaAtacada(int fila, int columna, boolean porColor) {
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                Pieza pieza = estadoTablero[f][c];
                if (pieza != null && pieza.esBlanca() != porColor) {
                    List<int[]> movimientos = new ArrayList<>();
                    
                    if (pieza.getTipo().equals("rey")) {
                        for (int df = -1; df <= 1; df++) {
                            for (int dc = -1; dc <= 1; dc++) {
                                if (df == 0 && dc == 0) continue;
                                int nf = f + df;
                                int nc = c + dc;
                                if (nf >= 0 && nf < 8 && nc >= 0 && nc < 8) {
                                    movimientos.add(new int[]{nf, nc});
                                }
                            }
                        }
                    } else {
                        generarMovimientosPieza(movimientos, f, c, pieza);
                    }
                    
                    for (int[] mov : movimientos) {
                        if (mov[0] == fila && mov[1] == columna) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private int[] encontrarRey(boolean esBlanca) {
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                Pieza pieza = estadoTablero[f][c];
                if (pieza != null && pieza.getTipo().equals("rey") && pieza.esBlanca() == esBlanca) {
                    return new int[]{f, c};
                }
            }
        }
        return null;
    }

    private void iniciarConexionIA() {
        new Thread(() -> {
            try {
                System.out.println("[TableroAjedrez3D] Esperando que el servidor de IA esté listo...");
                Thread.sleep(3000);

                int intentos = 0;
                boolean conectado = false;
                while (!conectado && intentos < 10) {
                    System.out.println("[TableroAjedrez3D] Conectando con servidor de IA... (intento " + (intentos+1) + ")");
                    aiGameManager = new AIGameManager(playerName);
                    conectado = aiGameManager.startNewGame(aiDifficulty, aiPlaysWhite);
                    if (!conectado) {
                        Thread.sleep(1000);
                    }
                    intentos++;
                }
                
                if (!conectado) {
                    System.err.println("✗ No se pudo conectar con el servidor de IA tras " + intentos + " intentos");
                    System.err.println("Asegúrate de que el servidor Python esté ejecutándose:");
                    System.err.println("  python main_ai.py server");
                    playingAgainstAI = false;
                    return;
                }

                System.out.println("✓ Conectado con IA en 127.0.0.1:5555");
                System.out.println("✓ Listo para jugar contra IA nivel: " + aiDifficulty.getDisplayName());

                if (aiPlaysWhite && turnoBlancas) {
                    System.out.println("╔═══════════════════════════════════════╗");
                    System.out.println("║  LA IA INICIARÁ CON PIEZAS BLANCAS... ║");
                    System.out.println("╚═══════════════════════════════════════╝");
                    Thread.sleep(1500);
                    solicitarMovimientoIA();
                }
            } catch (InterruptedException e) {
                System.err.println("Conexión interrumpida: " + e.getMessage());
            } catch (Exception e) {
                System.err.println("Error al conectar con la IA: " + e.getMessage());
                e.printStackTrace();
                playingAgainstAI = false;
            }
        }, "AI-Connection-Thread").start();
    }

    private boolean esTurnoIA() {
        return (aiPlaysWhite && turnoBlancas) || (!aiPlaysWhite && !turnoBlancas);
    }

    private void solicitarMovimientoIA() {
        if (esJaqueMate || juegoTerminado) {
            System.out.println(">>> No se puede solicitar movimiento a IA: la partida ha terminado");
            return;
        }
        
        if (!esTurnoIA() || aiMoving) {
            return;
        }

        System.out.println("[TableroAjedrez3D] === SOLICITANDO MOVIMIENTO A LA IA ===");

        new Thread(() -> {
            try {
                int intentos = 0;
                while ((aiGameManager == null || !aiGameManager.isConnected()) && intentos < 30) {
                    if (intentos == 0) {
                        System.out.println("[TableroAjedrez3D] >>> Esperando a que la conexión con IA esté lista...");
                    }
                    if (aiGameManager == null) {
                        iniciarConexionIA();
                    }
                    Thread.sleep(200);
                    intentos++;
                }
                
                if (aiGameManager == null || !aiGameManager.isConnected()) {
                    System.err.println("⌧ No se puede solicitar movimiento: IA no conectada");
                    return;
                }

                String fen = generarFEN();
                List<AIGameManager.Move> legalMoves = generarMovimientosLegales();
                
                if (legalMoves.isEmpty()) {
                    if (reyEnJaque) {
                        System.out.println(">>> Jaque mate detectado");
                        enqueue(() -> {
                            esJaqueMate = true;
                            juegoTerminado = true;
                            nombreGanador = turnoBlancas ? "NEGRAS" : "BLANCAS";
                            actualizarUIOverlay();
                        });
                    } else {
                        System.out.println(">>> Ahogado detectado");
                        enqueue(() -> {
                            juegoTerminado = true;
                            actualizarUIOverlay();
                        });
                    }
                    return;
                }

                AIClientHybrid.AIMove move = aiGameManager.getAIMove(fen, legalMoves);

                if (move == null) {
                    System.err.println("⌧ La IA no devolvió un movimiento válido");
                    return;
                }

                enqueue(() -> ejecutarMovimientoIA(move));
                
            } catch (Exception e) {
                System.err.println("⌧ Error al obtener movimiento de la IA: " + e.getMessage());
                e.printStackTrace();
            }
        }, "AI-Move-Thread").start();
    }

    private List<AIGameManager.Move> generarMovimientosLegales() {
        List<AIGameManager.Move> moves = new ArrayList<>();
        
        for (int fila = 0; fila < 8; fila++) {
            for (int col = 0; col < 8; col++) {
                Pieza pieza = estadoTablero[fila][col];
                if (pieza != null && pieza.esBlanca() == turnoBlancas) {
                    List<int[]> movimientosPosibles = new ArrayList<>();
                    generarMovimientosPieza(movimientosPosibles, fila, col, pieza);
                    
                    for (int[] mov : movimientosPosibles) {
                        int filaDestino = mov[0];
                        int columnaDestino = mov[1];

                        Pieza piezaDestino = estadoTablero[filaDestino][columnaDestino];
                        if (piezaDestino != null && piezaDestino.getTipo().equals("rey") && 
                            piezaDestino.esBlanca() != pieza.esBlanca()) {
                            continue;
                        }

                        estadoTablero[filaDestino][columnaDestino] = pieza;
                        estadoTablero[fila][col] = null;

                        int[] posRey = encontrarRey(pieza.esBlanca());
                        boolean dejaEnJaque = false;
                        if (posRey != null) {
                            dejaEnJaque = esCasillaAtacada(posRey[0], posRey[1], pieza.esBlanca());
                        }

                        estadoTablero[fila][col] = pieza;
                        estadoTablero[filaDestino][columnaDestino] = piezaDestino;

                        if (!dejaEnJaque) {
                            moves.add(new AIGameManager.Move(fila, col, filaDestino, columnaDestino));
                        }
                    }
                }
            }
        }
        
        return moves;
    }

    private void ejecutarMovimientoIA(AIClientHybrid.AIMove move) {
        try {
            System.out.println(">>> ejecutarMovimientoIA() iniciado");
            int fromRow = move.from[0];
            int fromCol = move.from[1];
            int toRow = move.to[0];
            int toCol = move.to[1];
            
            System.out.println("IA mueve: fila " + fromRow + " col " + fromCol + 
                             " -> fila " + toRow + " col " + toCol);
            
            if (estadoTablero[fromRow][fromCol] == null) {
                System.err.println("Error: No hay pieza en la posición origen");
                return;
            }
            
            Pieza piezaDestino = estadoTablero[toRow][toCol];
            if (piezaDestino != null && piezaDestino.getTipo().equals("rey") && 
                piezaDestino.esBlanca() != estadoTablero[fromRow][fromCol].esBlanca()) {
                System.err.println("Error: ¡Intento de capturar el rey enemigo! Movimiento abortado.");
                return;
            }

            aiMoving = true;
            movimientoEnProgreso = true;
            
            piezaSeleccionada = estadoTablero[fromRow][fromCol].getNodo();
            filaOrigen = fromRow;
            columnaOrigen = fromCol;
            
            limpiarCasillasResaltadas();
            moverPieza(toRow, toCol);
            
            aiMoving = false;
            movimientoEnProgreso = false;
            
        } catch (Exception e) {
            System.err.println("⌧ Error al ejecutar movimiento de la IA: " + e.getMessage());
            e.printStackTrace();
            aiMoving = false;
            movimientoEnProgreso = false;
        }
    }

    public void reiniciarPartida() {
        colocarPiezasInicio();
        turnoBlancas = true;
        movimientosBlancas = 0;
        movimientosNegras = 0;
        ultimaJugada = "-";
        reyEnJaque = false;
        esJaqueMate = false;
        juegoTerminado = false;
        nombreGanador = "";
        piezasBlancasCapturadas.clear();
        piezasNegrasCapturadas.clear();
        halfMoveClock = 0;
        positionCounts.clear();
        reyBlancoMovido = false;
        reyNegroMovido = false;
        torreBlancaIzqMovida = false;
        torreBlancaDerMovida = false;
        torreNegraIzqMovida = false;
        torreNegraDerMovida = false;
        ultimoMovimientoPeon = null;
        puedeCapturarAlPaso = false;
        esperandoPromocion = false;
        
        registrarPosicion();
        actualizarUIOverlay();
        
        if (playingAgainstAI && aiPlaysWhite && turnoBlancas) {
            solicitarMovimientoIA();
        }
    }

    private void actualizarUIOverlay() {
        if (overlayUI == null) return;

        javax.swing.SwingUtilities.invokeLater(() -> {
            overlayUI.setTurno(turnoBlancas ? "BLANCAS" : "NEGRAS");

            int minB = (int) (tiempoJugadorBlancas / 60);
            int segB = (int) (tiempoJugadorBlancas % 60);
            overlayUI.setBlancasTimer(String.format("%d:%02d", minB, segB));

            int minN = (int) (tiempoJugadorNegras / 60);
            int segN = (int) (tiempoJugadorNegras % 60);
            overlayUI.setNegrasTimer(String.format("%d:%02d", minN, segN));

            int capturadasB = piezasNegrasCapturadas.size();
            int valorCapturadoB = calcularValorPiezas(piezasNegrasCapturadas);
            String jaqueB = reyEnJaque && turnoBlancas ? "Sí" : "No";
            overlayUI.setBlancasInfo(String.format("Movimientos: %d  Capturadas: %d (%d)  Jaque: %s",
                movimientosBlancas, capturadasB, valorCapturadoB, jaqueB));

            int capturadasN = piezasBlancasCapturadas.size();
            int valorCapturadoN = calcularValorPiezas(piezasBlancasCapturadas);
            String jaqueN = reyEnJaque && !turnoBlancas ? "Sí" : "No";
            overlayUI.setNegrasInfo(String.format("Movimientos: %d  Capturadas: %d (%d)  Jaque: %s",
                movimientosNegras, capturadasN, valorCapturadoN, jaqueN));

            int ventaja = calcularVentajaMaterial();
            String ventajaStr = ventaja > 0 ? "Blancas +" + ventaja :
                               ventaja < 0 ? "Negras +" + Math.abs(ventaja) : "Igual";
            overlayUI.setCapturadas(String.format("Piezas capturadas     Ultima: %s     MovB: %d     MovN: %d     Ventaja: %s",
                ultimaJugada, movimientosBlancas, movimientosNegras, ventajaStr));

            // El overlay ya está gestionado por el layout, no forzar repintado ni setBounds aquí
        });
    }

    private int calcularValorPiezas(List<Pieza> piezas) {
        int total = 0;
        for (Pieza p : piezas) {
            total += VALOR_PIEZAS.getOrDefault(p.getTipo(), 0);
        }
        return total;
    }

    private int calcularVentajaMaterial() {
        int valorBlancas = 0;
        int valorNegras = 0;
        
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                Pieza p = estadoTablero[f][c];
                if (p != null) {
                    int valor = VALOR_PIEZAS.getOrDefault(p.getTipo(), 0);
                    if (p.esBlanca()) {
                        valorBlancas += valor;
                    } else {
                        valorNegras += valor;
                    }
                }
            }
        }
        
        return valorBlancas - valorNegras;
    }

    @Override
    public void simpleUpdate(float tpf) {
        if (cronometroActivo && !juegoTerminado) {
                boolean actualizar = false;
                if (turnoBlancas) {
                    tiempoJugadorBlancas -= tpf;
                    if (tiempoJugadorBlancas <= 0) {
                        tiempoJugadorBlancas = 0;
                        juegoTerminado = true;
                        nombreGanador = "NEGRAS";
                        if (overlayUI != null) {
                            overlayUI.mostrarMenuVictoria("NEGRAS", "tiempo");
                        }
                        actualizar = true;
                    }
                    int segActual = (int) tiempoJugadorBlancas;
                    if (segActual != ultimoSegBlancas) {
                        ultimoSegBlancas = segActual;
                        actualizar = true;
                    }
                } else {
                    tiempoJugadorNegras -= tpf;
                    if (tiempoJugadorNegras <= 0) {
                        tiempoJugadorNegras = 0;
                        juegoTerminado = true;
                        nombreGanador = "BLANCAS";
                        if (overlayUI != null) {
                            overlayUI.mostrarMenuVictoria("BLANCAS", "tiempo");
                        }
                        actualizar = true;
                    }
                    int segActual = (int) tiempoJugadorNegras;
                    if (segActual != ultimoSegNegras) {
                        ultimoSegNegras = segActual;
                        actualizar = true;
                    }
                }
                if (actualizar) {
                    actualizarUIOverlay();
                }
            }

            // Animación de rotación del tablero
            if (rotandoTablero) {
                tiempoRotacion += tpf;
                float alpha = Math.min(tiempoRotacion / DURACION_ROTACION, 1.0f);
                Quaternion rotActual = new Quaternion();
                rotActual.slerp(rotacionInicial, rotacionFinal, alpha);
                nodoRaiz.setLocalRotation(rotActual);
                if (alpha >= 1.0f) {
                    rotandoTablero = false;
                }
            }
        }

        // Iniciar animación de rotación del tablero
        private void iniciarAnimacionRotacionTablero() {
            rotandoTablero = true;
            tiempoRotacion = 0f;
            rotacionInicial = nodoRaiz.getLocalRotation().clone();
            // Rotar 180 grados respecto al eje Y
            Quaternion rotacionExtra = new Quaternion();
            rotacionExtra.fromAngleAxis(FastMath.PI, Vector3f.UNIT_Y);
            rotacionFinal = rotacionInicial.mult(rotacionExtra);
        }
}








