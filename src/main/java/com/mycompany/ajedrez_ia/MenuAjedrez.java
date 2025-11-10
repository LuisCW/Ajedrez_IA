package com.mycompany.ajedrez_ia;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.ComboPopup;

public class MenuAjedrez extends javax.swing.JFrame {

    // Opciones configurables
    private String dificultad = "Medio";
    private int tiempoLimite = 10;
    private boolean vsJugador = false;
    private String resolucion = "1024x768";

    // Componentes del menú
    private JComboBox<String> cbDificultad;
    private JComboBox<Integer> cbTiempoLimite;
    private JComboBox<String> cbResolucion;
    private JRadioButton rbVsIA;
    private JRadioButton rbVsJugador;

    // Colores del tema
    private final Color COLOR_PRIMARIO = new Color(15, 23, 42);
    private final Color COLOR_SECUNDARIO = new Color(30, 41, 59);
    private final Color COLOR_ACENTO = new Color(59, 130, 246);
    private final Color COLOR_ACENTO_HOVER = new Color(96, 165, 250);
    private final Color COLOR_TEXTO = new Color(248, 250, 252);
    private final Color COLOR_TEXTO_SECUNDARIO = new Color(148, 163, 184);
    private final Color COLOR_BOTON_INICIAR = new Color(34, 197, 94);
    private final Color COLOR_BOTON_INICIAR_HOVER = new Color(22, 163, 74);
    private final Color COLOR_BOTON_SALIR = new Color(239, 68, 68);
    private final Color COLOR_BOTON_SALIR_HOVER = new Color(220, 38, 38);
    private final Color COLOR_INPUT_BG = new Color(51, 65, 85);
    private final Color COLOR_INPUT_BORDER = new Color(71, 85, 105);

    public MenuAjedrez() {
        super("Strategic Chess 3D - Neural Edition");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        setUndecorated(true);

        // Panel principal con borde redondeado
        JPanel panelPrincipal = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                // Fondo con degradado diagonal
                GradientPaint gp = new GradientPaint(
                        0, 0, COLOR_PRIMARIO,
                        getWidth(), getHeight(), new Color(20, 30, 55));
                g2d.setPaint(gp);

                RoundRectangle2D roundedRectangle = new RoundRectangle2D.Float(
                        0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g2d.fill(roundedRectangle);

                // Borde brillante
                g2d.setStroke(new BasicStroke(2f));
                g2d.setColor(new Color(59, 130, 246, 100));
                g2d.draw(roundedRectangle);
                
                // Efecto de brillo interior
                g2d.setColor(new Color(255, 255, 255, 8));
                g2d.fillRoundRect(1, 1, getWidth() - 3, getHeight() / 3, 20, 20);
            }
        };

        panelPrincipal.setLayout(new BorderLayout());
        panelPrincipal.setBorder(new EmptyBorder(25, 25, 25, 25));

        // Barra superior mejorada
        JPanel barraSuperior = new JPanel(new BorderLayout());
        barraSuperior.setOpaque(false);

        // Logo con efecto
        JLabel lblLogo = new JLabel("♞") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, 
                                   RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                
                // Sombra del logo
                g2d.setColor(new Color(59, 130, 246, 50));
                g2d.setFont(getFont());
                g2d.drawString(getText(), 2, getHeight() - 5);
                
                // Logo principal
                g2d.setColor(COLOR_ACENTO);
                g2d.drawString(getText(), 0, getHeight() - 7);
            }
        };
        lblLogo.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 32));
        lblLogo.setForeground(COLOR_ACENTO);
        lblLogo.setBorder(new EmptyBorder(0, 5, 0, 0));

        JButton btnCerrar = new JButton("×");
        btnCerrar.setFont(new Font("Arial", Font.PLAIN, 24));
        btnCerrar.setForeground(COLOR_TEXTO_SECUNDARIO);
        btnCerrar.setContentAreaFilled(false);
        btnCerrar.setBorderPainted(false);
        btnCerrar.setFocusPainted(false);
        btnCerrar.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnCerrar.addActionListener(e -> System.exit(0));
        btnCerrar.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                btnCerrar.setForeground(COLOR_BOTON_SALIR);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btnCerrar.setForeground(COLOR_TEXTO_SECUNDARIO);
            }
        });

        barraSuperior.add(lblLogo, BorderLayout.WEST);
        barraSuperior.add(btnCerrar, BorderLayout.EAST);

        // Panel de título renovado
        JPanel panelTitulo = new JPanel();
        panelTitulo.setLayout(new BoxLayout(panelTitulo, BoxLayout.Y_AXIS));
        panelTitulo.setOpaque(false);
        panelTitulo.setBorder(new EmptyBorder(20, 0, 35, 0));

        JLabel lblTitulo = new JLabel("STRATEGIC CHESS") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, 
                                   RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                
                // Sombra del título
                g2d.setColor(new Color(0, 0, 0, 100));
                g2d.setFont(getFont());
                FontMetrics fm = g2d.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(getText())) / 2;
                g2d.drawString(getText(), x + 2, 32);
                
                // Título con degradado
                GradientPaint gp = new GradientPaint(
                    0, 0, COLOR_TEXTO,
                    getWidth(), 0, new Color(59, 130, 246));
                g2d.setPaint(gp);
                g2d.drawString(getText(), x, 30);
            }
        };
        lblTitulo.setFont(new Font("Arial", Font.BOLD, 38));
        lblTitulo.setForeground(COLOR_TEXTO);
        lblTitulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel lblSubtitulo = new JLabel("« NEURAL AI POWERED »");
        lblSubtitulo.setFont(new Font("Arial", Font.BOLD, 13));
        lblSubtitulo.setForeground(COLOR_ACENTO);
        lblSubtitulo.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel lblVersion = new JLabel("Version 3.0 • TensorFlow Enhanced");
        lblVersion.setFont(new Font("Arial", Font.PLAIN, 11));
        lblVersion.setForeground(COLOR_TEXTO_SECUNDARIO);
        lblVersion.setAlignmentX(Component.CENTER_ALIGNMENT);

        panelTitulo.add(lblTitulo);
        panelTitulo.add(Box.createRigidArea(new Dimension(0, 8)));
        panelTitulo.add(lblSubtitulo);
        panelTitulo.add(Box.createRigidArea(new Dimension(0, 5)));
        panelTitulo.add(lblVersion);

        // Panel de opciones mejorado
        JPanel panelOpcionesExterno = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                // Fondo con efecto glassmorphism
                g2d.setColor(new Color(255, 255, 255, 8));
                RoundRectangle2D roundedRectangle = new RoundRectangle2D.Float(
                        0, 0, getWidth() - 1, getHeight() - 1, 15, 15);
                g2d.fill(roundedRectangle);

                // Borde doble para profundidad
                g2d.setStroke(new BasicStroke(1.5f));
                g2d.setColor(new Color(255, 255, 255, 40));
                g2d.draw(roundedRectangle);
                
                g2d.setStroke(new BasicStroke(1f));
                g2d.setColor(new Color(59, 130, 246, 30));
                RoundRectangle2D innerBorder = new RoundRectangle2D.Float(
                        2, 2, getWidth() - 5, getHeight() - 5, 13, 13);
                g2d.draw(innerBorder);
            }
        };
        panelOpcionesExterno.setOpaque(false);
        panelOpcionesExterno.setLayout(new BorderLayout());
        panelOpcionesExterno.setBorder(new EmptyBorder(20, 25, 20, 25));

        JPanel panelOpciones = new JPanel();
        panelOpciones.setLayout(new GridLayout(4, 1, 0, 22));
        panelOpciones.setOpaque(false);

        Font fuenteEtiquetas = new Font("Arial", Font.BOLD, 13);

        // 1. Dificultad
        JPanel panelDificultad = crearPanelOpcion("» DIFICULTAD", fuenteEtiquetas, COLOR_TEXTO);
        cbDificultad = new JComboBox<>(new String[]{
            "Fácil", "Medio", "Difícil", "Muy Difícil", "Legendario", "Extremo", "Personalizado"
        });
        cbDificultad.setSelectedItem("Medio");
        personalizarComboBox(cbDificultad);
        panelDificultad.add(cbDificultad, BorderLayout.CENTER);

        // 2. Tiempo límite
        JPanel panelTiempo = crearPanelOpcion("» TIEMPO DE PARTIDA (min)", fuenteEtiquetas, COLOR_TEXTO);
        cbTiempoLimite = new JComboBox<>(new Integer[]{5, 10, 15, 30, 60});
        cbTiempoLimite.setSelectedItem(tiempoLimite);
        personalizarComboBox(cbTiempoLimite);
        panelTiempo.add(cbTiempoLimite, BorderLayout.CENTER);

        // 3. Modo de juego
        JPanel panelModo = crearPanelOpcion("» MODO DE JUEGO", fuenteEtiquetas, COLOR_TEXTO);
        JPanel contenedorBotones = new JPanel(new FlowLayout(FlowLayout.CENTER, 15, 0));
        contenedorBotones.setOpaque(false);

        rbVsIA = crearRadioButton("CONTRA IA", !vsJugador);
        rbVsJugador = crearRadioButton("DOS JUGADORES", vsJugador);

        ButtonGroup bgModoJuego = new ButtonGroup();
        bgModoJuego.add(rbVsIA);
        bgModoJuego.add(rbVsJugador);

        contenedorBotones.add(rbVsIA);
        contenedorBotones.add(rbVsJugador);
        panelModo.add(contenedorBotones, BorderLayout.CENTER);

        // 4. Resolución
        JPanel panelResolucion = crearPanelOpcion("» RESOLUCIÓN", fuenteEtiquetas, COLOR_TEXTO);
        cbResolucion = new JComboBox<>(new String[]{"800x600", "1024x768", "1280x720", "1920x1080"});
        cbResolucion.setSelectedItem(resolucion);
        personalizarComboBox(cbResolucion);
        panelResolucion.add(cbResolucion, BorderLayout.CENTER);

        panelOpciones.add(panelDificultad);
        panelOpciones.add(panelTiempo);
        panelOpciones.add(panelModo);
        panelOpciones.add(panelResolucion);

        panelOpcionesExterno.add(panelOpciones, BorderLayout.CENTER);

        // Panel de botones mejorado
        JPanel panelBotones = new JPanel(new GridLayout(1, 2, 20, 0));
        panelBotones.setOpaque(false);
        panelBotones.setBorder(new EmptyBorder(35, 0, 5, 0));

        JButton btnSalir = crearBotonPremium("« SALIR", COLOR_BOTON_SALIR, COLOR_BOTON_SALIR_HOVER);
        btnSalir.addActionListener(e -> System.exit(0));

        JButton btnIniciar = crearBotonPremium("INICIAR PARTIDA »", COLOR_BOTON_INICIAR, COLOR_BOTON_INICIAR_HOVER);
        btnIniciar.addActionListener(e -> iniciarJuego());

        panelBotones.add(btnSalir);
        panelBotones.add(btnIniciar);

        // Ensamblar componentes
        JPanel contenedorCentral = new JPanel(new BorderLayout());
        contenedorCentral.setOpaque(false);
        contenedorCentral.add(panelTitulo, BorderLayout.NORTH);
        contenedorCentral.add(panelOpcionesExterno, BorderLayout.CENTER);
        contenedorCentral.add(panelBotones, BorderLayout.SOUTH);

        panelPrincipal.add(barraSuperior, BorderLayout.NORTH);
        panelPrincipal.add(contenedorCentral, BorderLayout.CENTER);

        // Permitir arrastrar la ventana
        MouseAdapter maArrastrar = new MouseAdapter() {
            private int startX, startY;

            @Override
            public void mousePressed(MouseEvent e) {
                startX = e.getX();
                startY = e.getY();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                setLocation(getLocation().x + e.getX() - startX,
                           getLocation().y + e.getY() - startY);
            }
        };

        barraSuperior.addMouseListener(maArrastrar);
        barraSuperior.addMouseMotionListener(maArrastrar);
        panelTitulo.addMouseListener(maArrastrar);
        panelTitulo.addMouseMotionListener(maArrastrar);

        add(panelPrincipal);
        setSize(520, 640);
        setLocationRelativeTo(null);
        setBackground(new Color(0, 0, 0, 0));
    }

    private JPanel crearPanelOpcion(String titulo, Font fuente, Color colorTexto) {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);

        JLabel etiqueta = new JLabel(titulo);
        etiqueta.setFont(fuente);
        etiqueta.setForeground(colorTexto);
        etiqueta.setHorizontalAlignment(SwingConstants.LEFT);

        panel.add(etiqueta, BorderLayout.NORTH);
        return panel;
    }

    private <E> void personalizarComboBox(JComboBox<E> comboBox) {
        comboBox.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton button = new JButton() {
                    @Override
                    public void paintComponent(Graphics g) {
                        Graphics2D g2d = (Graphics2D) g;
                        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                           RenderingHints.VALUE_ANTIALIAS_ON);
                        
                        // Fondo del botón
                        g2d.setColor(COLOR_ACENTO);
                        g2d.fillRect(0, 0, getWidth(), getHeight());
                        
                        // Dibujar flecha
                        int[] xPoints = {getWidth()/2 - 4, getWidth()/2 + 4, getWidth()/2};
                        int[] yPoints = {getHeight()/2 - 2, getHeight()/2 - 2, getHeight()/2 + 3};
                        g2d.setColor(COLOR_TEXTO);
                        g2d.fillPolygon(xPoints, yPoints, 3);
                    }
                };
                button.setBorder(BorderFactory.createEmptyBorder());
                button.setContentAreaFilled(false);
                button.setFocusPainted(false);
                button.setPreferredSize(new Dimension(30, 30));
                return button;
            }

            @Override
            protected ComboPopup createPopup() {
                return new BasicComboPopup(comboBox) {
                    @Override
                    protected void configurePopup() {
                        super.configurePopup();
                        setBorder(new LineBorder(COLOR_ACENTO, 2));
                        setBackground(COLOR_INPUT_BG);
                    }
                };
            }
        });

        comboBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, 
                                                         int index, boolean isSelected, 
                                                         boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(
                    list, value, index, isSelected, cellHasFocus);

                label.setOpaque(true);
                label.setHorizontalAlignment(CENTER);
                label.setFont(new Font("Arial", Font.PLAIN, 14));

                if (isSelected) {
                    label.setBackground(COLOR_ACENTO);
                    label.setForeground(COLOR_TEXTO);
                } else {
                    label.setBackground(COLOR_INPUT_BG);
                    label.setForeground(COLOR_TEXTO);
                }

                label.setBorder(new EmptyBorder(10, 15, 10, 15));
                return label;
            }
        });

        comboBox.setFont(new Font("Arial", Font.PLAIN, 14));
        comboBox.setBackground(COLOR_INPUT_BG);
        comboBox.setForeground(COLOR_TEXTO);
        comboBox.setFocusable(true);
        comboBox.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(COLOR_INPUT_BORDER, 2, true),
                new EmptyBorder(8, 15, 8, 5)
        ));
        
        // Asegurar que el valor seleccionado se muestre correctamente
        comboBox.setMaximumRowCount(7);
    }

    private JRadioButton crearRadioButton(String texto, boolean seleccionado) {
        JRadioButton radioButton = new JRadioButton(texto);
        radioButton.setFont(new Font("Arial", Font.BOLD, 12));
        radioButton.setForeground(COLOR_TEXTO);
        radioButton.setOpaque(false);
        radioButton.setFocusPainted(false);
        radioButton.setSelected(seleccionado);
        radioButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        // Efecto hover
        radioButton.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (radioButton.isEnabled()) {
                    radioButton.setForeground(COLOR_ACENTO);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                radioButton.setForeground(COLOR_TEXTO);
            }
        });

        return radioButton;
    }

    private JButton crearBotonPremium(String texto, Color colorFondo, Color colorHover) {
        JButton boton = new JButton(texto) {
            private boolean hover = false;
            
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                Color currentColor = hover ? colorHover : colorFondo;
                
                // Sombra del botón
                g2d.setColor(new Color(0, 0, 0, 60));
                g2d.fillRoundRect(2, 4, getWidth() - 4, getHeight() - 4, 12, 12);

                // Gradiente del botón
                GradientPaint gp = new GradientPaint(
                        0, 0, currentColor.brighter(),
                        0, getHeight(), currentColor.darker());
                g2d.setPaint(gp);
                g2d.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);

                // Brillo superior
                g2d.setColor(new Color(255, 255, 255, 30));
                g2d.fillRoundRect(1, 1, getWidth() - 3, getHeight() / 2, 12, 12);

                // Borde
                g2d.setColor(new Color(255, 255, 255, 100));
                g2d.setStroke(new BasicStroke(1.5f));
                g2d.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);

                // Texto
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                                   RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                FontMetrics fm = g2d.getFontMetrics();
                Rectangle2D r = fm.getStringBounds(getText(), g2d);
                int x = (getWidth() - (int) r.getWidth()) / 2;
                int y = (getHeight() - (int) r.getHeight()) / 2 + fm.getAscent();

                // Sombra del texto
                g2d.setColor(new Color(0, 0, 0, 100));
                g2d.drawString(getText(), x + 1, y + 1);
                
                // Texto principal
                g2d.setColor(COLOR_TEXTO);
                g2d.drawString(getText(), x, y);
            }
            
            {
                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        hover = true;
                        setCursor(new Cursor(Cursor.HAND_CURSOR));
                        repaint();
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        hover = false;
                        repaint();
                    }
                });
            }
        };

        boton.setFont(new Font("Arial", Font.BOLD, 14));
        boton.setForeground(COLOR_TEXTO);
        boton.setContentAreaFilled(false);
        boton.setBorderPainted(false);
        boton.setFocusPainted(false);
        boton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        boton.setPreferredSize(new Dimension(140, 52));

        return boton;
    }

    private void iniciarJuego() {
        dificultad = (String) cbDificultad.getSelectedItem();
        tiempoLimite = (Integer) cbTiempoLimite.getSelectedItem();
        vsJugador = rbVsJugador.isSelected();
        resolucion = (String) cbResolucion.getSelectedItem();

        Timer timer = new Timer(10, new ActionListener() {
            float opacity = 1.0f;

            @Override
            public void actionPerformed(ActionEvent e) {
                opacity -= 0.05f;
                if (opacity <= 0) {
                    ((Timer) e.getSource()).stop();
                    setVisible(false);

                    TableroAjedrez3D tablero = new TableroAjedrez3D();
                    
                    if (!vsJugador) {
                        AIDifficultyLevel nivelIA;
                        switch (dificultad) {
                            case "Fácil":
                                nivelIA = AIDifficultyLevel.FACIL;
                                break;
                            case "Medio":
                                nivelIA = AIDifficultyLevel.MEDIO;
                                break;
                            case "Difícil":
                                nivelIA = AIDifficultyLevel.DIFICIL;
                                break;
                            case "Muy Difícil":
                                nivelIA = AIDifficultyLevel.MUY_DIFICIL;
                                break;
                            case "Legendario":
                                nivelIA = AIDifficultyLevel.LEGENDARIO;
                                break;
                            case "Extremo":
                                nivelIA = AIDifficultyLevel.EXTREMO;
                                break;
                            case "Personalizado":
                                nivelIA = AIDifficultyLevel.PERSONALIZADO;
                                break;
                            default:
                                nivelIA = AIDifficultyLevel.MEDIO;
                        }
                        
                        String nombreJugador = JOptionPane.showInputDialog(
                            MenuAjedrez.this,
                            "Introduce tu nombre:",
                            "Configuración de Partida",
                            JOptionPane.QUESTION_MESSAGE
                        );
                        
                        if (nombreJugador == null || nombreJugador.trim().isEmpty()) {
                            nombreJugador = "Jugador";
                        }
                        
                        int opcionColor = JOptionPane.showConfirmDialog(
                            MenuAjedrez.this,
                            "¿Quieres jugar con las piezas blancas?",
                            "Selección de Color",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.QUESTION_MESSAGE
                        );
                        
                        boolean jugadorEsBlancas = (opcionColor == JOptionPane.YES_OPTION);
                        tablero.setupAIGame(nombreJugador, nivelIA, jugadorEsBlancas);
                    }

                    tablero.setDificultad(dificultad);
                    tablero.setTiempoLimite(tiempoLimite);
                    tablero.setModoVsJugador(vsJugador);
                    tablero.setResolucion(resolucion);
                    tablero.iniciar();

                    dispose();
                } else {
                    setOpacity(opacity);
                }
            }
        });

        timer.start();
    }

    public void setOpacity(float opacity) {
        WindowUtils.setWindowOpacity(this, opacity);
    }

    private static class WindowUtils {
        public static void setWindowOpacity(Window window, float opacity) {
            try {
                Class<?> awtUtilitiesClass = Class.forName("com.sun.awt.AWTUtilities");
                java.lang.reflect.Method setWindowOpacityMethod = awtUtilitiesClass.getMethod(
                        "setWindowOpacity", Window.class, float.class);
                setWindowOpacityMethod.invoke(null, window, opacity);
            } catch (Exception e) {
                window.setBackground(new Color(0, 0, 0, (int) (opacity * 255)));
            }
        }
    }

    @SuppressWarnings("unused")
    private void initComponents() {
        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 400, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 300, Short.MAX_VALUE)
        );
        pack();
    }
}