package com.mycompany.ajedrez_ia;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

public class Ajedrez3DOverlayUI extends JPanel {
    private TableroAjedrez3D tablero;
    private JLabel turnoLabel;
    private JLabel blancasTimerLabel;
    private JLabel negrasTimerLabel;
    private JLabel blancasInfoLabel;
    private JLabel negrasInfoLabel;
    private JLabel capturadasLabel;
    private JButton menuButton;
    private JPanel barraSuperior, panelTurno, panelJugador1, panelJugador2, barraInferior;
    private java.awt.Canvas tableroCanvas;

    private final Color fondoPanel = new Color(34, 40, 49, 230);
    private final Color fondoPanelClaro = new Color(57, 62, 70, 220);
    private final Color textoPrincipal = new Color(255, 255, 255);
    private final Color textoAcento = new Color(0, 230, 118);
    private final Color textoSecundario = new Color(200, 220, 255);

    public Ajedrez3DOverlayUI(TableroAjedrez3D tablero) {
        this.tablero = tablero;
        setLayout(new BorderLayout());
        setOpaque(false);
        setBackground(new Color(0,0,0,0));

        crearBarraSuperior();
        crearPanelCentral();
        crearBarraInferior();
        configurarInputs();
    }

    private void crearBarraSuperior() {
        barraSuperior = new JPanel(new BorderLayout());
        barraSuperior.setOpaque(true);
        barraSuperior.setBackground(fondoPanel);
        barraSuperior.setBorder(new EmptyBorder(8, 15, 8, 15));
        
        menuButton = new JButton("Menú");
        menuButton.setFont(new Font("Segoe UI", Font.BOLD, 16));
        menuButton.setBackground(fondoPanelClaro);
        menuButton.setForeground(textoAcento);
        menuButton.setFocusPainted(false);
        menuButton.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(textoAcento, 2, true),
            new EmptyBorder(5, 15, 5, 15)
        ));
        barraSuperior.add(menuButton, BorderLayout.EAST);
        add(barraSuperior, BorderLayout.NORTH);
    }

    private void crearPanelCentral() {
        JLayeredPane panelCentral = new JLayeredPane();
        panelCentral.setOpaque(false);

        // Obtener canvas del tablero
        try {
            com.jme3.system.JmeCanvasContext ctx = (com.jme3.system.JmeCanvasContext) tablero.getContext();
            this.tableroCanvas = ctx.getCanvas();
            if (this.tableroCanvas != null) {
    // Evitar que AWT haga repaints automáticos que interfieran con JME
    try {
        this.tableroCanvas.setIgnoreRepaint(true);
    } catch (Throwable t) {
        // por si una versión no admite setIgnoreRepaint
    }

    // Asegurar que el canvas sea visible y reciba focus si hace falta
    this.tableroCanvas.setFocusable(true);
    this.tableroCanvas.setVisible(true);

    // Forzar un fondo sólido del panel contenedor para que Swing no "vea" el escritorio/ventana
    panelCentral.setOpaque(true);
    panelCentral.setBackground(Color.DARK_GRAY); // o negro, o el color que quieras para borde

    // Agregar el canvas y forzar setBounds inicial (si panelCentral ya tiene tamaño conocido, si no,
    // componentResized lo ajustará)
    panelCentral.add(this.tableroCanvas, JLayeredPane.DEFAULT_LAYER);
    this.tableroCanvas.setBounds(0, 0, panelCentral.getWidth(), panelCentral.getHeight());
}
        } catch (Exception ex) {
            ex.printStackTrace();
        }

        // Panel de turno
        panelTurno = new JPanel(new BorderLayout());
        panelTurno.setOpaque(true);
        panelTurno.setBackground(fondoPanel);
        panelTurno.setBorder(new EmptyBorder(12, 15, 12, 15));
        
        turnoLabel = new JLabel("TURNO: BLANCAS", JLabel.CENTER);
        turnoLabel.setFont(new Font("Segoe UI", Font.BOLD, 22));
        turnoLabel.setForeground(textoAcento);
        panelTurno.add(turnoLabel, BorderLayout.CENTER);
        panelTurno.setBounds(30, 30, 260, 70);
        panelCentral.add(panelTurno, JLayeredPane.PALETTE_LAYER);

        // Panel jugador 1
        panelJugador1 = new JPanel();
        panelJugador1.setLayout(new BoxLayout(panelJugador1, BoxLayout.Y_AXIS));
        panelJugador1.setOpaque(true);
        panelJugador1.setBackground(fondoPanelClaro);
        panelJugador1.setBorder(new EmptyBorder(10, 12, 10, 12));
        
        JPanel fila1 = new JPanel(new BorderLayout());
        fila1.setOpaque(false);
        JLabel jugador1Titulo = new JLabel("Jugador 1", JLabel.LEFT);
        jugador1Titulo.setFont(new Font("Segoe UI", Font.BOLD, 16));
        jugador1Titulo.setForeground(textoAcento);
        blancasTimerLabel = new JLabel("10:00", JLabel.RIGHT);
        blancasTimerLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        blancasTimerLabel.setForeground(textoPrincipal);
        fila1.add(jugador1Titulo, BorderLayout.WEST);
        fila1.add(blancasTimerLabel, BorderLayout.EAST);
        panelJugador1.add(fila1);
        
        blancasInfoLabel = new JLabel("Blancas", JLabel.LEFT);
        blancasInfoLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        blancasInfoLabel.setForeground(textoSecundario);
        blancasInfoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelJugador1.add(blancasInfoLabel);
        panelJugador1.setBounds(620, 30, 250, 80);
        panelCentral.add(panelJugador1, JLayeredPane.PALETTE_LAYER);

        // Panel jugador 2
        panelJugador2 = new JPanel();
        panelJugador2.setLayout(new BoxLayout(panelJugador2, BoxLayout.Y_AXIS));
        panelJugador2.setOpaque(true);
        panelJugador2.setBackground(fondoPanelClaro);
        panelJugador2.setBorder(new EmptyBorder(10, 12, 10, 12));
        
        JPanel fila2 = new JPanel(new BorderLayout());
        fila2.setOpaque(false);
        JLabel jugador2Titulo = new JLabel("Jugador 2", JLabel.LEFT);
        jugador2Titulo.setFont(new Font("Segoe UI", Font.BOLD, 16));
        jugador2Titulo.setForeground(textoAcento);
        negrasTimerLabel = new JLabel("10:00", JLabel.RIGHT);
        negrasTimerLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        negrasTimerLabel.setForeground(textoPrincipal);
        fila2.add(jugador2Titulo, BorderLayout.WEST);
        fila2.add(negrasTimerLabel, BorderLayout.EAST);
        panelJugador2.add(fila2);
        
        negrasInfoLabel = new JLabel("Negras", JLabel.LEFT);
        negrasInfoLabel.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        negrasInfoLabel.setForeground(textoSecundario);
        negrasInfoLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelJugador2.add(negrasInfoLabel);
        panelJugador2.setBounds(620, 120, 250, 80);
        panelCentral.add(panelJugador2, JLayeredPane.PALETTE_LAYER);

        // Listener para reposicionar
        panelCentral.addComponentListener(new java.awt.event.ComponentAdapter() {
    @Override
    public void componentResized(java.awt.event.ComponentEvent e) {
        SwingUtilities.invokeLater(() -> {
            int w = panelCentral.getWidth();
            int h = panelCentral.getHeight();
            if (tableroCanvas != null) {
                tableroCanvas.setBounds(0, 0, w, h);
            }
            int margin = 30;
            panelTurno.setBounds(margin, margin, 260, 70);
            int rightX = w - 250 - margin;
            panelJugador1.setBounds(rightX, margin, 250, 80);
            panelJugador2.setBounds(rightX, margin + 90, 250, 80);
        });
    }
});


        add(panelCentral, BorderLayout.CENTER);
    }

    private void crearBarraInferior() {
        barraInferior = new JPanel(new BorderLayout());
        barraInferior.setOpaque(true);
        barraInferior.setBackground(fondoPanel);
        barraInferior.setBorder(new EmptyBorder(8, 15, 8, 15));
        
        capturadasLabel = new JLabel("Piezas capturadas     Ultima: -     MovB: 0     MovN: 0     Ventaja: Igual");
        capturadasLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        capturadasLabel.setForeground(textoSecundario);
        barraInferior.add(capturadasLabel, BorderLayout.WEST);
        add(barraInferior, BorderLayout.SOUTH);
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

    @Override
    protected void paintComponent(Graphics g) {
        // Mantener transparencia
    }

    public void setTurno(String texto) {
        if (turnoLabel != null) turnoLabel.setText("TURNO: " + texto);
    }

    public void setBlancasTimer(String texto) {
        if (blancasTimerLabel != null) blancasTimerLabel.setText(texto);
    }

    public void setNegrasTimer(String texto) {
        if (negrasTimerLabel != null) negrasTimerLabel.setText(texto);
    }

    public void setBlancasInfo(String texto) {
        if (blancasInfoLabel != null) blancasInfoLabel.setText(texto);
    }

    public void setNegrasInfo(String texto) {
        if (negrasInfoLabel != null) negrasInfoLabel.setText(texto);
    }

    public void setCapturadas(String texto) {
        if (capturadasLabel != null) capturadasLabel.setText(texto);
    }

    public JButton getMenuButton() {
        return menuButton;
    }

    public void mostrarMenuPausa(Dialog.ModalityType tipoModalidad) {
        if (tablero != null) tablero.setCronometroActivo(false);
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Pausa", tipoModalidad);
        dialog.setUndecorated(true);
        dialog.setSize(420, 320);
        dialog.setLocationRelativeTo(this);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(fondoPanel);
        panel.setBorder(new EmptyBorder(30, 30, 30, 30));
        JLabel titulo = new JLabel("PAUSA");
        titulo.setFont(new Font("Segoe UI", Font.BOLD, 28));
        titulo.setForeground(textoAcento);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(titulo);
        panel.add(Box.createVerticalStrut(24));
        panel.add(crearBoton("Continuar partida", ev -> {
            dialog.dispose();
            if (tablero != null) tablero.setCronometroActivo(true);
        }));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Nueva partida", ev -> {
            dialog.dispose();
            if (tablero != null) tablero.nuevaPartida();
        }));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Menú principal", ev -> {
            dialog.dispose();
            java.awt.Window win = SwingUtilities.getWindowAncestor(this);
            if (win != null) win.dispose();
            if (tablero != null) tablero.abrirMenuPrincipal();
        }));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Salir", ev -> System.exit(0)));
        dialog.add(panel);
        dialog.setVisible(true);
    }

    private JButton crearBoton(String texto, java.awt.event.ActionListener action) {
        JButton btn = new JButton(texto);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 18));
        btn.setBackground(fondoPanelClaro);
        btn.setForeground(textoPrincipal);
        btn.setFocusPainted(false);
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.setMaximumSize(new Dimension(220, 40));
        btn.addActionListener(action);
        return btn;
    }

    public void mostrarMenuVictoria(String ganador, String motivo) {
        String titulo = motivo != null && motivo.equalsIgnoreCase("tiempo") ? "¡Victoria por tiempo!" : "¡Jaque Mate!";
        mostrarDialogoResultado(titulo, "Ganador: " + ganador);
    }

    public void mostrarMenuTablas() {
        mostrarDialogoResultado("¡Tablas!", "Empate");
    }

    private void mostrarDialogoResultado(String titulo, String subtitulo) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), titulo, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setSize(420, 320);
        dialog.setLocationRelativeTo(this);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(fondoPanel);
        panel.setBorder(new EmptyBorder(30, 30, 30, 30));
        JLabel lblTitulo = new JLabel(titulo);
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 28));
        lblTitulo.setForeground(textoAcento);
        lblTitulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel lblSubtitulo = new JLabel(subtitulo);
        lblSubtitulo.setFont(new Font("Segoe UI", Font.BOLD, 22));
        lblSubtitulo.setForeground(textoPrincipal);
        lblSubtitulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(lblTitulo);
        panel.add(Box.createVerticalStrut(16));
        panel.add(lblSubtitulo);
        panel.add(Box.createVerticalStrut(24));
        panel.add(crearBoton("Nueva partida", ev -> {
            dialog.dispose();
            if (tablero != null) tablero.nuevaPartida();
        }));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Revisar partida", ev -> dialog.dispose()));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Menú principal", ev -> {
            dialog.dispose();
            java.awt.Window win = SwingUtilities.getWindowAncestor(this);
            if (win != null) win.dispose();
            if (tablero != null) tablero.abrirMenuPrincipal();
        }));
        panel.add(Box.createVerticalStrut(12));
        panel.add(crearBoton("Salir", ev -> System.exit(0)));
        dialog.add(panel);
        dialog.setVisible(true);
    }

    public void mostrarMenuPromocionPeon(String color, java.util.function.Consumer<String> onPromocion) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Promoción", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setSize(420, 280);
        dialog.setLocationRelativeTo(this);
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(fondoPanel);
        panel.setBorder(new EmptyBorder(30, 30, 30, 30));
        JLabel titulo = new JLabel("Promociona tu peón " + color);
        titulo.setFont(new Font("Segoe UI", Font.BOLD, 24));
        titulo.setForeground(textoAcento);
        titulo.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(titulo);
        panel.add(Box.createVerticalStrut(16));
        String[] piezas = {"dama", "torre", "alfil", "caballo"};
        JPanel piezasPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 24, 0));
        piezasPanel.setOpaque(false);
        for (String pieza : piezas) {
            JButton btn = new JButton(pieza.toUpperCase());
            btn.setFont(new Font("Segoe UI", Font.BOLD, 14));
            btn.setBackground(fondoPanelClaro);
            btn.setForeground(textoPrincipal);
            btn.setFocusPainted(false);
            btn.setPreferredSize(new Dimension(90, 90));
            btn.addActionListener(ev -> {
                dialog.dispose();
                if (onPromocion != null) onPromocion.accept(pieza);
            });
            piezasPanel.add(btn);
        }
        panel.add(piezasPanel);
        dialog.add(panel);
        dialog.setVisible(true);
    }
    
}
