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
    private static final ColorRGBA COLOR_BLANCO = new ColorRGBA(0.93f, 0.85f, 0.70f, 1.0f);   // arce
    private static final ColorRGBA COLOR_NEGRO = new ColorRGBA(0.47f, 0.29f, 0.17f, 1.0f);    // nogal
    private static final ColorRGBA COLOR_BASE = new ColorRGBA(0.20f, 0.11f, 0.06f, 1.0f);     // marco
    private static final ColorRGBA COLOR_MESA = new ColorRGBA(0.11f, 0.12f, 0.15f, 1.0f);
    private static final ColorRGBA COLOR_FONDO = new ColorRGBA(0.075f, 0.085f, 0.11f, 1.0f);
    private static final float ALTURA_MARCADOR = ALTURA_CASILLA / 2 + 0.0015f;
    private static final int MUESTRAS_ANTIALIAS = Integer.getInteger("ajedrez.msaa", 4);
    /** Tope de imágenes por segundo (-1 = sin tope). En Docker se dibuja por software y conviene limitarlo. */
    private static final int FPS_MAXIMOS = Integer.getInteger("ajedrez.fps", -1);

    // Marcadores sobre el tablero: selección, jugadas posibles, última jugada y jaque
    private Node nodoMarcadores;
    private Geometry marcadorSeleccion;
    private Geometry marcadorUltimaDesde;
    private Geometry marcadorUltimaHasta;
    private Geometry marcadorJaque;
    private com.jme3.scene.Mesh mallaPunto;
    private com.jme3.scene.Mesh mallaAnillo;
    private Material materialPunto;
    private Material materialAnillo;
    private final List<Geometry> marcadoresMovimiento = new ArrayList<>();
    private int[] ultimaJugadaDesde = null;
    private int[] ultimaJugadaHasta = null;

    // Piezas deslizándose hacia su casilla
    private static final class Deslizamiento {
        Spatial pieza;
        Vector3f desde;
        Vector3f hasta;
        float altura;
        float progreso;
    }
    private final List<Deslizamiento> deslizamientos = new ArrayList<>();
    private static final float DURACION_DESLIZAMIENTO = 0.28f;

    // Historial de jugadas para el panel lateral
    private final List<String> historialJugadas = new ArrayList<>();

    // Opciones de juego
    private String dificultad = "Intermedio";
    private int tiempoLimite = 10;
    private boolean modoVsJugador = true;
    private String resolucion = "1024x768";
    
    // IA (servidor PyTorch en Python, por socket)
    private AIGameManager aiGameManager;
    private boolean playingAgainstAI = false;
    private AIDifficultyLevel aiDifficulty = AIDifficultyLevel.MEDIO;
    private boolean aiPlaysWhite = false;
    private String playerName = "Jugador";
    private boolean aiMoving = false;
    /** true mientras se arranca o se conecta el servidor de IA (cargar PyTorch puede tardar ~30 s) */
    private volatile boolean conectandoIA = false;
    private String promocionIA = null;          // pieza que elige la IA al coronar
    private volatile boolean finPartidaNotificado = false;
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

    // Lista de casillas resaltadas para movimientos posibles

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
    settings.setSamples(MUESTRAS_ANTIALIAS);   // suaviza los bordes dentados (-Dajedrez.msaa=0 lo desactiva)
    settings.setFrameRate(FPS_MAXIMOS);
    if (!Boolean.parseBoolean(System.getProperty("ajedrez.audio", "true"))) {
        settings.setAudioRenderer(null);   // el juego no usa sonido; en Docker no hay tarjeta de audio
    }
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

        // Ventana amplia, pero nunca mayor que el área útil de la pantalla
        java.awt.Rectangle pantalla = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1380, pantalla.width), Math.min(820, pantalla.height));
        frame.setMinimumSize(new java.awt.Dimension(900, 560));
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
        viewPort.setBackgroundColor(COLOR_FONDO);

        // Cámara alternativa para inspeccionar la escena: -Dajedrez.camara=x,y,z,miraX,miraY,miraZ
        String camaraDebug = System.getProperty("ajedrez.camara");
        if (camaraDebug != null) {
            try {
                String[] v = camaraDebug.split(",");
                cam.setLocation(new Vector3f(Float.parseFloat(v[0]), Float.parseFloat(v[1]), Float.parseFloat(v[2])));
                cam.lookAt(new Vector3f(Float.parseFloat(v[3]), Float.parseFloat(v[4]), Float.parseFloat(v[5])),
                        Vector3f.UNIT_Y);
            } catch (RuntimeException e) {
                System.err.println("ajedrez.camara inválida: " + camaraDebug);
            }
        }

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


        // Añadir iluminación
        agregarLuces();

        // Crear el tablero y piezas
        crearTablero();
        cargarModelosPiezas();
        colocarPiezasInicio();
        registrarPosicion();
        forzarOpacoEnArbol(nodoRaiz);

        // Elementos con transparencia: se añaden después de forzar el resto a opaco
        crearEtiquetasCoordenadas();
        crearMarcadores();

        // Rotar tablero si juega con negras
        if (jugadorVistaDesdeNegras) {
            nodoRaiz.rotate(0, FastMath.PI, 0);
        }
        actualizarOrientacionEtiquetas();
        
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
        // Iluminación de estudio: luz principal cálida desde arriba a la izquierda,
        // relleno frío desde la derecha y contraluz para recortar las siluetas.
        AmbientLight luzAmbiental = new AmbientLight();
        luzAmbiental.setColor(new ColorRGBA(0.34f, 0.34f, 0.38f, 1.0f));
        rootNode.addLight(luzAmbiental);

        DirectionalLight luzPrincipal = new DirectionalLight();
        luzPrincipal.setDirection(new Vector3f(-0.45f, -1.0f, -0.55f).normalizeLocal());
        luzPrincipal.setColor(new ColorRGBA(0.80f, 0.76f, 0.68f, 1.0f));
        rootNode.addLight(luzPrincipal);

        DirectionalLight luzRelleno = new DirectionalLight();
        luzRelleno.setDirection(new Vector3f(0.7f, -0.5f, -0.2f).normalizeLocal());
        luzRelleno.setColor(new ColorRGBA(0.20f, 0.23f, 0.30f, 1.0f));
        rootNode.addLight(luzRelleno);

        DirectionalLight luzTrasera = new DirectionalLight();
        luzTrasera.setDirection(new Vector3f(0.25f, -0.45f, 1.0f).normalizeLocal());
        luzTrasera.setColor(new ColorRGBA(0.22f, 0.21f, 0.20f, 1.0f));
        rootNode.addLight(luzTrasera);

        try {
            FilterPostProcessor fpp = new FilterPostProcessor(assetManager);
            if (MUESTRAS_ANTIALIAS > 1) {
                fpp.setNumSamples(MUESTRAS_ANTIALIAS);
            }
            DirectionalLightShadowFilter sombra = new DirectionalLightShadowFilter(assetManager, 2048, 4);
            sombra.setLight(luzPrincipal);
            sombra.setShadowIntensity(0.42f);
            sombra.setShadowZExtend(50f);
            sombra.setEdgeFilteringMode(com.jme3.shadow.EdgeFilteringMode.PCF4);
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
                material.setColor("Specular", new ColorRGBA(0.22f, 0.20f, 0.17f, 1f));
                material.setFloat("Shininess", 28f);
                geoCasilla.setMaterial(material);

                geoCasilla.setUserData("colorOriginal", color.clone());

                geoCasilla.setLocalTranslation(
                        (columna - 3.5f) * TAMANIO_CASILLA,
                        0,
                        (fila - 3.5f) * TAMANIO_CASILLA);

                nodoTablero.attachChild(geoCasilla);
            }
        }

        Material materialBase = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialBase.setBoolean("UseMaterialColors", true);
        materialBase.setColor("Diffuse", COLOR_BASE);
        materialBase.setColor("Ambient", COLOR_BASE);
        materialBase.setColor("Specular", new ColorRGBA(0.35f, 0.30f, 0.25f, 1f));
        materialBase.setFloat("Shininess", 40f);

        // Marco: queda apenas por debajo de las casillas y sobresale alrededor (ahí van las coordenadas)
        float medioMarco = TAMANIO_CASILLA * 4 + ANCHO_MARCO;
        Geometry geoBase = new Geometry("Base", new Box(medioMarco, 0.018f, medioMarco));
        geoBase.setMaterial(materialBase);
        geoBase.setLocalTranslation(0, ALTURA_MARCO - 0.018f, 0);
        nodoTablero.attachChild(geoBase);

        // Zócalo algo más ancho bajo el marco
        Geometry geoZocalo = new Geometry("Zocalo", new Box(medioMarco + 0.025f, 0.012f, medioMarco + 0.025f));
        geoZocalo.setMaterial(materialBase);
        geoZocalo.setLocalTranslation(0, ALTURA_MARCO - 0.048f, 0);
        nodoTablero.attachChild(geoZocalo);

        // Mesa oscura que recoge las sombras y evita que el tablero flote en el vacío
        Material materialMesa = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        materialMesa.setBoolean("UseMaterialColors", true);
        materialMesa.setColor("Diffuse", COLOR_MESA);
        materialMesa.setColor("Ambient", COLOR_MESA);
        materialMesa.setColor("Specular", new ColorRGBA(0.10f, 0.10f, 0.12f, 1f));
        materialMesa.setFloat("Shininess", 12f);
        Geometry geoMesa = new Geometry("Mesa", new Box(14f, 0.01f, 14f));
        geoMesa.setMaterial(materialMesa);
        geoMesa.setLocalTranslation(0, ALTURA_MARCO - 0.070f, 0);
        nodoTablero.attachChild(geoMesa);

        // Todo el tablero recibe sombras: así el mapa de sombras cubre la mesa entera
        // (si solo las piezas eran receptoras, fuera de su zona la mesa se veía oscura)
        nodoTablero.setShadowMode(ShadowMode.Receive);
    }

    private static final float ANCHO_MARCO = 0.11f;
    private static final float ALTURA_MARCO = ALTURA_CASILLA / 2 - 0.002f;   // cara superior del marco

    /** Coordenadas vistas desde el lado blanco y desde el negro; solo se muestra el juego que mira a la cámara. */
    private Node etiquetasVistaBlancas;
    private Node etiquetasVistaNegras;

    /** Letras (a-h) y números (1-8) en el marco, siempre legibles desde el lado de la cámara. */
    private void crearEtiquetasCoordenadas() {
        com.jme3.font.BitmapFont fuente = assetManager.loadFont("Interface/Fonts/Default.fnt");
        etiquetasVistaBlancas = new Node("EtiquetasVistaBlancas");
        etiquetasVistaNegras = new Node("EtiquetasVistaNegras");
        float borde = TAMANIO_CASILLA * 4 + ANCHO_MARCO * 0.5f;
        for (int i = 0; i < 8; i++) {
            float centro = (i - 3.5f) * TAMANIO_CASILLA;
            String letra = String.valueOf((char) ('a' + i));
            String numero = String.valueOf(8 - i);
            for (float lado : new float[]{-borde, borde}) {
                etiquetasVistaBlancas.attachChild(crearEtiqueta(fuente, letra, centro, lado, false));
                etiquetasVistaBlancas.attachChild(crearEtiqueta(fuente, numero, lado, centro, false));
                etiquetasVistaNegras.attachChild(crearEtiqueta(fuente, letra, centro, lado, true));
                etiquetasVistaNegras.attachChild(crearEtiqueta(fuente, numero, lado, centro, true));
            }
        }
        nodoRaiz.attachChild(etiquetasVistaBlancas);
        nodoRaiz.attachChild(etiquetasVistaNegras);
        actualizarOrientacionEtiquetas();
    }

    /** Enseña las coordenadas orientadas hacia la cámara (el tablero gira entre turnos en dos jugadores). */
    private void actualizarOrientacionEtiquetas() {
        if (etiquetasVistaBlancas == null) {
            return;
        }
        boolean blancasDeFrente = nodoRaiz.getLocalRotation().mult(Vector3f.UNIT_Z).z >= 0;
        etiquetasVistaBlancas.setCullHint(blancasDeFrente ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        etiquetasVistaNegras.setCullHint(blancasDeFrente ? Spatial.CullHint.Always : Spatial.CullHint.Inherit);
    }

    private Spatial crearEtiqueta(com.jme3.font.BitmapFont fuente, String texto, float x, float z, boolean paraNegras) {
        com.jme3.font.BitmapText etiqueta = new com.jme3.font.BitmapText(fuente);
        etiqueta.setSize(0.085f);
        etiqueta.setText(texto);
        etiqueta.setColor(new ColorRGBA(0.80f, 0.68f, 0.48f, 1f));
        etiqueta.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Transparent);
        etiqueta.setShadowMode(ShadowMode.Off);
        float ancho = etiqueta.getLineWidth();
        float alto = etiqueta.getLineHeight();
        // El texto nace en el plano XY; se tumba sobre el tablero y, para las negras, se gira 180°
        Quaternion tumbar = new Quaternion().fromAngleAxis(-FastMath.HALF_PI, Vector3f.UNIT_X);
        if (paraNegras) {
            Quaternion giro = new Quaternion().fromAngleAxis(FastMath.PI, Vector3f.UNIT_Y);
            etiqueta.setLocalRotation(giro.mult(tumbar));
            etiqueta.setLocalTranslation(x + ancho / 2, ALTURA_MARCO + 0.002f, z + alto / 2);
        } else {
            etiqueta.setLocalRotation(tumbar);
            etiqueta.setLocalTranslation(x - ancho / 2, ALTURA_MARCO + 0.002f, z - alto / 2);
        }
        return etiqueta;
    }

    // ------------------------------------------------------------------
    // Marcadores sobre el tablero
    // ------------------------------------------------------------------

    private void crearMarcadores() {
        nodoMarcadores = new Node("Marcadores");
        nodoRaiz.attachChild(nodoMarcadores);

        Box casillaPlana = new Box(TAMANIO_CASILLA / 2, 0.0004f, TAMANIO_CASILLA / 2);
        marcadorSeleccion = crearMarcador("sel", casillaPlana, new ColorRGBA(0.98f, 0.78f, 0.20f, 0.62f));
        marcadorUltimaDesde = crearMarcador("ultimaDesde", casillaPlana, new ColorRGBA(0.95f, 0.85f, 0.25f, 0.30f));
        marcadorUltimaHasta = crearMarcador("ultimaHasta", casillaPlana, new ColorRGBA(0.95f, 0.85f, 0.25f, 0.42f));
        marcadorJaque = crearMarcador("jaque", casillaPlana, new ColorRGBA(0.92f, 0.16f, 0.14f, 0.62f));

        // Punto = casilla libre a la que se puede mover; anillo = captura
        List<LatheMesh.ProfilePoint> punto = new ArrayList<>();
        punto.add(new LatheMesh.ProfilePoint(0.0001f, 0f));
        punto.add(new LatheMesh.ProfilePoint(0.036f, 0f));
        mallaPunto = new LatheMesh(punto, 28, false, false);
        List<LatheMesh.ProfilePoint> anillo = new ArrayList<>();
        anillo.add(new LatheMesh.ProfilePoint(0.092f, 0f));
        anillo.add(new LatheMesh.ProfilePoint(0.118f, 0f));
        mallaAnillo = new LatheMesh(anillo, 40, false, false);
        materialPunto = crearMaterialMarcador(new ColorRGBA(0.10f, 0.42f, 0.24f, 0.62f));
        materialAnillo = crearMaterialMarcador(new ColorRGBA(0.88f, 0.22f, 0.14f, 0.80f));
    }

    private Material crearMaterialMarcador(ColorRGBA color) {
        Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        material.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Alpha);
        material.getAdditionalRenderState().setDepthWrite(false);
        material.getAdditionalRenderState().setFaceCullMode(com.jme3.material.RenderState.FaceCullMode.Off);
        return material;
    }

    private Geometry crearMarcador(String nombre, com.jme3.scene.Mesh malla, ColorRGBA color) {
        Geometry marcador = new Geometry("marcador_" + nombre, malla);
        marcador.setMaterial(crearMaterialMarcador(color));
        prepararMarcador(marcador);
        return marcador;
    }

    private void prepararMarcador(Geometry marcador) {
        marcador.setQueueBucket(com.jme3.renderer.queue.RenderQueue.Bucket.Transparent);
        marcador.setShadowMode(ShadowMode.Off);
    }

    private void colocarMarcador(Geometry marcador, int fila, int columna, float elevacion) {
        marcador.setLocalTranslation((columna - 3.5f) * TAMANIO_CASILLA, ALTURA_MARCADOR + elevacion,
                (fila - 3.5f) * TAMANIO_CASILLA);
        if (marcador.getParent() == null) {
            nodoMarcadores.attachChild(marcador);
        }
    }

    /** Última jugada y rey en jaque. Debe ejecutarse en el hilo de render. */
    private void actualizarMarcadoresEstado() {
        if (nodoMarcadores == null) return;
        if (ultimaJugadaDesde != null && ultimaJugadaHasta != null) {
            colocarMarcador(marcadorUltimaDesde, ultimaJugadaDesde[0], ultimaJugadaDesde[1], 0f);
            colocarMarcador(marcadorUltimaHasta, ultimaJugadaHasta[0], ultimaJugadaHasta[1], 0f);
        } else {
            marcadorUltimaDesde.removeFromParent();
            marcadorUltimaHasta.removeFromParent();
        }
        int[] rey = encontrarRey(turnoBlancas);
        boolean enJaque = rey != null && !esperandoPromocion && esCasillaAtacada(rey[0], rey[1], turnoBlancas);
        if (enJaque) {
            colocarMarcador(marcadorJaque, rey[0], rey[1], 0.0004f);
        } else {
            marcadorJaque.removeFromParent();
        }
    }

    /** Casilla que ocupa la pieza a la que pertenece una geometría, o null. */
    private int[] casillaDePieza(Spatial geometria) {
        Spatial nodo = geometria;
        while (nodo != null && (nodo.getName() == null || !nodo.getName().startsWith("pieza_"))) {
            nodo = nodo.getParent();
        }
        if (nodo == null) return null;
        for (int f = 0; f < 8; f++) {
            for (int c = 0; c < 8; c++) {
                if (estadoTablero[f][c] != null && estadoTablero[f][c].getNodo() == nodo) {
                    return new int[]{f, c};
                }
            }
        }
        return null;
    }

    /** Mueve una pieza a su casilla con una animación corta (los caballos saltan). */
    private void deslizarPieza(Spatial pieza, int fila, int columna, boolean salto) {
        Vector3f destino = new Vector3f((columna - 3.5f) * TAMANIO_CASILLA, ALTURA_CASILLA,
                (fila - 3.5f) * TAMANIO_CASILLA);
        deslizamientos.removeIf(d -> d.pieza == pieza);
        Deslizamiento d = new Deslizamiento();
        d.pieza = pieza;
        d.desde = pieza.getLocalTranslation().clone();
        d.hasta = destino;
        d.altura = salto ? 0.13f : 0.025f;
        deslizamientos.add(d);
    }

    private void actualizarDeslizamientos(float tpf) {
        if (deslizamientos.isEmpty()) return;
        java.util.Iterator<Deslizamiento> it = deslizamientos.iterator();
        while (it.hasNext()) {
            Deslizamiento d = it.next();
            d.progreso = Math.min(1f, d.progreso + tpf / DURACION_DESLIZAMIENTO);
            float t = d.progreso * d.progreso * (3f - 2f * d.progreso);   // arranque y frenada suaves
            Vector3f posicion = new Vector3f().interpolateLocal(d.desde, d.hasta, t);
            posicion.y += d.altura * FastMath.sin(FastMath.PI * t);
            d.pieza.setLocalTranslation(posicion);
            if (d.progreso >= 1f) {
                d.pieza.setLocalTranslation(d.hasta);
                it.remove();
            }
        }
    }

    private void cargarModelosPiezas() {
        try {
            PiezasFactory fabrica = new PiezasFactory(assetManager);
            for (String tipo : new String[]{"peon", "torre", "caballo", "alfil", "dama", "rey"}) {
                modelosPiezasBlancas.put(tipo, fabrica.crear(tipo, true));
                modelosPiezasNegras.put(tipo, fabrica.crear(tipo, false));
            }
        } catch (Exception e) {
            System.err.println("Error al cargar modelos: " + e.getMessage());
            e.printStackTrace();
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

        // Casilla bajo el cursor (la primera colisión que sea una casilla)
        int fila = -1, columna = -1;
        float distancia = Float.MAX_VALUE;
        for (int i = 0; i < results.size(); i++) {
            String nombre = results.getCollision(i).getGeometry().getName();
            if (nombre != null && nombre.startsWith("Casilla_")) {
                String[] partes = nombre.split("_");
                fila = Integer.parseInt(partes[1]);
                columna = Integer.parseInt(partes[2]);
                distancia = results.getCollision(i).getDistance();
                break;
            }
        }

        // Si el clic cae sobre el cuerpo de una pieza, cuenta la casilla de esa pieza
        // (antes se elegía la casilla que quedaba detrás de ella)
        CollisionResults sobrePiezas = new CollisionResults();
        nodoPiezasBlancas.collideWith(ray, sobrePiezas);
        nodoPiezasNegras.collideWith(ray, sobrePiezas);
        if (sobrePiezas.size() > 0 && sobrePiezas.getClosestCollision().getDistance() < distancia) {
            int[] casilla = casillaDePieza(sobrePiezas.getClosestCollision().getGeometry());
            if (casilla != null) {
                fila = casilla[0];
                columna = casilla[1];
            }
        }
        if (fila < 0) {
            return;
        }

        if (piezaSeleccionada == null) {
            seleccionarPieza(fila, columna);
        } else if (fila == filaOrigen && columna == columnaOrigen) {
            // Clic sobre la pieza ya seleccionada: se suelta
            limpiarCasillasResaltadas();
            piezaSeleccionada = null;
        } else {
            Pieza destino = estadoTablero[fila][columna];
            if (destino != null && destino.esBlanca() == turnoBlancas) {
                // Clic sobre otra pieza propia: se cambia la selección directamente
                limpiarCasillasResaltadas();
                piezaSeleccionada = null;
                seleccionarPieza(fila, columna);
            } else {
                moverPieza(fila, columna);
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

        resaltarMovimientosPosibles(fila, columna);
        colocarMarcador(marcadorSeleccion, fila, columna, 0.0008f);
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
                // Captura (incluida al paso: peón que cambia de columna hacia una casilla vacía)
                boolean captura = temp != null
                        || (pieza.getTipo().equals("peon") && columnaDestino != columna);
                Geometry marcador = new Geometry("marcador_mov", captura ? mallaAnillo : mallaPunto);
                marcador.setMaterial(captura ? materialAnillo : materialPunto);
                prepararMarcador(marcador);
                colocarMarcador(marcador, filaDestino, columnaDestino, 0.0012f);
                marcadoresMovimiento.add(marcador);
            }
        }
    }

    /** Quita la selección y los marcadores de jugadas posibles. */
    private void limpiarCasillasResaltadas() {
        for (Geometry marcador : marcadoresMovimiento) {
            marcador.removeFromParent();
        }
        marcadoresMovimiento.clear();
        if (marcadorSeleccion != null) {
            marcadorSeleccion.removeFromParent();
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

        // Datos de la jugada para que la IA aprenda de los movimientos del humano
        final boolean esJugadaIA = aiMoving;
        final String fenAntesDeMover = playingAgainstAI ? generarFENCompleto() : null;
        final int filaOrigenJugada = filaOrigen;
        final int columnaOrigenJugada = columnaOrigen;
        ultimaJugadaDesde = new int[]{filaOrigen, columnaOrigen};
        ultimaJugadaHasta = new int[]{filaDestino, columnaDestino};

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
        
        {
            String color = piezaMovida.esBlanca() ? "blancas" : "negras";
            final boolean esBlanca = piezaMovida.esBlanca();

            {
                java.util.function.Consumer<String> aplicarPromocion = (tipoPromocion -> {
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
                                  "=" + letraPieza(tipoPromocion);
                    historialJugadas.add(ultimaJugada);

                    if (!esJugadaIA) {
                        registrarJugadaHumana(fenAntesDeMover, filaOrigenJugada, columnaOrigenJugada,
                                filaPeonPromocion, columnaPeonPromocion, tipoPromocion);
                    }

                    // Verificar estado del juego y cambiar turno
                    verificarEstadoJuego();
                    turnoBlancas = !turnoBlancas;
                    actualizarUIOverlay();
                    
                    // Si es turno de la IA, solicitar movimiento
                    if (playingAgainstAI && esTurnoIA()) {
                        solicitarMovimientoIA();
                    }
                });

                if (esJugadaIA) {
                    // La IA corona sin mostrar el menú: usa la pieza que eligió el servidor
                    aplicarPromocion.accept(promocionIA != null ? promocionIA : "dama");
                } else if (overlayUI != null) {
                    javax.swing.SwingUtilities.invokeLater(() ->
                        overlayUI.mostrarMenuPromocionPeon(color, aplicarPromocion));
                }
            }
        }
        return; // IMPORTANTE: Salir aquí para no ejecutar el código siguiente
    }
} else {
    // Solo se puede capturar al paso inmediatamente después del avance doble
    puedeCapturarAlPaso = false;
    ultimoMovimientoPeon = null;
}
        estadoTablero[filaDestino][columnaDestino] = piezaMovida;
        estadoTablero[filaOrigen][columnaOrigen] = null;

        deslizarPieza(piezaSeleccionada, filaDestino, columnaDestino, piezaMovida.getTipo().equals("caballo"));

        if (turnoBlancas) {
            movimientosBlancas++;
        } else {
            movimientosNegras++;
        }

        boolean esEnroque = piezaMovida.getTipo().equals("rey") && Math.abs(columnaDestino - columnaOrigen) == 2;
        if (esEnroque) {
            ultimaJugada = columnaDestino > columnaOrigen ? "O-O" : "O-O-O";
        } else {
            ultimaJugada = letraPieza(piezaMovida.getTipo())
                    + convertirNotacionAjedrez(filaOrigen, columnaOrigen)
                    + (lastMoveWasCapture ? "x" : "-")
                    + convertirNotacionAjedrez(filaDestino, columnaDestino);
        }
        historialJugadas.add(ultimaJugada);

        limpiarCasillasResaltadas();
        piezaSeleccionada = null;

        if (!esJugadaIA) {
            registrarJugadaHumana(fenAntesDeMover, filaOrigenJugada, columnaOrigenJugada,
                    filaDestino, columnaDestino, null);
        }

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

            deslizarPieza(torre.getNodo(), fila, nuevaColumnaTorre, true);   // la torre salta sobre el rey
        }
    }

    /** Inicial de la pieza en notación española (el peón no lleva letra). */
    private static String letraPieza(String tipo) {
        switch (tipo) {
            case "caballo": return "C";
            case "alfil": return "A";
            case "torre": return "T";
            case "dama": return "D";
            case "rey": return "R";
            default: return "";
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

    /**
     * FEN completo (piezas, turno, enroques, al paso, contadores) para la IA.
     * generarFEN() solo devuelve la colocación de piezas y se usa para detectar repeticiones.
     */
    private String generarFENCompleto() {
        StringBuilder fen = new StringBuilder(generarFEN());
        fen.append(turnoBlancas ? " w " : " b ");

        StringBuilder enroques = new StringBuilder();
        if (!reyBlancoMovido && esPieza(7, 4, "rey", true)) {
            if (!torreBlancaDerMovida && esPieza(7, 7, "torre", true)) enroques.append('K');
            if (!torreBlancaIzqMovida && esPieza(7, 0, "torre", true)) enroques.append('Q');
        }
        if (!reyNegroMovido && esPieza(0, 4, "rey", false)) {
            if (!torreNegraDerMovida && esPieza(0, 7, "torre", false)) enroques.append('k');
            if (!torreNegraIzqMovida && esPieza(0, 0, "torre", false)) enroques.append('q');
        }
        fen.append(enroques.length() > 0 ? enroques : "-");

        fen.append(' ');
        if (puedeCapturarAlPaso && ultimoMovimientoPeon != null) {
            int filaAlPaso = (ultimoMovimientoPeon[0] + ultimoMovimientoPeon[2]) / 2;
            fen.append(convertirNotacionAjedrez(filaAlPaso, ultimoMovimientoPeon[1]));
        } else {
            fen.append('-');
        }

        fen.append(' ').append(halfMoveClock);
        fen.append(' ').append(movimientosNegras + 1);
        return fen.toString();
    }

    private boolean esPieza(int fila, int columna, String tipo, boolean blanca) {
        Pieza pieza = estadoTablero[fila][columna];
        return pieza != null && pieza.getTipo().equals(tipo) && pieza.esBlanca() == blanca;
    }

    /** Envía al servidor de IA una jugada del humano para que aprenda de ella. */
    private void registrarJugadaHumana(String fenAntes, int filaDesde, int columnaDesde,
                                       int filaHasta, int columnaHasta, String promocion) {
        if (!playingAgainstAI || fenAntes == null || aiGameManager == null) return;
        try {
            String color = fenAntes.contains(" w ") ? "white" : "black";
            aiGameManager.recordPlayerMove(fenAntes, filaDesde, columnaDesde, filaHasta, columnaHasta,
                    color, promocion);
        } catch (Exception e) {
            System.err.println("No se pudo registrar la jugada: " + e.getMessage());
        }
    }

    /** Avisa al servidor de IA de que la partida terminó (una sola vez por partida). */
    private void notificarFinPartidaIA() {
        if (finPartidaNotificado || !playingAgainstAI || aiGameManager == null) return;
        finPartidaNotificado = true;
        String resultado = "draw";
        if ("BLANCAS".equals(nombreGanador)) resultado = "white";
        else if ("NEGRAS".equals(nombreGanador)) resultado = "black";
        final String resultadoFinal = resultado;
        new Thread(() -> {
            try {
                aiGameManager.endGame(resultadoFinal);
            } catch (Exception e) {
                System.err.println("No se pudo notificar el fin de partida: " + e.getMessage());
            }
        }, "AI-EndGame-Thread").start();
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

    private synchronized void iniciarConexionIA() {
        if (conectandoIA) {
            return;   // ya hay una conexión en curso: no arrancar otra (ni otro servidor Python)
        }
        conectandoIA = true;
        actualizarUIOverlay();
        new Thread(() -> {
            try {
                // Cada intento espera hasta 2 minutos a que el servidor cargue PyTorch y el modelo
                int intentos = 0;
                boolean conectado = false;
                while (!conectado && intentos < 3) {
                    System.out.println("[TableroAjedrez3D] Conectando con servidor de IA... (intento " + (intentos+1) + ")");
                    aiGameManager = new AIGameManager(playerName);
                    conectado = aiGameManager.startNewGame(aiDifficulty, aiPlaysWhite);
                    if (!conectado) {
                        Thread.sleep(1000);
                    }
                    intentos++;
                }
                conectandoIA = false;

                if (!conectado) {
                    System.err.println("✗ No se pudo conectar con el servidor de IA tras " + intentos + " intentos");
                    System.err.println("Revisa logs/ai_server_console.log o arráncalo a mano:");
                    System.err.println("  .venv\\Scripts\\python.exe main_ai.py server");
                    playingAgainstAI = false;
                    actualizarUIOverlay();
                    return;
                }

                System.out.println("✓ Conectado con IA en 127.0.0.1:5555");
                System.out.println("✓ Listo para jugar contra IA nivel: " + aiDifficulty.getDisplayName());
                actualizarUIOverlay();

                // Si le toca a la IA (empieza con blancas, o el jugador movió mientras cargaba), juega ya
                if (esTurnoIA()) {
                    Thread.sleep(500);
                    solicitarMovimientoIA();
                }
            } catch (InterruptedException e) {
                System.err.println("Conexión interrumpida: " + e.getMessage());
            } catch (Exception e) {
                System.err.println("Error al conectar con la IA: " + e.getMessage());
                e.printStackTrace();
                playingAgainstAI = false;
            } finally {
                conectandoIA = false;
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

        if (aiGameManager == null || !aiGameManager.isConnected()) {
            // La IA todavía está cargando: en cuanto se conecte, iniciarConexionIA() pide la jugada
            System.out.println("[TableroAjedrez3D] >>> La IA aún está cargando; jugará en cuanto esté lista");
            iniciarConexionIA();
            return;
        }

        new Thread(() -> {
            try {

                String fen = generarFENCompleto();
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
            promocionIA = move.promotion;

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
        deslizamientos.clear();
        historialJugadas.clear();
        ultimaJugadaDesde = null;
        ultimaJugadaHasta = null;
        piezaSeleccionada = null;
        limpiarCasillasResaltadas();

        registrarPosicion();
        actualizarUIOverlay();

        // Nueva partida en el servidor de IA (la anterior, si no terminó, queda como abandonada)
        finPartidaNotificado = false;
        if (playingAgainstAI && aiGameManager != null && aiGameManager.isConnected()) {
            aiGameManager.startNewGame(aiDifficulty, aiPlaysWhite);
        }

        if (playingAgainstAI && aiPlaysWhite && turnoBlancas) {
            solicitarMovimientoIA();
        }
    }

    private void actualizarUIOverlay() {
        if (overlayUI == null) return;

        // Los marcadores del tablero se tocan en el hilo de render
        enqueue(this::actualizarMarcadoresEstado);

        // Se copia el estado aquí para no leerlo desde el hilo de Swing mientras cambia
        final boolean turno = turnoBlancas;
        final String relojBlancas = formatearReloj(tiempoJugadorBlancas);
        final String relojNegras = formatearReloj(tiempoJugadorNegras);
        final List<String> capturadasPorBlancas = tiposDe(piezasNegrasCapturadas);
        final List<String> capturadasPorNegras = tiposDe(piezasBlancasCapturadas);
        final int ventaja = calcularVentajaMaterial();
        final List<String> historial = new ArrayList<>(historialJugadas);
        final String nombreBlancas = playingAgainstAI
                ? (aiPlaysWhite ? "IA · " + aiDifficulty.getDisplayName() : playerName) : "Blancas";
        final String nombreNegras = playingAgainstAI
                ? (aiPlaysWhite ? playerName : "IA · " + aiDifficulty.getDisplayName()) : "Negras";
        final boolean negrasAbajo = jugadorVistaDesdeNegras;

        final String estado;
        final boolean alerta;
        if (juegoTerminado) {
            alerta = true;
            if (esJaqueMate) {
                estado = "Jaque mate · ganan las " + nombreGanador.toLowerCase();
            } else if (!nombreGanador.isEmpty()) {
                estado = "Tiempo agotado · ganan las " + nombreGanador.toLowerCase();
            } else {
                estado = "Tablas";
            }
        } else if (reyEnJaque) {
            alerta = true;
            estado = "¡Jaque a las " + (turno ? "blancas" : "negras") + "!";
        } else if (playingAgainstAI && conectandoIA) {
            alerta = false;
            estado = "Cargando la IA… (puede tardar ~30 s)";
        } else if (playingAgainstAI && esTurnoIA()) {
            alerta = false;
            estado = "La IA está pensando…";
        } else {
            alerta = false;
            estado = "Juegan las " + (turno ? "blancas" : "negras");
        }

        javax.swing.SwingUtilities.invokeLater(() -> {
            if (overlayUI == null) return;
            overlayUI.setJugadores(nombreBlancas, nombreNegras, negrasAbajo);
            overlayUI.setTurnoBlancas(turno, juegoTerminado);
            overlayUI.setBlancasTimer(relojBlancas);
            overlayUI.setNegrasTimer(relojNegras);
            overlayUI.setCapturas(capturadasPorBlancas, capturadasPorNegras, ventaja);
            overlayUI.setEstado(estado, alerta);
            overlayUI.setHistorial(historial);
        });
    }

    private static String formatearReloj(float segundos) {
        int total = Math.max(0, (int) segundos);
        return String.format("%d:%02d", total / 60, total % 60);
    }

    private static List<String> tiposDe(List<Pieza> piezas) {
        List<String> tipos = new ArrayList<>(piezas.size());
        for (Pieza pieza : piezas) {
            tipos.add(pieza.getTipo());
        }
        return tipos;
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
        actualizarDeslizamientos(tpf);
        if (juegoTerminado && !finPartidaNotificado && !esperandoPromocion) {
            notificarFinPartidaIA();
        }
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
                actualizarOrientacionEtiquetas();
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








