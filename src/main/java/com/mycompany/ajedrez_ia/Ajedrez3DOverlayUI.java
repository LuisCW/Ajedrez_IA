package com.mycompany.ajedrez_ia;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Interfaz de la partida: el tablero 3D a la izquierda y una barra lateral con
 * los jugadores, relojes, piezas capturadas, estado e historial de jugadas.
 *
 * Todos los paneles son opacos y no se superponen al lienzo 3D: mezclar paneles
 * translúcidos de Swing con el lienzo nativo de jMonkeyEngine dejaba restos de
 * texto en pantalla.
 */
public class Ajedrez3DOverlayUI extends JPanel {

    // Paleta
    static final Color FONDO = new Color(18, 21, 27);
    static final Color FONDO_TARJETA = new Color(28, 33, 42);
    static final Color FONDO_TARJETA_ACTIVA = new Color(38, 45, 58);
    static final Color BORDE = new Color(48, 56, 70);
    static final Color ACENTO = new Color(226, 180, 86);
    static final Color TEXTO = new Color(236, 238, 242);
    static final Color TEXTO_SECUNDARIO = new Color(148, 158, 174);
    static final Color ALERTA = new Color(238, 96, 88);

    private static final int ANCHO_LATERAL = 320;
    private static final String FUENTE = "Segoe UI";
    private static final String FUENTE_SIMBOLOS = "Segoe UI Symbol";
    private static final List<String> ORDEN_PIEZAS = Arrays.asList("dama", "torre", "alfil", "caballo", "peon");

    private final TableroAjedrez3D tablero;
    private java.awt.Canvas tableroCanvas;

    private final TarjetaJugador tarjetaBlancas = new TarjetaJugador(true);
    private final TarjetaJugador tarjetaNegras = new TarjetaJugador(false);
    private final JPanel huecoSuperior = new JPanel(new BorderLayout());
    private final JPanel huecoInferior = new JPanel(new BorderLayout());
    private Boolean negrasAbajoActual = null;

    private final JLabel estadoLabel = new JLabel("Juegan las blancas", JLabel.CENTER);
    private final DefaultListModel<String[]> modeloHistorial = new DefaultListModel<>();
    private final JList<String[]> listaHistorial = new JList<>(modeloHistorial);
    private int jugadasMostradas = 0;
    private JButton menuButton;

    public Ajedrez3DOverlayUI(TableroAjedrez3D tablero) {
        this.tablero = tablero;
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(FONDO);

        add(crearPanelTablero(), BorderLayout.CENTER);
        add(crearBarraLateral(), BorderLayout.EAST);
        configurarInputs();
    }

    // ------------------------------------------------------------------
    // Construcción
    // ------------------------------------------------------------------

    private JPanel crearPanelTablero() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(Color.BLACK);
        try {
            com.jme3.system.JmeCanvasContext ctx = (com.jme3.system.JmeCanvasContext) tablero.getContext();
            tableroCanvas = ctx.getCanvas();
            if (tableroCanvas != null) {
                tableroCanvas.setIgnoreRepaint(true);
                tableroCanvas.setFocusable(true);
                tableroCanvas.setMinimumSize(new Dimension(320, 240));
                panel.add(tableroCanvas, BorderLayout.CENTER);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        return panel;
    }

    private JPanel crearBarraLateral() {
        JPanel lateral = new JPanel(new BorderLayout(0, 12));
        lateral.setBackground(FONDO);
        lateral.setPreferredSize(new Dimension(ANCHO_LATERAL, 10));
        lateral.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, BORDE),
                new EmptyBorder(14, 14, 14, 14)));

        // Cabecera
        JPanel cabecera = new JPanel(new BorderLayout());
        cabecera.setOpaque(false);
        JLabel titulo = new JLabel("♞  Ajedrez 3D");
        titulo.setFont(new Font(FUENTE_SIMBOLOS, Font.BOLD, 19));
        titulo.setForeground(ACENTO);
        menuButton = new BotonPlano("Menú", false);
        menuButton.setPreferredSize(new Dimension(84, 34));
        cabecera.add(titulo, BorderLayout.WEST);
        cabecera.add(menuButton, BorderLayout.EAST);

        huecoSuperior.setOpaque(false);
        huecoInferior.setOpaque(false);

        JPanel arriba = new JPanel(new BorderLayout(0, 12));
        arriba.setOpaque(false);
        arriba.add(cabecera, BorderLayout.NORTH);
        arriba.add(huecoSuperior, BorderLayout.CENTER);

        // Centro: estado + historial
        estadoLabel.setFont(new Font(FUENTE, Font.BOLD, 14));
        estadoLabel.setForeground(TEXTO);
        estadoLabel.setOpaque(true);
        estadoLabel.setBackground(FONDO_TARJETA);
        estadoLabel.setBorder(new EmptyBorder(9, 10, 9, 10));

        listaHistorial.setBackground(FONDO_TARJETA);
        listaHistorial.setFixedCellHeight(26);
        listaHistorial.setFocusable(false);
        listaHistorial.setSelectionModel(new DefaultListSelectionModel() {
            @Override
            public void setSelectionInterval(int a, int b) { /* lista de solo lectura */ }
        });
        listaHistorial.setCellRenderer(new RenderHistorial());

        JScrollPane scroll = new JScrollPane(listaHistorial,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(BORDE));
        scroll.getViewport().setBackground(FONDO_TARJETA);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(9, 0));
        scroll.getVerticalScrollBar().setBackground(FONDO_TARJETA);
        scroll.getVerticalScrollBar().setUnitIncrement(26);

        JLabel tituloHistorial = new JLabel("JUGADAS");
        tituloHistorial.setFont(new Font(FUENTE, Font.BOLD, 11));
        tituloHistorial.setForeground(TEXTO_SECUNDARIO);
        tituloHistorial.setBorder(new EmptyBorder(4, 2, 0, 0));

        JPanel cabeceraCentro = new JPanel(new BorderLayout(0, 8));
        cabeceraCentro.setOpaque(false);
        cabeceraCentro.add(estadoLabel, BorderLayout.NORTH);
        cabeceraCentro.add(tituloHistorial, BorderLayout.SOUTH);

        JPanel centro = new JPanel(new BorderLayout(0, 6));
        centro.setOpaque(false);
        centro.add(cabeceraCentro, BorderLayout.NORTH);
        centro.add(scroll, BorderLayout.CENTER);

        lateral.add(arriba, BorderLayout.NORTH);
        lateral.add(centro, BorderLayout.CENTER);
        lateral.add(huecoInferior, BorderLayout.SOUTH);

        colocarTarjetas(false);
        return lateral;
    }

    /** El jugador que ve el tablero desde su lado va abajo, como en el propio tablero. */
    private void colocarTarjetas(boolean negrasAbajo) {
        if (negrasAbajoActual != null && negrasAbajoActual == negrasAbajo) return;
        negrasAbajoActual = negrasAbajo;
        huecoSuperior.removeAll();
        huecoInferior.removeAll();
        huecoSuperior.add(negrasAbajo ? tarjetaBlancas : tarjetaNegras, BorderLayout.CENTER);
        huecoInferior.add(negrasAbajo ? tarjetaNegras : tarjetaBlancas, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private void configurarInputs() {
        menuButton.addActionListener(e -> mostrarMenuPausa(Dialog.ModalityType.APPLICATION_MODAL));
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "abrirMenuPausa");
        getActionMap().put("abrirMenuPausa", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                mostrarMenuPausa(Dialog.ModalityType.MODELESS);
            }
        });
    }

    // ------------------------------------------------------------------
    // Actualización desde el juego
    // ------------------------------------------------------------------

    public void setJugadores(String nombreBlancas, String nombreNegras, boolean negrasAbajo) {
        tarjetaBlancas.setNombre(nombreBlancas);
        tarjetaNegras.setNombre(nombreNegras);
        colocarTarjetas(negrasAbajo);
    }

    public void setTurnoBlancas(boolean turnoBlancas, boolean partidaTerminada) {
        tarjetaBlancas.setActiva(turnoBlancas && !partidaTerminada);
        tarjetaNegras.setActiva(!turnoBlancas && !partidaTerminada);
    }

    /** Piezas capturadas por cada bando (tipos: "peon", "dama"...) y ventaja material de las blancas. */
    public void setCapturas(List<String> porBlancas, List<String> porNegras, int ventajaBlancas) {
        tarjetaBlancas.setCapturas(porBlancas, ventajaBlancas > 0 ? ventajaBlancas : 0);
        tarjetaNegras.setCapturas(porNegras, ventajaBlancas < 0 ? -ventajaBlancas : 0);
    }

    public void setEstado(String texto, boolean alerta) {
        if (!texto.equals(estadoLabel.getText())) {
            estadoLabel.setText(texto);
        }
        estadoLabel.setForeground(alerta ? ALERTA : TEXTO);
    }

    public void setHistorial(List<String> jugadas) {
        if (jugadas.size() == jugadasMostradas) return;
        jugadasMostradas = jugadas.size();
        modeloHistorial.clear();
        for (int i = 0; i < jugadas.size(); i += 2) {
            modeloHistorial.addElement(new String[]{
                    (i / 2 + 1) + ".", jugadas.get(i), i + 1 < jugadas.size() ? jugadas.get(i + 1) : ""});
        }
        if (!modeloHistorial.isEmpty()) {
            listaHistorial.ensureIndexIsVisible(modeloHistorial.size() - 1);
        }
        listaHistorial.repaint();
    }

    public void setBlancasTimer(String texto) {
        tarjetaBlancas.setReloj(texto);
    }

    public void setNegrasTimer(String texto) {
        tarjetaNegras.setReloj(texto);
    }

    // Métodos de la interfaz anterior, conservados por compatibilidad
    public void setTurno(String texto) { }
    public void setBlancasInfo(String texto) { }
    public void setNegrasInfo(String texto) { }
    public void setCapturadas(String texto) { }

    public JButton getMenuButton() {
        return menuButton;
    }

    // ------------------------------------------------------------------
    // Diálogos
    // ------------------------------------------------------------------

    public void mostrarMenuPausa(Dialog.ModalityType tipoModalidad) {
        if (tablero != null) tablero.setCronometroActivo(false);
        JDialog dialog = crearDialogo("Pausa", tipoModalidad);
        JPanel panel = (JPanel) dialog.getContentPane();
        panel.add(crearTitulo("Pausa"));
        panel.add(Box.createVerticalStrut(22));
        panel.add(crearBoton("Continuar partida", true, ev -> {
            dialog.dispose();
            if (tablero != null) tablero.setCronometroActivo(true);
        }));
        agregarBotonesComunes(panel, dialog);
        mostrar(dialog);
    }

    public void mostrarMenuVictoria(String ganador, String motivo) {
        String titulo = motivo != null && motivo.equalsIgnoreCase("tiempo") ? "Victoria por tiempo" : "Jaque mate";
        mostrarDialogoResultado(titulo, "Ganan las " + ganador.toLowerCase());
    }

    public void mostrarMenuTablas() {
        mostrarDialogoResultado("Tablas", "La partida termina en empate");
    }

    private void mostrarDialogoResultado(String titulo, String subtitulo) {
        JDialog dialog = crearDialogo(titulo, Dialog.ModalityType.APPLICATION_MODAL);
        JPanel panel = (JPanel) dialog.getContentPane();
        panel.add(crearTitulo(titulo));
        panel.add(Box.createVerticalStrut(8));
        JLabel lblSubtitulo = new JLabel(subtitulo);
        lblSubtitulo.setFont(new Font(FUENTE, Font.PLAIN, 16));
        lblSubtitulo.setForeground(TEXTO_SECUNDARIO);
        lblSubtitulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(lblSubtitulo);
        panel.add(Box.createVerticalStrut(22));
        panel.add(crearBoton("Ver el tablero", false, ev -> dialog.dispose()));
        agregarBotonesComunes(panel, dialog);
        mostrar(dialog);
    }

    public void mostrarMenuPromocionPeon(String color, java.util.function.Consumer<String> onPromocion) {
        JDialog dialog = crearDialogo("Promoción", Dialog.ModalityType.APPLICATION_MODAL);
        JPanel panel = (JPanel) dialog.getContentPane();
        panel.add(crearTitulo("Corona tu peón"));
        panel.add(Box.createVerticalStrut(18));

        String[] piezas = {"dama", "torre", "alfil", "caballo"};
        JPanel fila = new JPanel(new GridLayout(1, 4, 12, 0));
        fila.setOpaque(false);
        fila.setAlignmentX(Component.CENTER_ALIGNMENT);
        fila.setMaximumSize(new Dimension(420, 104));
        for (String pieza : piezas) {
            BotonPlano boton = new BotonPlano(pieza.substring(0, 1).toUpperCase() + pieza.substring(1), false);
            boton.setSimbolo(simbolo(pieza));
            boton.setPreferredSize(new Dimension(92, 104));
            boton.addActionListener(ev -> {
                dialog.dispose();
                if (onPromocion != null) onPromocion.accept(pieza);
            });
            fila.add(boton);
        }
        panel.add(fila);
        mostrar(dialog);
    }

    private void agregarBotonesComunes(JPanel panel, JDialog dialog) {
        panel.add(Box.createVerticalStrut(10));
        panel.add(crearBoton("Nueva partida", false, ev -> {
            dialog.dispose();
            if (tablero != null) tablero.nuevaPartida();
        }));
        panel.add(Box.createVerticalStrut(10));
        panel.add(crearBoton("Menú principal", false, ev -> {
            dialog.dispose();
            java.awt.Window win = SwingUtilities.getWindowAncestor(this);
            if (win != null) win.dispose();
            if (tablero != null) tablero.abrirMenuPrincipal();
        }));
        panel.add(Box.createVerticalStrut(10));
        panel.add(crearBoton("Salir", false, ev -> System.exit(0)));
    }

    private JDialog crearDialogo(String titulo, Dialog.ModalityType modalidad) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), titulo, modalidad);
        dialog.setUndecorated(true);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(FONDO);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACENTO, 1),
                new EmptyBorder(28, 36, 28, 36)));
        dialog.setContentPane(panel);
        return dialog;
    }

    private void mostrar(JDialog dialog) {
        dialog.pack();
        dialog.setSize(Math.max(dialog.getWidth(), 380), dialog.getHeight());
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private JLabel crearTitulo(String texto) {
        JLabel titulo = new JLabel(texto);
        titulo.setFont(new Font(FUENTE, Font.BOLD, 26));
        titulo.setForeground(ACENTO);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        return titulo;
    }

    private JButton crearBoton(String texto, boolean principal, java.awt.event.ActionListener accion) {
        BotonPlano boton = new BotonPlano(texto, principal);
        boton.setAlignmentX(Component.CENTER_ALIGNMENT);
        boton.setMaximumSize(new Dimension(300, 42));
        boton.setPreferredSize(new Dimension(300, 42));
        boton.addActionListener(accion);
        return boton;
    }

    static String simbolo(String tipo) {
        switch (tipo) {
            case "dama": return "♛";
            case "torre": return "♜";
            case "alfil": return "♝";
            case "caballo": return "♞";
            case "rey": return "♚";
            default: return "♟";
        }
    }

    // ------------------------------------------------------------------
    // Componentes
    // ------------------------------------------------------------------

    /** Botón plano con esquinas redondeadas; `principal` lo rellena con el color de acento. */
    static class BotonPlano extends JButton {
        private final boolean principal;
        private boolean encima = false;
        private String simbolo = null;

        BotonPlano(String texto, boolean principal) {
            super(texto);
            this.principal = principal;
            setFont(new Font(FUENTE, Font.BOLD, 15));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { encima = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { encima = false; repaint(); }
            });
        }

        void setSimbolo(String simbolo) {
            this.simbolo = simbolo;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            Color fondo = principal ? (encima ? ACENTO.brighter() : ACENTO)
                    : (encima ? FONDO_TARJETA_ACTIVA : FONDO_TARJETA);
            g2.setColor(fondo);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
            g2.setColor(principal ? ACENTO : (encima ? ACENTO : BORDE));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

            g2.setColor(principal ? new Color(30, 24, 10) : TEXTO);
            if (simbolo != null) {
                g2.setFont(new Font(FUENTE_SIMBOLOS, Font.PLAIN, 44));
                FontMetrics fs = g2.getFontMetrics();
                g2.drawString(simbolo, (w - fs.stringWidth(simbolo)) / 2, h / 2 + 8);
                g2.setFont(new Font(FUENTE, Font.BOLD, 12));
                g2.setColor(TEXTO_SECUNDARIO);
                FontMetrics ft = g2.getFontMetrics();
                g2.drawString(getText(), (w - ft.stringWidth(getText())) / 2, h - 12);
            } else {
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(getText(), (w - fm.stringWidth(getText())) / 2,
                        (h - fm.getHeight()) / 2 + fm.getAscent());
            }
            g2.dispose();
        }
    }

    /** Tarjeta de un jugador: color, nombre, reloj y piezas que ha capturado. */
    private static class TarjetaJugador extends JPanel {
        private final boolean blancas;
        private String nombre;
        private String reloj = "10:00";
        private boolean activa = false;
        private List<String> capturas = new ArrayList<>();
        private int ventaja = 0;

        TarjetaJugador(boolean blancas) {
            this.blancas = blancas;
            this.nombre = blancas ? "Blancas" : "Negras";
            setOpaque(true);
            setBackground(FONDO);
            setPreferredSize(new Dimension(ANCHO_LATERAL - 28, 96));
        }

        void setNombre(String valor) {
            if (!valor.equals(nombre)) { nombre = valor; repaint(); }
        }

        void setReloj(String valor) {
            if (!valor.equals(reloj)) { reloj = valor; repaint(); }
        }

        void setActiva(boolean valor) {
            if (valor != activa) { activa = valor; repaint(); }
        }

        void setCapturas(List<String> piezas, int ventajaMaterial) {
            if (piezas.size() == capturas.size() && ventajaMaterial == ventaja) return;
            capturas = new ArrayList<>(piezas);
            capturas.sort((a, b) -> ORDEN_PIEZAS.indexOf(a) - ORDEN_PIEZAS.indexOf(b));
            ventaja = ventajaMaterial;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();

            g2.setColor(activa ? FONDO_TARJETA_ACTIVA : FONDO_TARJETA);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 14, 14);
            g2.setColor(activa ? ACENTO : BORDE);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);
            if (activa) {
                g2.fillRoundRect(0, 12, 4, h - 24, 4, 4);   // indicador de turno
            }

            // Color de las piezas del jugador
            int cx = 18, cy = 20;
            g2.setColor(blancas ? new Color(238, 228, 205) : new Color(46, 38, 34));
            g2.fillOval(cx, cy, 18, 18);
            g2.setColor(blancas ? new Color(160, 150, 130) : new Color(120, 112, 104));
            g2.drawOval(cx, cy, 18, 18);

            // Nombre (recortado si no cabe junto al reloj)
            g2.setFont(new Font(FUENTE, Font.BOLD, 16));
            g2.setColor(TEXTO);
            FontMetrics fn = g2.getFontMetrics();
            Font fuenteReloj = new Font("Consolas", Font.BOLD, 28);
            int anchoReloj = g2.getFontMetrics(fuenteReloj).stringWidth(reloj);
            int maxNombre = w - 46 - anchoReloj - 28;
            String texto = nombre;
            while (texto.length() > 1 && fn.stringWidth(texto) > maxNombre) {
                texto = texto.substring(0, texto.length() - 2) + "…";
            }
            g2.drawString(texto, 46, 35);

            // Reloj
            g2.setFont(fuenteReloj);
            g2.setColor(activa ? ACENTO : TEXTO_SECUNDARIO);
            g2.drawString(reloj, w - anchoReloj - 16, 39);

            // Piezas capturadas y ventaja de material
            g2.setFont(new Font(FUENTE_SIMBOLOS, Font.PLAIN, 19));
            FontMetrics fc = g2.getFontMetrics();
            int x = 16;
            String anterior = null;
            for (String pieza : capturas) {
                if (anterior != null && !anterior.equals(pieza)) x += 5;
                // Las capturas son piezas del rival: claras si este jugador lleva negras
                g2.setColor(blancas ? new Color(120, 126, 138) : new Color(232, 224, 205));
                String s = simbolo(pieza);
                if (x + fc.stringWidth(s) > w - 52) break;
                g2.drawString(s, x, 76);
                x += fc.stringWidth(s) - 5;
                anterior = pieza;
            }
            if (capturas.isEmpty()) {
                g2.setFont(new Font(FUENTE, Font.PLAIN, 12));
                g2.setColor(TEXTO_SECUNDARIO);
                g2.drawString("Sin capturas", 18, 74);
            }
            if (ventaja > 0) {
                g2.setFont(new Font(FUENTE, Font.BOLD, 14));
                g2.setColor(ACENTO);
                String s = "+" + ventaja;
                g2.drawString(s, w - g2.getFontMetrics().stringWidth(s) - 16, 75);
            }
            g2.dispose();
        }
    }

    /** Fila del historial: número, jugada de blancas, jugada de negras. */
    private class RenderHistorial extends JPanel implements ListCellRenderer<String[]> {
        private String[] fila = {"", "", ""};
        private boolean ultima = false;

        RenderHistorial() {
            setOpaque(true);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends String[]> list, String[] value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            fila = value;
            ultima = index == list.getModel().getSize() - 1;
            setBackground(index % 2 == 0 ? FONDO_TARJETA : new Color(32, 38, 48));
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int base = getHeight() / 2 + 5;
            g2.setFont(new Font(FUENTE, Font.PLAIN, 13));
            g2.setColor(TEXTO_SECUNDARIO);
            g2.drawString(fila[0], 12, base);
            g2.setFont(new Font(FUENTE, Font.BOLD, 13));
            boolean resaltarNegras = ultima && !fila[2].isEmpty();
            g2.setColor(ultima && !resaltarNegras ? ACENTO : TEXTO);
            g2.drawString(fila[1], 52, base);
            g2.setColor(resaltarNegras ? ACENTO : TEXTO);
            g2.drawString(fila[2], 160, base);
            g2.dispose();
        }
    }
}
