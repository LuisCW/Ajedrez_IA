package com.mycompany.ajedrez_ia;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.prefs.Preferences;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.ComboPopup;

/**
 * Menú principal: elige rival, nivel, color y tiempo, y lanza la partida.
 */
public class MenuAjedrez extends javax.swing.JFrame {

    private static final Color FONDO = Ajedrez3DOverlayUI.FONDO;
    private static final Color FONDO_TARJETA = Ajedrez3DOverlayUI.FONDO_TARJETA;
    private static final Color FONDO_CAMPO = new Color(38, 45, 58);
    private static final Color BORDE = Ajedrez3DOverlayUI.BORDE;
    private static final Color ACENTO = Ajedrez3DOverlayUI.ACENTO;
    private static final Color TEXTO = Ajedrez3DOverlayUI.TEXTO;
    private static final Color TEXTO_SECUNDARIO = Ajedrez3DOverlayUI.TEXTO_SECUNDARIO;
    private static final String FUENTE = "Segoe UI";

    private static final Preferences PREFERENCIAS = Preferences.userNodeForPackage(MenuAjedrez.class);

    private final JTextField campoNombre = new JTextField();
    private final JComboBox<String> cbDificultad = new JComboBox<>();
    private final JComboBox<String> cbColor = new JComboBox<>(new String[]{"Blancas", "Negras", "Al azar"});
    private final JComboBox<Integer> cbTiempo = new JComboBox<>(new Integer[]{5, 10, 15, 30, 60});
    private final JLabel descripcionNivel = new JLabel(" ");
    private Pastilla modoIA;
    private Pastilla modoDosJugadores;
    private boolean contraIA = true;

    public MenuAjedrez() {
        super("Ajedrez 3D");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        setUndecorated(true);

        JPanel raiz = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, new Color(24, 28, 36), 0, getHeight(), FONDO));
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 22, 22));
                g2.setColor(BORDE);
                g2.draw(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 1, 22, 22));
                g2.dispose();
            }
        };
        raiz.setOpaque(false);
        raiz.setBorder(new EmptyBorder(14, 28, 26, 28));

        JPanel cabecera = crearCabecera();
        raiz.add(cabecera, BorderLayout.NORTH);
        raiz.add(crearOpciones(), BorderLayout.CENTER);
        raiz.add(crearBotones(), BorderLayout.SOUTH);

        // La ventana no tiene barra de título: se arrastra desde la cabecera
        MouseAdapter arrastre = new MouseAdapter() {
            private Point origen;
            @Override public void mousePressed(MouseEvent e) { origen = e.getPoint(); }
            @Override public void mouseDragged(MouseEvent e) {
                Point p = getLocation();
                setLocation(p.x + e.getX() - origen.x, p.y + e.getY() - origen.y);
            }
        };
        cabecera.addMouseListener(arrastre);
        cabecera.addMouseMotionListener(arrastre);

        setContentPane(raiz);
        setBackground(new Color(0, 0, 0, 0));
        setSize(540, 690);
        setLocationRelativeTo(null);
        actualizarModo();
        actualizarDescripcion();
    }

    // ------------------------------------------------------------------
    // Construcción
    // ------------------------------------------------------------------

    private JPanel crearCabecera() {
        JPanel cabecera = new JPanel();
        cabecera.setLayout(new BoxLayout(cabecera, BoxLayout.Y_AXIS));
        cabecera.setOpaque(false);

        JButton cerrar = new JButton("×");
        cerrar.setFont(new Font(FUENTE, Font.PLAIN, 24));
        cerrar.setForeground(TEXTO_SECUNDARIO);
        cerrar.setContentAreaFilled(false);
        cerrar.setBorderPainted(false);
        cerrar.setFocusPainted(false);
        cerrar.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        cerrar.addActionListener(e -> System.exit(0));
        JPanel filaCerrar = new JPanel(new BorderLayout());
        filaCerrar.setOpaque(false);
        filaCerrar.add(cerrar, BorderLayout.EAST);
        filaCerrar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));

        JLabel logo = new JLabel("♞", JLabel.CENTER);
        logo.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 54));
        logo.setForeground(ACENTO);
        logo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel titulo = new JLabel("AJEDREZ 3D", JLabel.CENTER);
        titulo.setFont(new Font(FUENTE, Font.BOLD, 34));
        titulo.setForeground(TEXTO);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitulo = new JLabel("Una IA que juega como un humano y aprende de tus partidas", JLabel.CENTER);
        subtitulo.setFont(new Font(FUENTE, Font.PLAIN, 13));
        subtitulo.setForeground(TEXTO_SECUNDARIO);
        subtitulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        cabecera.add(filaCerrar);
        cabecera.add(logo);
        cabecera.add(titulo);
        cabecera.add(Box.createVerticalStrut(4));
        cabecera.add(subtitulo);
        cabecera.add(Box.createVerticalStrut(20));
        return cabecera;
    }

    private JPanel crearOpciones() {
        JPanel tarjeta = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(FONDO_TARJETA);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.setColor(BORDE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g2.dispose();
            }
        };
        tarjeta.setOpaque(false);
        tarjeta.setBorder(new EmptyBorder(18, 22, 18, 22));

        // Modo de juego
        modoIA = new Pastilla("Contra la IA");
        modoDosJugadores = new Pastilla("Dos jugadores");
        modoIA.addActionListener(e -> { contraIA = true; actualizarModo(); });
        modoDosJugadores.addActionListener(e -> { contraIA = false; actualizarModo(); });
        JPanel modos = new JPanel(new GridLayout(1, 2, 10, 0));
        modos.setOpaque(false);
        modos.add(modoIA);
        modos.add(modoDosJugadores);

        // Nombre
        campoNombre.setText(PREFERENCIAS.get("nombre", "Jugador"));
        campoNombre.setFont(new Font(FUENTE, Font.PLAIN, 15));
        campoNombre.setBackground(FONDO_CAMPO);
        campoNombre.setForeground(TEXTO);
        campoNombre.setCaretColor(TEXTO);
        campoNombre.setBorder(BorderFactory.createCompoundBorder(new LineBorder(BORDE, 1, true),
                new EmptyBorder(7, 12, 7, 12)));

        // Dificultad
        for (AIDifficultyLevel nivel : AIDifficultyLevel.values()) {
            cbDificultad.addItem(nivel.getMenuLabel());
        }
        cbDificultad.setSelectedIndex(Math.min(PREFERENCIAS.getInt("nivel", AIDifficultyLevel.MEDIO.ordinal()),
                AIDifficultyLevel.values().length - 1));
        cbDificultad.addActionListener(e -> actualizarDescripcion());
        estilizarCombo(cbDificultad);
        estilizarCombo(cbColor);
        estilizarCombo(cbTiempo);
        cbTiempo.setSelectedItem(PREFERENCIAS.getInt("tiempo", 10));

        descripcionNivel.setFont(new Font(FUENTE, Font.PLAIN, 12));
        descripcionNivel.setForeground(TEXTO_SECUNDARIO);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.gridy = 0;
        tarjeta.add(modos, c);

        c.gridy++; c.insets = new Insets(16, 0, 5, 0);
        tarjeta.add(etiqueta("TU NOMBRE"), c);
        c.gridy++; c.insets = new Insets(0, 0, 0, 0);
        tarjeta.add(conAltura(campoNombre, 38), c);

        c.gridy++; c.insets = new Insets(14, 0, 5, 0);
        tarjeta.add(etiqueta("NIVEL DE LA IA"), c);
        c.gridy++; c.insets = new Insets(0, 0, 0, 0);
        tarjeta.add(conAltura(cbDificultad, 38), c);
        c.gridy++; c.insets = new Insets(5, 2, 0, 0);
        tarjeta.add(descripcionNivel, c);

        // Color y tiempo, lado a lado
        c.gridwidth = 1;
        c.weightx = 0.5;
        c.gridy++; c.insets = new Insets(14, 0, 5, 6);
        c.gridx = 0;
        tarjeta.add(etiqueta("JUEGAS CON"), c);
        c.gridx = 1; c.insets = new Insets(14, 6, 5, 0);
        tarjeta.add(etiqueta("MINUTOS POR JUGADOR"), c);
        c.gridy++;
        c.gridx = 0; c.insets = new Insets(0, 0, 0, 6);
        tarjeta.add(conAltura(cbColor, 38), c);
        c.gridx = 1; c.insets = new Insets(0, 6, 0, 0);
        tarjeta.add(conAltura(cbTiempo, 38), c);
        return tarjeta;
    }

    private JPanel crearBotones() {
        JPanel botones = new JPanel(new GridLayout(1, 2, 14, 0));
        botones.setOpaque(false);
        botones.setBorder(new EmptyBorder(20, 0, 0, 0));

        Ajedrez3DOverlayUI.BotonPlano salir = new Ajedrez3DOverlayUI.BotonPlano("Salir", false);
        salir.setPreferredSize(new Dimension(100, 48));
        salir.addActionListener(e -> System.exit(0));

        Ajedrez3DOverlayUI.BotonPlano jugar = new Ajedrez3DOverlayUI.BotonPlano("Jugar", true);
        jugar.setPreferredSize(new Dimension(100, 48));
        jugar.addActionListener(e -> iniciarJuego());
        getRootPane().setDefaultButton(jugar);

        botones.add(salir);
        botones.add(jugar);
        return botones;
    }

    private static JLabel etiqueta(String texto) {
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setFont(new Font(FUENTE, Font.BOLD, 11));
        etiqueta.setForeground(TEXTO_SECUNDARIO);
        return etiqueta;
    }

    private static <T extends JComponent> T conAltura(T componente, int altura) {
        componente.setPreferredSize(new Dimension(10, altura));
        componente.setMinimumSize(new Dimension(10, altura));
        return componente;
    }

    /**
     * Desplegable oscuro. El valor seleccionado se dibuja a mano: con el renderizador por
     * defecto el texto quedaba recortado y solo se veía una barra de color.
     */
    private <E> void estilizarCombo(JComboBox<E> combo) {
        combo.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton flecha = new JButton() {
                    @Override
                    public void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(FONDO_CAMPO);
                        g2.fillRect(0, 0, getWidth(), getHeight());
                        int cx = getWidth() / 2, cy = getHeight() / 2;
                        g2.setColor(ACENTO);
                        g2.fillPolygon(new int[]{cx - 5, cx + 5, cx}, new int[]{cy - 2, cy - 2, cy + 4}, 3);
                        g2.dispose();
                    }
                };
                flecha.setBorder(BorderFactory.createEmptyBorder());
                flecha.setContentAreaFilled(false);
                flecha.setFocusPainted(false);
                return flecha;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                g.setColor(FONDO_CAMPO);
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override
            public void paintCurrentValue(Graphics g, Rectangle bounds, boolean hasFocus) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(combo.getFont());
                g2.setColor(combo.isEnabled() ? TEXTO : TEXTO_SECUNDARIO);
                FontMetrics fm = g2.getFontMetrics();
                String texto = String.valueOf(combo.getSelectedItem());
                g2.drawString(texto, bounds.x + 4, bounds.y + (bounds.height - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }

            @Override
            protected ComboPopup createPopup() {
                BasicComboPopup popup = new BasicComboPopup(comboBox);
                popup.setBorder(new LineBorder(BORDE, 1));
                return popup;
            }
        });
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> lista, Object valor, int indice,
                                                          boolean seleccionado, boolean foco) {
                JLabel celda = (JLabel) super.getListCellRendererComponent(lista, valor, indice, seleccionado, foco);
                celda.setOpaque(true);
                celda.setFont(new Font(FUENTE, Font.PLAIN, 14));
                celda.setBackground(seleccionado ? ACENTO : FONDO_CAMPO);
                celda.setForeground(seleccionado ? new Color(30, 24, 10) : TEXTO);
                celda.setBorder(new EmptyBorder(7, 12, 7, 12));
                return celda;
            }
        });
        combo.setFont(new Font(FUENTE, Font.PLAIN, 15));
        combo.setBackground(FONDO_CAMPO);
        combo.setForeground(TEXTO);
        combo.setOpaque(true);
        combo.setFocusable(false);
        combo.setMaximumRowCount(8);
        combo.setBorder(BorderFactory.createCompoundBorder(new LineBorder(BORDE, 1, true),
                new EmptyBorder(0, 8, 0, 0)));
    }

    // ------------------------------------------------------------------
    // Comportamiento
    // ------------------------------------------------------------------

    private void actualizarModo() {
        modoIA.setSeleccionada(contraIA);
        modoDosJugadores.setSeleccionada(!contraIA);
        campoNombre.setEnabled(contraIA);
        cbDificultad.setEnabled(contraIA);
        cbColor.setEnabled(contraIA);
        actualizarDescripcion();
    }

    private void actualizarDescripcion() {
        if (!contraIA) {
            descripcionNivel.setText("Dos personas en el mismo equipo; el tablero gira en cada turno.");
            return;
        }
        AIDifficultyLevel nivel = AIDifficultyLevel.values()[Math.max(0, cbDificultad.getSelectedIndex())];
        descripcionNivel.setText(nivel.getDescription() + ". " + nivel.getDetails() + ".");
    }

    private void iniciarJuego() {
        String nombre = campoNombre.getText().trim();
        if (nombre.isEmpty()) {
            nombre = "Jugador";
        }
        AIDifficultyLevel nivel = AIDifficultyLevel.values()[Math.max(0, cbDificultad.getSelectedIndex())];
        int minutos = (Integer) cbTiempo.getSelectedItem();
        PREFERENCIAS.put("nombre", nombre);
        PREFERENCIAS.putInt("nivel", nivel.ordinal());
        PREFERENCIAS.putInt("tiempo", minutos);

        TableroAjedrez3D tablero = new TableroAjedrez3D();
        if (contraIA) {
            boolean blancas;
            switch (cbColor.getSelectedIndex()) {
                case 0: blancas = true; break;
                case 1: blancas = false; break;
                default: blancas = Math.random() < 0.5;
            }
            tablero.setupAIGame(nombre, nivel, blancas);
        }
        tablero.setDificultad(nivel.getDisplayName());
        tablero.setTiempoLimite(minutos);
        tablero.setModoVsJugador(!contraIA);

        setVisible(false);
        tablero.iniciar();
        dispose();
    }

    /** Botón de opción con forma de pastilla (modo de juego). */
    private static class Pastilla extends JButton {
        private boolean seleccionada;

        Pastilla(String texto) {
            super(texto);
            setFont(new Font(FUENTE, Font.BOLD, 14));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(100, 40));
        }

        void setSeleccionada(boolean valor) {
            seleccionada = valor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(seleccionada ? new Color(58, 50, 34) : FONDO_CAMPO);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g2.setColor(seleccionada ? ACENTO : BORDE);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            g2.setFont(getFont());
            g2.setColor(seleccionada ? ACENTO : TEXTO_SECUNDARIO);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2,
                    (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }
}
