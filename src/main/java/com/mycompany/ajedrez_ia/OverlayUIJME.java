package com.mycompany.ajedrez_ia;

import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Quad;
import com.jme3.asset.AssetManager;

public class OverlayUIJME extends Node {
    private BitmapText labelTurno;
    private BitmapText labelJugador;
    private Geometry barraSuperior;
    private Geometry barraInferior;

    public OverlayUIJME(AssetManager assetManager, String textoTurno, String textoJugador) {
        // Barra superior
        Quad quadSup = new Quad(8, 0.5f);
        barraSuperior = new Geometry("BarraSuperior", quadSup);
        Material matSup = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        matSup.setColor("Color", new ColorRGBA(0.1f, 0.1f, 0.1f, 0.8f));
        barraSuperior.setMaterial(matSup);
        barraSuperior.setLocalTranslation(0, 8, 0);
        this.attachChild(barraSuperior);

        // Barra inferior
        Quad quadInf = new Quad(8, 0.5f);
        barraInferior = new Geometry("BarraInferior", quadInf);
        Material matInf = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        matInf.setColor("Color", new ColorRGBA(0.1f, 0.1f, 0.1f, 0.8f));
        barraInferior.setMaterial(matInf);
        barraInferior.setLocalTranslation(0, -0.5f, 0);
        this.attachChild(barraInferior);

        // Fuente
        BitmapFont font = assetManager.loadFont("Interface/Fonts/Default.fnt");

        // Texto turno
        labelTurno = new BitmapText(font, false);
        labelTurno.setText(textoTurno);
        labelTurno.setColor(ColorRGBA.White);
        labelTurno.setSize(0.4f);
        labelTurno.setLocalTranslation(0.2f, 8.35f, 0.1f);
        this.attachChild(labelTurno);

        // Texto jugador
        labelJugador = new BitmapText(font, false);
        labelJugador.setText(textoJugador);
        labelJugador.setColor(ColorRGBA.White);
        labelJugador.setSize(0.4f);
        labelJugador.setLocalTranslation(0.2f, -0.15f, 0.1f);
        this.attachChild(labelJugador);
    }

    public void setTurno(String texto) {
        labelTurno.setText(texto);
    }
    public void setJugador(String texto) {
        labelJugador.setText(texto);
    }
}
