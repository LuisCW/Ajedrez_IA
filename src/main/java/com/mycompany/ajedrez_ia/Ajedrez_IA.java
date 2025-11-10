
package com.mycompany.ajedrez_ia;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;



public class Ajedrez_IA {
   
    public static void main(String[] args) {
        System.out.println("Iniciando Ajedrez 3D con IA...");
        
        // Establecer FlatLaf si está disponible; si no, usar LAF del sistema
        try {
            Class<?> flat = Class.forName("com.formdev.flatlaf.FlatLightLaf");
            java.lang.reflect.Method setup = flat.getMethod("setup");
            setup.invoke(null);
            UIManager.put("Component.arrowType", "triangle");
        } catch (Throwable t) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignore) {}
        }
        
        // Iniciar el menú en el hilo de eventos de Swing
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                MenuAjedrez menu = new MenuAjedrez();
                menu.setVisible(true);
            }
        }); 
    }
}
