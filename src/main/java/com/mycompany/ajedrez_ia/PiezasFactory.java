package com.mycompany.ajedrez_ia;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Box;
import com.jme3.util.BufferUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Genera los modelos 3D de las piezas (estilo Staunton) por código.
 *
 * Cada pieza es un cuerpo de revolución con el perfil suavizado por splines, más
 * los detalles propios (almenas, corona, cruz, cabeza del caballo). Las medidas
 * están pensadas para casillas de 0.25 unidades. El eje X local es "hacia delante":
 * el tablero orienta cada bando hacia el rival.
 */
public class PiezasFactory {

    private static final int SEGMENTOS = 56;

    private final Material materialBlanco;
    private final Material materialNegro;
    private final Material materialDetalleOscuro;
    private final Material materialCorteMarfil;

    public PiezasFactory(AssetManager assetManager) {
        // Marfil cálido y ébano pulido: el brillo especular es lo que da volumen a las piezas
        materialBlanco = crearMaterial(assetManager,
                new ColorRGBA(0.93f, 0.88f, 0.78f, 1f), new ColorRGBA(0.80f, 0.76f, 0.68f, 1f),
                new ColorRGBA(0.95f, 0.93f, 0.88f, 1f), 42f);
        materialNegro = crearMaterial(assetManager,
                new ColorRGBA(0.17f, 0.13f, 0.11f, 1f), new ColorRGBA(0.20f, 0.16f, 0.14f, 1f),
                new ColorRGBA(0.85f, 0.80f, 0.74f, 1f), 56f);
        materialDetalleOscuro = crearMaterial(assetManager,
                new ColorRGBA(0.04f, 0.03f, 0.03f, 1f), new ColorRGBA(0.04f, 0.03f, 0.03f, 1f),
                new ColorRGBA(0.2f, 0.2f, 0.2f, 1f), 16f);
        // En el marfil el corte del alfil se ve como una ranura en sombra, no como una raya negra
        materialCorteMarfil = crearMaterial(assetManager,
                new ColorRGBA(0.42f, 0.35f, 0.27f, 1f), new ColorRGBA(0.30f, 0.25f, 0.19f, 1f),
                new ColorRGBA(0.15f, 0.15f, 0.15f, 1f), 16f);
    }

    private static Material crearMaterial(AssetManager assetManager, ColorRGBA difuso, ColorRGBA ambiente,
                                          ColorRGBA especular, float brillo) {
        Material material = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        material.setBoolean("UseMaterialColors", true);
        material.setColor("Diffuse", difuso);
        material.setColor("Ambient", ambiente);
        material.setColor("Specular", especular);
        material.setFloat("Shininess", brillo);
        material.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        return material;
    }

    /** Crea el modelo de una pieza: "peon", "torre", "caballo", "alfil", "dama" o "rey". */
    public Node crear(String tipo, boolean blanca) {
        Node modelo = new Node(tipo + (blanca ? "_blanco" : "_negro") + "_modelo");
        Material material = blanca ? materialBlanco : materialNegro;
        switch (tipo) {
            case "peon": construirPeon(modelo, material); break;
            case "torre": construirTorre(modelo, material); break;
            case "caballo":
                construirCaballo(modelo, material);
                // El caballo se modela mirando a +X. Se gira ~36° hacia el rival (blancas hacia -Z) para que,
                // desde la cámara del jugador, se vea de tres cuartos y no de espaldas
                float giro = FastMath.DEG_TO_RAD * 36f;
                modelo.rotate(0f, blanca ? giro : FastMath.PI + giro, 0f);
                break;
            case "alfil": construirAlfil(modelo, material); break;
            case "dama": construirDama(modelo, material); break;
            case "rey": construirRey(modelo, material); break;
            default: throw new IllegalArgumentException("Pieza desconocida: " + tipo);
        }
        modelo.setShadowMode(RenderQueue.ShadowMode.CastAndReceive);
        for (Spatial hijo : modelo.getChildren()) {
            hijo.setShadowMode(RenderQueue.ShadowMode.CastAndReceive);
        }
        return modelo;
    }

    // ------------------------------------------------------------------
    // Piezas
    // ------------------------------------------------------------------

    private void construirPeon(Node modelo, Material material) {
        List<float[]> p = base(0.060f);
        punto(p, 0.031f, 0.052f);
        punto(p, 0.024f, 0.072f);
        punto(p, 0.021f, 0.090f);
        collar(p, 0.021f, 0.037f, 0.097f);
        arco(p, 0.139f, 0.031f, -58f, 90f, 9);
        agregar(modelo, "cuerpo", torno(p), material);
    }

    private void construirTorre(Node modelo, Material material) {
        List<float[]> p = base(0.070f);
        punto(p, 0.047f, 0.052f);
        punto(p, 0.043f, 0.085f);
        punto(p, 0.041f, 0.122f);
        punto(p, 0.044f, 0.134f);
        punto(p, 0.055f, 0.142f);
        punto(p, 0.059f, 0.148f);
        punto(p, 0.059f, 0.158f);
        agregar(modelo, "cuerpo", torno(p), material);

        // Almenas: seis sectores de anillo sobre la plataforma
        MallaBuilder almenas = new MallaBuilder();
        int cantidad = 6;
        float paso = FastMath.TWO_PI / cantidad;
        for (int i = 0; i < cantidad; i++) {
            almenas.sector(0.040f, 0.059f, 0.156f, 0.190f, i * paso, i * paso + paso * 0.62f, 5);
        }
        agregar(modelo, "almenas", almenas.construir(), material);
        // Suelo interior ligeramente hundido para que la torre no parezca maciza
        MallaBuilder suelo = new MallaBuilder();
        suelo.disco(0.041f, 0.160f, 20);
        agregar(modelo, "suelo", suelo.construir(), material);
    }

    private void construirAlfil(Node modelo, Material material) {
        List<float[]> p = base(0.068f);
        punto(p, 0.035f, 0.054f);
        punto(p, 0.028f, 0.088f);
        punto(p, 0.025f, 0.118f);
        collar(p, 0.025f, 0.043f, 0.126f);
        punto(p, 0.027f, 0.146f);
        punto(p, 0.035f, 0.160f);
        punto(p, 0.037f, 0.173f);
        punto(p, 0.033f, 0.189f);
        punto(p, 0.023f, 0.205f);
        punto(p, 0.011f, 0.217f);
        punto(p, 0.006f, 0.221f);
        arco(p, 0.231f, 0.011f, -55f, 90f, 6);
        agregar(modelo, "cuerpo", torno(p), material);

        // Corte de la mitra: un disco oscuro inclinado que asoma por un lado
        List<float[]> disco = new ArrayList<>();
        punto(disco, 0.0f, -0.0017f);
        punto(disco, 0.0305f, -0.0017f);
        punto(disco, 0.0305f, 0.0017f);
        punto(disco, 0.0f, 0.0017f);
        Material materialCorte = material == materialBlanco ? materialCorteMarfil : materialDetalleOscuro;
        Geometry corte = agregar(modelo, "corte", new LatheMesh(aPerfil(disco), 28, true, true), materialCorte);
        corte.setLocalTranslation(0.012f, 0.188f, 0f);
        corte.rotate(0f, 0f, FastMath.DEG_TO_RAD * 42f);
    }

    private void construirDama(Node modelo, Material material) {
        List<float[]> p = base(0.076f);
        punto(p, 0.041f, 0.058f);
        punto(p, 0.032f, 0.098f);
        punto(p, 0.027f, 0.138f);
        punto(p, 0.026f, 0.162f);
        collar(p, 0.026f, 0.047f, 0.170f);
        punto(p, 0.029f, 0.194f);
        punto(p, 0.033f, 0.212f);
        punto(p, 0.042f, 0.229f);
        punto(p, 0.050f, 0.239f);
        punto(p, 0.045f, 0.243f);
        punto(p, 0.030f, 0.248f);
        punto(p, 0.016f, 0.254f);
        punto(p, 0.008f, 0.258f);
        arco(p, 0.268f, 0.011f, -50f, 90f, 6);
        agregar(modelo, "cuerpo", torno(p), material);

        // Puntas de la corona
        Mesh perla = esfera(0.0095f);
        for (int i = 0; i < 8; i++) {
            float angulo = i * FastMath.TWO_PI / 8f;
            Geometry punta = agregar(modelo, "perla" + i, perla, material);
            punta.setLocalTranslation(0.047f * FastMath.cos(angulo), 0.244f, 0.047f * FastMath.sin(angulo));
        }
    }

    private void construirRey(Node modelo, Material material) {
        List<float[]> p = base(0.080f);
        punto(p, 0.043f, 0.060f);
        punto(p, 0.034f, 0.102f);
        punto(p, 0.029f, 0.145f);
        punto(p, 0.028f, 0.172f);
        collar(p, 0.028f, 0.050f, 0.180f);
        punto(p, 0.031f, 0.204f);
        punto(p, 0.035f, 0.222f);
        punto(p, 0.044f, 0.240f);
        punto(p, 0.049f, 0.250f);
        punto(p, 0.043f, 0.255f);
        punto(p, 0.026f, 0.261f);
        punto(p, 0.012f, 0.265f);
        punto(p, 0.009f, 0.270f);
        punto(p, 0.009f, 0.276f);
        agregar(modelo, "cuerpo", torno(p), material);

        // Cruz (en el plano que mira a los jugadores)
        Geometry vertical = agregar(modelo, "cruz_v", new Box(0.0065f, 0.024f, 0.0065f), material);
        vertical.setLocalTranslation(0f, 0.298f, 0f);
        Geometry horizontal = agregar(modelo, "cruz_h", new Box(0.018f, 0.0065f, 0.0065f), material);
        horizontal.setLocalTranslation(0f, 0.302f, 0f);
    }

    private void construirCaballo(Node modelo, Material material) {
        List<float[]> p = base(0.070f);
        punto(p, 0.047f, 0.044f);
        punto(p, 0.051f, 0.052f);
        punto(p, 0.050f, 0.060f);
        punto(p, 0.040f, 0.064f);
        agregar(modelo, "pedestal", torno(p), material);

        // Cuello y cabeza: secciones elípticas a lo largo de una curva que sube y gira hacia delante.
        // {x, y, ángulo de la curva en grados, semiancho en el plano, semigrosor lateral}
        float[][] secciones = {
            {-0.006f, 0.050f, 90f, 0.045f, 0.040f},
            {-0.011f, 0.084f, 96f, 0.041f, 0.034f},
            {-0.013f, 0.116f, 90f, 0.037f, 0.029f},
            {-0.009f, 0.146f, 76f, 0.034f, 0.026f},
            { 0.002f, 0.171f, 50f, 0.032f, 0.025f},
            { 0.019f, 0.187f, 10f, 0.030f, 0.024f},
            { 0.040f, 0.185f, -30f, 0.027f, 0.022f},
            { 0.058f, 0.171f, -45f, 0.022f, 0.019f},
            { 0.072f, 0.155f, -50f, 0.018f, 0.017f},
            { 0.081f, 0.145f, -50f, 0.014f, 0.014f},
        };
        MallaBuilder cabeza = new MallaBuilder();
        cabeza.tubo(interpolar(secciones, 4), 28);
        agregar(modelo, "cabeza", cabeza.construir(), material);

        // Orejas
        List<float[]> cono = new ArrayList<>();
        punto(cono, 0.0f, 0.0f);
        punto(cono, 0.0085f, 0.0f);
        punto(cono, 0.006f, 0.012f);
        punto(cono, 0.0f, 0.027f);
        Mesh oreja = new LatheMesh(aPerfil(cono), 12, true, false);
        for (int lado = -1; lado <= 1; lado += 2) {
            Geometry g = agregar(modelo, "oreja" + lado, oreja, material);
            g.setLocalTranslation(0.006f, 0.196f, lado * 0.013f);
            g.rotate(lado * 0.20f, 0f, 0.30f);
        }

        // Crin: cresta fina a lo largo de la parte trasera del cuello
        float[][] crin = {
            {-0.040f, 0.070f, 97f, 0.012f, 0.007f},
            {-0.046f, 0.105f, 92f, 0.013f, 0.008f},
            {-0.043f, 0.140f, 76f, 0.013f, 0.008f},
            {-0.031f, 0.170f, 55f, 0.012f, 0.007f},
            {-0.014f, 0.192f, 35f, 0.009f, 0.006f},
        };
        MallaBuilder crinMalla = new MallaBuilder();
        crinMalla.tubo(interpolar(crin, 3), 12);
        agregar(modelo, "crin", crinMalla.construir(), material);
    }

    // ------------------------------------------------------------------
    // Perfiles
    // ------------------------------------------------------------------

    /** Pie común a todas las piezas, de radio R, hasta el arranque del cuerpo. */
    private static List<float[]> base(float radio) {
        List<float[]> p = new ArrayList<>();
        punto(p, radio * 0.90f, 0.000f);
        punto(p, radio, 0.006f);
        punto(p, radio, 0.015f);
        punto(p, radio * 0.90f, 0.022f);
        punto(p, radio * 0.76f, 0.028f);
        punto(p, radio * 0.70f, 0.035f);
        return p;
    }

    /** Anillo saliente (collar) que separa el cuerpo de la cabeza. */
    private static void collar(List<float[]> p, float radioCuello, float radioCollar, float y) {
        punto(p, radioCuello + 0.004f, y);
        punto(p, radioCollar, y + 0.005f);
        punto(p, radioCollar, y + 0.010f);
        punto(p, radioCuello + 0.003f, y + 0.015f);
    }

    private static void punto(List<float[]> p, float radio, float y) {
        p.add(new float[]{radio, y});
    }

    /** Añade un arco de circunferencia (para cabezas esféricas) entre dos ángulos en grados. */
    private static void arco(List<float[]> p, float centroY, float radio, float desde, float hasta, int pasos) {
        for (int i = 0; i <= pasos; i++) {
            float a = FastMath.DEG_TO_RAD * (desde + (hasta - desde) * i / pasos);
            p.add(new float[]{Math.max(0f, radio * FastMath.cos(a)), centroY + radio * FastMath.sin(a)});
        }
    }

    private static Mesh esfera(float radio) {
        List<float[]> p = new ArrayList<>();
        arco(p, 0f, radio, -90f, 90f, 10);
        return new LatheMesh(aPerfil(p), 16, false, false);
    }

    /** Cuerpo de revolución con el perfil suavizado. */
    private static Mesh torno(List<float[]> puntos) {
        return new LatheMesh(aPerfil(suavizar(puntos, 4)), SEGMENTOS, true, true);
    }

    private static List<LatheMesh.ProfilePoint> aPerfil(List<float[]> puntos) {
        List<LatheMesh.ProfilePoint> perfil = new ArrayList<>(puntos.size());
        for (float[] punto : puntos) {
            perfil.add(new LatheMesh.ProfilePoint(Math.max(0f, punto[0]), punto[1]));
        }
        return perfil;
    }

    /** Spline de Catmull-Rom que pasa por todos los puntos de control. */
    private static List<float[]> suavizar(List<float[]> puntos, int subdivisiones) {
        float[][] datos = puntos.toArray(new float[0][]);
        List<float[]> resultado = new ArrayList<>();
        for (float[] fila : interpolar(datos, subdivisiones)) {
            resultado.add(fila);
        }
        return resultado;
    }

    private static float[][] interpolar(float[][] control, int subdivisiones) {
        int n = control.length;
        int columnas = control[0].length;
        List<float[]> salida = new ArrayList<>();
        for (int i = 0; i < n - 1; i++) {
            float[] p0 = control[Math.max(0, i - 1)];
            float[] p1 = control[i];
            float[] p2 = control[i + 1];
            float[] p3 = control[Math.min(n - 1, i + 2)];
            for (int s = 0; s < subdivisiones; s++) {
                float t = (float) s / subdivisiones;
                float[] fila = new float[columnas];
                for (int c = 0; c < columnas; c++) {
                    fila[c] = FastMath.interpolateCatmullRom(t, 0.5f, p0[c], p1[c], p2[c], p3[c]);
                }
                salida.add(fila);
            }
        }
        salida.add(control[n - 1].clone());
        return salida.toArray(new float[0][]);
    }

    private static Geometry agregar(Node modelo, String nombre, Mesh malla, Material material) {
        Geometry geometria = new Geometry(modelo.getName() + "_" + nombre, malla);
        geometria.setMaterial(material);
        geometria.setQueueBucket(RenderQueue.Bucket.Opaque);
        modelo.attachChild(geometria);
        return geometria;
    }

    // ------------------------------------------------------------------
    // Construcción de mallas a medida
    // ------------------------------------------------------------------

    private static final class MallaBuilder {
        private final List<Float> posiciones = new ArrayList<>();
        private final List<Float> normales = new ArrayList<>();
        private final List<Integer> indices = new ArrayList<>();

        int vertice(float x, float y, float z, float nx, float ny, float nz) {
            posiciones.add(x); posiciones.add(y); posiciones.add(z);
            float largo = FastMath.sqrt(nx * nx + ny * ny + nz * nz);
            if (largo < 1e-8f) { nx = 0; ny = 1; nz = 0; largo = 1; }
            normales.add(nx / largo); normales.add(ny / largo); normales.add(nz / largo);
            return posiciones.size() / 3 - 1;
        }

        void triangulo(int a, int b, int c) {
            indices.add(a); indices.add(b); indices.add(c);
        }

        /** Cara plana de cuatro vértices con una sola normal. */
        void cara(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normal) {
            int i0 = vertice(a.x, a.y, a.z, normal.x, normal.y, normal.z);
            int i1 = vertice(b.x, b.y, b.z, normal.x, normal.y, normal.z);
            int i2 = vertice(c.x, c.y, c.z, normal.x, normal.y, normal.z);
            int i3 = vertice(d.x, d.y, d.z, normal.x, normal.y, normal.z);
            triangulo(i0, i1, i2);
            triangulo(i0, i2, i3);
        }

        /** Sector de anillo (una almena): entre dos radios, dos alturas y dos ángulos. */
        void sector(float rInterior, float rExterior, float yBajo, float yAlto, float desde, float hasta, int pasos) {
            for (int i = 0; i < pasos; i++) {
                float a0 = desde + (hasta - desde) * i / pasos;
                float a1 = desde + (hasta - desde) * (i + 1) / pasos;
                float c0 = FastMath.cos(a0), s0 = FastMath.sin(a0), c1 = FastMath.cos(a1), s1 = FastMath.sin(a1);
                float cm = FastMath.cos((a0 + a1) / 2), sm = FastMath.sin((a0 + a1) / 2);
                Vector3f eb0 = new Vector3f(rExterior * c0, yBajo, rExterior * s0);
                Vector3f eb1 = new Vector3f(rExterior * c1, yBajo, rExterior * s1);
                Vector3f ea0 = new Vector3f(rExterior * c0, yAlto, rExterior * s0);
                Vector3f ea1 = new Vector3f(rExterior * c1, yAlto, rExterior * s1);
                Vector3f ib0 = new Vector3f(rInterior * c0, yBajo, rInterior * s0);
                Vector3f ib1 = new Vector3f(rInterior * c1, yBajo, rInterior * s1);
                Vector3f ia0 = new Vector3f(rInterior * c0, yAlto, rInterior * s0);
                Vector3f ia1 = new Vector3f(rInterior * c1, yAlto, rInterior * s1);
                cara(eb0, eb1, ea1, ea0, new Vector3f(cm, 0, sm));          // exterior
                cara(ib1, ib0, ia0, ia1, new Vector3f(-cm, 0, -sm));        // interior
                cara(ia0, ea0, ea1, ia1, Vector3f.UNIT_Y);                  // tapa
                if (i == 0) {
                    cara(ib0, eb0, ea0, ia0, new Vector3f(s0, 0, -c0));     // costado inicial
                }
                if (i == pasos - 1) {
                    cara(eb1, ib1, ia1, ea1, new Vector3f(-s1, 0, c1));     // costado final
                }
            }
        }

        /** Disco horizontal mirando hacia arriba. */
        void disco(float radio, float y, int pasos) {
            int centro = vertice(0, y, 0, 0, 1, 0);
            int anterior = -1, primero = -1;
            for (int i = 0; i < pasos; i++) {
                float a = FastMath.TWO_PI * i / pasos;
                int actual = vertice(radio * FastMath.cos(a), y, radio * FastMath.sin(a), 0, 1, 0);
                if (i == 0) primero = actual; else triangulo(centro, anterior, actual);
                anterior = actual;
            }
            triangulo(centro, anterior, primero);
        }

        /**
         * Tubo de sección elíptica a lo largo de una curva en el plano XY.
         * Cada sección: {x, y, ángulo de la tangente en grados, semiancho en el plano, semigrosor en Z}.
         */
        void tubo(float[][] secciones, int lados) {
            int inicio = posiciones.size() / 3;
            for (float[] s : secciones) {
                float angulo = FastMath.DEG_TO_RAD * s[2];
                float nx = -FastMath.sin(angulo), ny = FastMath.cos(angulo);
                for (int k = 0; k <= lados; k++) {
                    float t = FastMath.TWO_PI * k / lados;
                    float ct = FastMath.cos(t), st = FastMath.sin(t);
                    float x = s[0] + s[3] * ct * nx;
                    float y = s[1] + s[3] * ct * ny;
                    float z = s[4] * st;
                    // Normal de la elipse en su plano
                    float en = ct / s[3], ez = st / s[4];
                    vertice(x, y, z, en * nx, en * ny, ez);
                }
            }
            int anillo = lados + 1;
            for (int i = 0; i < secciones.length - 1; i++) {
                for (int k = 0; k < lados; k++) {
                    int a = inicio + i * anillo + k;
                    int b = a + 1;
                    int c = a + anillo + 1;
                    int d = a + anillo;
                    triangulo(a, b, c);
                    triangulo(a, c, d);
                }
            }
            // Tapa redondeada en el extremo final (el hocico)
            float[] fin = secciones[secciones.length - 1];
            float angulo = FastMath.DEG_TO_RAD * fin[2];
            float tx = FastMath.cos(angulo), ty = FastMath.sin(angulo);
            int centro = vertice(fin[0] + tx * fin[3] * 0.35f, fin[1] + ty * fin[3] * 0.35f, 0, tx, ty, 0);
            int base = inicio + (secciones.length - 1) * anillo;
            for (int k = 0; k < lados; k++) {
                triangulo(centro, base + k, base + k + 1);
            }
        }

        Mesh construir() {
            float[] pos = new float[posiciones.size()];
            float[] nor = new float[normales.size()];
            for (int i = 0; i < pos.length; i++) { pos[i] = posiciones.get(i); nor[i] = normales.get(i); }
            int[] idx = new int[indices.size()];
            for (int i = 0; i < idx.length; i++) idx[i] = indices.get(i);
            Mesh malla = new Mesh();
            malla.setBuffer(VertexBuffer.Type.Position, 3, BufferUtils.createFloatBuffer(pos));
            malla.setBuffer(VertexBuffer.Type.Normal, 3, BufferUtils.createFloatBuffer(nor));
            malla.setBuffer(VertexBuffer.Type.Index, 3, BufferUtils.createIntBuffer(idx));
            malla.updateBound();
            malla.setStatic();
            return malla;
        }
    }
}
