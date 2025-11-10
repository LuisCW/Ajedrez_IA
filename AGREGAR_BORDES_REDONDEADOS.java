// ============================================================
// AGREGAR ESTAS FUNCIONES EN TableroAjedrez3D.java
// Insertar ANTES de la función crearPanelPiezasCapturadas()
// (aproximadamente línea 1960)
// ============================================================

    /**
     * Crea un borde redondeado visual simple
     */
    private void crearBordeRedondeado(String nombre, float x, float y, float width, float height, 
                                      float borderWidth, ColorRGBA color, float zOffset) {
        // Línea superior
        Quad topLine = new Quad(width, borderWidth);
        Geometry topLineGeom = new Geometry(nombre + "_borde_top", topLine);
        Material borderMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        borderMat.setColor("Color", color);
        topLineGeom.setMaterial(borderMat);
        topLineGeom.setLocalTranslation(x, y + height - borderWidth, zOffset + 0.15f);
        guiNode.attachChild(topLineGeom);
        
        // Línea inferior
        Quad bottomLine = new Quad(width, borderWidth);
        Geometry bottomLineGeom = new Geometry(nombre + "_borde_bottom", bottomLine);
        bottomLineGeom.setMaterial(borderMat);
        bottomLineGeom.setLocalTranslation(x, y, zOffset + 0.15f);
        guiNode.attachChild(bottomLineGeom);
        
        // Línea izquierda
        Quad leftLine = new Quad(borderWidth, height);
        Geometry leftLineGeom = new Geometry(nombre + "_borde_left", leftLine);
        leftLineGeom.setMaterial(borderMat);
        leftLineGeom.setLocalTranslation(x, y, zOffset + 0.15f);
        guiNode.attachChild(leftLineGeom);
        
        // Línea derecha
        Quad rightLine = new Quad(borderWidth, height);
        Geometry rightLineGeom = new Geometry(nombre + "_borde_right", rightLine);
        rightLineGeom.setMaterial(borderMat);
        rightLineGeom.setLocalTranslation(x + width - borderWidth, y, zOffset + 0.15f);
        guiNode.attachChild(rightLineGeom);
    }
    
    /**
     * Crea un botón con borde elegante
     */
    private void crearBotonRedondeado(String id, String texto, float x, float y, float width, float height, 
                                     ColorRGBA colorFondo, float zOffset, float borderWidth) {
        // Sombra del botón
        Quad sombra = new Quad(width + 4f, height + 4f);
        Geometry sombraGeom = new Geometry("btn_" + id + "_sombra", sombra);
        Material sombraMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        sombraMat.setColor("Color", UI_SOMBRA);
        sombraGeom.setMaterial(sombraMat);
        sombraGeom.setLocalTranslation(x - 2f, y - 2f, zOffset - 0.1f);
        guiNode.attachChild(sombraGeom);
        
        // Fondo del botón
        Quad btnQuad = new Quad(width, height);
        Geometry btnGeom = new Geometry("btn_" + id, btnQuad);
        Material btnMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        btnMat.setColor("Color", colorFondo);
        btnGeom.setMaterial(btnMat);
        btnGeom.setLocalTranslation(x, y, zOffset);
        btnGeom.setUserData("button", id);
        btnGeom.setUserData("btnX", x);
        btnGeom.setUserData("btnY", y);
        btnGeom.setUserData("btnWidth", width);
        btnGeom.setUserData("btnHeight", height);
        guiNode.attachChild(btnGeom);
        
        // Borde brillante alrededor del botón
        crearBordeRedondeado("btn_" + id, x, y, width, height, borderWidth, 
                           new ColorRGBA(1f, 1f, 1f, 0.4f), zOffset);

        // Texto del botón
        BitmapText btnText = new BitmapText(getHudFont());
        btnText.setSize(getHudFont().getCharSet().getRenderedSize() * 1.1f);
        btnText.setText(texto);
        btnText.setColor(UI_TEXTO_PRIMARIO);
        btnText.setName("txt_" + id);
        centerTextInRect(btnText, x, y, width, height, 2);
        btnText.move(0, 0, zOffset + 0.5f);
        guiNode.attachChild(btnText);
    }

// ============================================================
// CAMBIAR EN LA FUNCIÓN mostrarMenuPausa() (línea ~1367)
// ============================================================
// BUSCAR:
//     crearBotonEstilizado("pausa_" + idsBotones[i], textosBotones[i].toUpperCase(), 
//                        btnX, btnY, btnWidth, btnHeight, coloresBotones[i], 11.5f);
//
// REEMPLAZAR POR:
//     crearBotonRedondeado("pausa_" + idsBotones[i], textosBotones[i].toUpperCase(), 
//                        btnX, btnY, btnWidth, btnHeight, coloresBotones[i], 11.5f, 3f);

// ============================================================
// PARA AGREGAR BORDES A LOS RELOJES DE JUGADORES
// Buscar en iniciarCronometros() la sección de los relojes
// Después de crear relojBlancasFondoGeom, agregar:
// ============================================================
//     crearBordeRedondeado("reloj_blancas", relojX, relojYBlancas, relojWidth, relojHeight, 
//                         2f, UI_ACENTO_AZUL, -0.7f);
//
// Y después de crear relojNegrasFondoGeom, agregar:
//     crearBordeRedondeado("reloj_negras", relojX, relojYNegras, relojWidth, relojHeight, 
//                         2f, UI_DIVISOR, -0.7f);

// ============================================================
// RESULTADO ESPERADO:
// ============================================================
// ✅ Botones del menú de pausa con bordes blancos brillantes
// ✅ Relojes de jugadores con bordes de color (azul para activo, gris para inactivo)
// ✅ Más espacio entre "JUEGO PAUSADO" y botones (ya aplicado)
// ✅ Aspecto más elegante y profesional

