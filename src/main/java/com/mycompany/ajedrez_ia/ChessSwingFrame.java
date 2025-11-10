package com.mycompany.ajedrez_ia;

import com.jme3.system.JmeCanvasContext;
import com.jme3.app.SimpleApplication;
import javax.swing.*;
import java.awt.*;

public class ChessSwingFrame extends JFrame {
    public ChessSwingFrame(SimpleApplication app, JPanel overlayUI) {
        super("Ajedrez 3D con IA");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(true);
        setSize(1280, 800);
        setLocationRelativeTo(null);

        // Crear menú superior
        JMenuBar menuBar = new JMenuBar();
        JMenu menu = new JMenu("Menú");
        JMenuItem nuevaPartida = new JMenuItem("Nueva partida");
        JMenuItem reiniciar = new JMenuItem("Reiniciar");
        JMenuItem salir = new JMenuItem("Salir");
        menu.add(nuevaPartida);
        menu.add(reiniciar);
        menu.addSeparator();
        menu.add(salir);
        menuBar.add(menu);
        setJMenuBar(menuBar);

        nuevaPartida.addActionListener(e -> JOptionPane.showMessageDialog(this, "Función: Nueva partida", "Menú", JOptionPane.INFORMATION_MESSAGE));
        reiniciar.addActionListener(e -> JOptionPane.showMessageDialog(this, "Función: Reiniciar partida", "Menú", JOptionPane.INFORMATION_MESSAGE));
        salir.addActionListener(e -> System.exit(0));

    // Obtener canvas de JME
    JmeCanvasContext ctx = (JmeCanvasContext) app.getContext();
    Canvas canvas = ctx.getCanvas();
    canvas.setPreferredSize(new Dimension(1280, 800));
    canvas.setMinimumSize(new Dimension(1280, 800));
    canvas.setMaximumSize(new Dimension(1280, 800));
    canvas.setFocusable(true);

    // Usar BorderLayout clásico
    getContentPane().setLayout(new BorderLayout());
    getContentPane().add(canvas, BorderLayout.CENTER);

    // Overlay Swing como GlassPane
    overlayUI.setOpaque(false);
    setGlassPane(overlayUI);
    getGlassPane().setVisible(true);

    validate();
    canvas.requestFocus();
    canvas.repaint();
    setVisible(true);
    }
}
