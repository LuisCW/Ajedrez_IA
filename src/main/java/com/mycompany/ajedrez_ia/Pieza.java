package com.mycompany.ajedrez_ia;

import com.jme3.scene.Node;


public class Pieza {
    private String tipo;      // "peon", "torre", "caballo", "alfil", "dama", "rey"
    private boolean blanca;   // true si es blanca, false si es negra
    private Node nodo;        // Nodo 3D que representa la pieza en la escena


    public Pieza(String tipo, boolean blanca, Node nodo) {
        this.tipo = tipo;
        this.blanca = blanca;
        this.nodo = nodo;
    }

    public String getTipo() {
        return tipo;
    }

    public boolean esBlanca() {
        return blanca;
    }

    public Node getNodo() {
        return nodo;
    }
}