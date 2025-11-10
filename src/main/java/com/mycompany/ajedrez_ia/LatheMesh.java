package com.mycompany.ajedrez_ia;

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * LatheMesh genera una malla de revolución a partir de un perfil 2D (radio, altura-y).
 * - El eje de revolución es el eje Y.
 * - El perfil debe estar ordenado de abajo (y mínima) a arriba (y máxima).
 * - Permite cerrar tapas si el radio inicial/final es mayor que 0.
 */
public class LatheMesh extends Mesh {
    public static class ProfilePoint {
        public final float r;  // radio
        public final float y;  // altura
        public ProfilePoint(float r, float y) { this.r = r; this.y = y; }
        public Vector2f toVec2() { return new Vector2f(r, y); }
    }

    public LatheMesh(List<ProfilePoint> profile, int radialSegments, boolean closeBottom, boolean closeTop) {
        if (profile == null || profile.size() < 2) {
            throw new IllegalArgumentException("Profile must have at least 2 points");
        }
        radialSegments = Math.max(3, radialSegments);

        int rings = profile.size();
    int verts = (radialSegments + 1) * rings; // repetimos primer segmento para cierre

        FloatBuffer pos = BufferUtils.createFloatBuffer(verts * 3);
        FloatBuffer nor = BufferUtils.createFloatBuffer(verts * 3);
        FloatBuffer tex = BufferUtils.createFloatBuffer(verts * 2);

        // Precalcular normales 2D del perfil (hacia fuera)
        List<Vector2f> normals2D = new ArrayList<>(rings);
        for (int i = 0; i < rings; i++) {
            ProfilePoint pPrev = profile.get(Math.max(0, i - 1));
            ProfilePoint pNext = profile.get(Math.min(rings - 1, i + 1));
            float dr = pNext.r - pPrev.r;
            float dy = pNext.y - pPrev.y;
            Vector2f n2 = new Vector2f(dy, -dr); // perpendicular al segmento
            if (n2.lengthSquared() == 0) n2.set(0, 1);
            n2.normalizeLocal();
            normals2D.add(n2);
        }

        float totalHeight = profile.get(rings - 1).y - profile.get(0).y;
        if (Math.abs(totalHeight) < 1e-6f) totalHeight = 1f;

        for (int i = 0; i <= radialSegments; i++) {
            float u = (float) i / radialSegments;
            float ang = u * FastMath.TWO_PI;
            float ca = FastMath.cos(ang);
            float sa = FastMath.sin(ang);
            for (int j = 0; j < rings; j++) {
                ProfilePoint p = profile.get(j);
                // posición
                float x = p.r * ca;
                float y = p.y;
                float z = p.r * sa;
                pos.put(x).put(y).put(z);
                // normal 3D desde normal 2D
                Vector2f n2 = normals2D.get(j);
                float nx = n2.x * ca; // componente radial
                float ny = n2.y;      // componente vertical
                float nz = n2.x * sa;
                Vector3f n3 = new Vector3f(nx, ny, nz).normalizeLocal();
                nor.put(n3.x).put(n3.y).put(n3.z);
                // texcoords
                float v = (p.y - profile.get(0).y) / totalHeight;
                tex.put(u).put(v);
            }
        }

        // Índices para triángulos entre anillos
        int quadsPerRing = radialSegments * (rings - 1);
        int tris = quadsPerRing * 2;
        // Además tapas opcionales (cada una: radialSegments triángulos)
        int capTris = 0;
        boolean capBottom = closeBottom && profile.get(0).r > 1e-6f;
        boolean capTop = closeTop && profile.get(rings - 1).r > 1e-6f;
        if (capBottom) capTris += radialSegments;
        if (capTop) capTris += radialSegments;

        // If caps requested, we need two extra centers (bottom/top)
        int extraVerts = (capBottom ? 1 : 0) + (capTop ? 1 : 0);
        FloatBuffer capPos = extraVerts > 0 ? BufferUtils.createFloatBuffer(extraVerts * 3) : null;
        FloatBuffer capNor = extraVerts > 0 ? BufferUtils.createFloatBuffer(extraVerts * 3) : null;
        FloatBuffer capTex = extraVerts > 0 ? BufferUtils.createFloatBuffer(extraVerts * 2) : null;
        int bottomCenterIndex = -1;
        int topCenterIndex = -1;
        if (capBottom) {
            bottomCenterIndex = verts; // next index after side verts
            Vector3f bc = new Vector3f(0, profile.get(0).y, 0);
            capPos.put(bc.x).put(bc.y).put(bc.z);
            capNor.put(0).put(-1).put(0); // pointing down
            capTex.put(0.5f).put(0.5f);
        }
        if (capTop) {
            topCenterIndex = verts + (capBottom ? 1 : 0);
            Vector3f tc = new Vector3f(0, profile.get(rings - 1).y, 0);
            capPos.put(tc.x).put(tc.y).put(tc.z);
            capNor.put(0).put(1).put(0); // pointing up
            capTex.put(0.5f).put(0.5f);
        }

        IntBuffer idx = BufferUtils.createIntBuffer((tris + capTris) * 3);

        for (int i = 0; i < radialSegments; i++) {
            int next = i + 1;
            for (int j = 0; j < rings - 1; j++) {
                int a = i * rings + j;
                int b = next * rings + j;
                int c = next * rings + (j + 1);
                int d = i * rings + (j + 1);
                // triángulo a-b-c
                idx.put(a).put(b).put(c);
                // triángulo a-c-d
                idx.put(a).put(c).put(d);
            }
        }

        // Tapas (abajo/arriba) con triángulos en abanico desde el centro
        if (capBottom) {
            int ring = 0; // primer ring
            for (int i = 0; i < radialSegments; i++) {
                int a = i * rings + ring;
                int b = (i + 1) * rings + ring;
                // Cara apuntando hacia -Y: center, b, a (CW mirando desde abajo)
                idx.put(bottomCenterIndex).put(b).put(a);
            }
        }
        if (capTop) {
            int ring = rings - 1; // último ring
            for (int i = 0; i < radialSegments; i++) {
                int a = i * rings + ring;
                int b = (i + 1) * rings + ring;
                // Cara apuntando hacia +Y: center, a, b (CCW mirando desde arriba)
                idx.put(topCenterIndex).put(a).put(b);
            }
        }

        // Merge base and caps buffers if any
        FloatBuffer finalPos;
        FloatBuffer finalNor;
        FloatBuffer finalTex;
        if (extraVerts > 0) {
            // concatenate
            finalPos = BufferUtils.createFloatBuffer(pos.capacity() + capPos.capacity());
            pos.flip(); capPos.flip();
            finalPos.put(pos).put(capPos);
            finalNor = BufferUtils.createFloatBuffer(nor.capacity() + capNor.capacity());
            nor.flip(); capNor.flip();
            finalNor.put(nor).put(capNor);
            finalTex = BufferUtils.createFloatBuffer(tex.capacity() + capTex.capacity());
            tex.flip(); capTex.flip();
            finalTex.put(tex).put(capTex);
            finalPos.flip(); finalNor.flip(); finalTex.flip();
        } else {
            pos.flip(); nor.flip(); tex.flip();
            finalPos = pos; finalNor = nor; finalTex = tex;
        }

        setBuffer(VertexBuffer.Type.Position, 3, finalPos);
        setBuffer(VertexBuffer.Type.Normal, 3, finalNor);
        setBuffer(VertexBuffer.Type.TexCoord, 2, finalTex);
        setBuffer(VertexBuffer.Type.Index, 3, idx.flip());
        updateBound();
        setStatic();
    }
}
