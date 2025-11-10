package com.mycompany.ajedrez_ia;

import com.jme3.math.Vector2f;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;

/**
 * ExtrudeMesh: extrudes a convex 2D polygon (XY plane, CCW) along Z to create a 3D prism.
 * - outline: convex polygon vertices in CCW order.
 * - thickness: total thickness along +Z/-Z (centered at Z=0).
 */
public class ExtrudeMesh extends Mesh {
    public ExtrudeMesh(List<Vector2f> outline, float thickness) {
        if (outline == null || outline.size() < 3) {
            throw new IllegalArgumentException("Outline must have at least 3 points");
        }
        int n = outline.size();
        float half = thickness * 0.5f;

        // Vertices: front face (z=+half) + back face (z=-half)
        int verts = n * 2;
        FloatBuffer pos = BufferUtils.createFloatBuffer(verts * 3);
        FloatBuffer nor = BufferUtils.createFloatBuffer(verts * 3);
        FloatBuffer tex = BufferUtils.createFloatBuffer(verts * 2);

        // Front face (z=+half)
        for (int i = 0; i < n; i++) {
            Vector2f p = outline.get(i);
            pos.put(p.x).put(p.y).put(half);
            nor.put(0).put(0).put(1); // +Z
            tex.put(p.x).put(p.y);
        }
        // Back face (z=-half)
        for (int i = 0; i < n; i++) {
            Vector2f p = outline.get(i);
            pos.put(p.x).put(p.y).put(-half);
            nor.put(0).put(0).put(-1); // -Z
            tex.put(p.x).put(p.y);
        }

        // Indices: face fans + side quads
        // Faces: fan from vertex 0 (front) and vertex n (back)
        int faceTris = (n - 2) * 2; // front + back
        int sideTris = n * 2;       // two tris per edge
        IntBuffer idx = BufferUtils.createIntBuffer((faceTris + sideTris) * 3);

        // Front face (CCW): (0, i, i+1)
        for (int i = 1; i < n - 1; i++) {
            idx.put(0).put(i).put(i + 1);
        }
        // Back face (CW to keep outward normal -Z): (n, n+i+1, n+i)
        int base = n;
        for (int i = 1; i < n - 1; i++) {
            idx.put(base).put(base + i + 1).put(base + i);
        }

        // Sides: connect edge (i -> next)
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            int f0 = i;       // front i
            int f1 = next;    // front next
            int b0 = base + i;    // back i
            int b1 = base + next; // back next
            // Two triangles: f0,f1,b1 and f0,b1,b0 to ensure outward normals
            idx.put(f0).put(f1).put(b1);
            idx.put(f0).put(b1).put(b0);
        }

        setBuffer(VertexBuffer.Type.Position, 3, pos.flip());
        setBuffer(VertexBuffer.Type.Normal, 3, nor.flip());
        setBuffer(VertexBuffer.Type.TexCoord, 2, tex.flip());
        setBuffer(VertexBuffer.Type.Index, 3, idx.flip());
        updateBound();
        setStatic();
    }
}
