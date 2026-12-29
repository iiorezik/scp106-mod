package ru.scp106.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Модель из FBX: вершины, веса костей и кадры анимаций (20 кадров в секунду). */
public final class Mesh {
    public static final int IDLE = 0;
    public static final int RISE = 1;
    public static final int WALK = 2;
    public static final int SINK = 3;

    public final int vertexCount;
    public final float[] data;      // x y z nx ny nz u v
    public final int[] bones;       // по 4 на вершину
    public final float[] weights;   // по 4 на вершину
    public final int[] triangles;
    public final float[][][] anims = new float[4][][]; // [анимация][кадр][кости * 12]

    private static Mesh instance;

    public static Mesh get() {
        if (instance == null) {
            try (InputStream in = Mesh.class.getResourceAsStream("/assets/scp106/mesh/scp106.bin")) {
                instance = new Mesh(new DataInputStream(new java.io.BufferedInputStream(in)));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot load SCP-106 model", e);
            }
        }
        return instance;
    }

    private Mesh(DataInputStream in) throws IOException {
        if (in.readInt() != 0x53435031) {
            throw new IOException("bad model file");
        }
        vertexCount = in.readInt();
        int triangleCount = in.readInt();
        int boneCount = in.readInt();
        data = new float[vertexCount * 8];
        bones = new int[vertexCount * 4];
        weights = new float[vertexCount * 4];
        for (int v = 0; v < vertexCount; v++) {
            for (int i = 0; i < 8; i++) {
                data[v * 8 + i] = in.readFloat();
            }
            for (int i = 0; i < 4; i++) {
                bones[v * 4 + i] = in.readUnsignedByte();
            }
            for (int i = 0; i < 4; i++) {
                weights[v * 4 + i] = in.readFloat();
            }
        }
        triangles = new int[triangleCount * 3];
        for (int i = 0; i < triangles.length; i++) {
            triangles[i] = in.readInt();
        }
        for (int a = 0; a < 4; a++) {
            int frames = in.readInt();
            anims[a] = new float[frames][boneCount * 12];
            for (float[] frame : anims[a]) {
                for (int i = 0; i < frame.length; i++) {
                    frame[i] = in.readFloat();
                }
            }
        }
    }

    /** Скиннинг: записывает позиции и нормали позы в out (по 6 float на вершину). */
    public void pose(int anim, float frame, float[] out) {
        float[][] frames = anims[anim];
        int a = Math.max(0, Math.min(frames.length - 1, (int) frame));
        int b = Math.min(frames.length - 1, a + 1);
        float t = Math.max(0.0F, Math.min(1.0F, frame - a));
        float[] fa = frames[a];
        float[] fb = frames[b];
        float[] m = new float[12];
        for (int v = 0; v < vertexCount; v++) {
            java.util.Arrays.fill(m, 0.0F);
            for (int i = 0; i < 4; i++) {
                float w = weights[v * 4 + i];
                if (w <= 0.0F) {
                    continue;
                }
                int offset = bones[v * 4 + i] * 12;
                for (int k = 0; k < 12; k++) {
                    m[k] += w * (fa[offset + k] + (fb[offset + k] - fa[offset + k]) * t);
                }
            }
            int d = v * 8;
            float x = data[d], y = data[d + 1], z = data[d + 2];
            float nx = data[d + 3], ny = data[d + 4], nz = data[d + 5];
            int o = v * 6;
            out[o] = m[0] * x + m[1] * y + m[2] * z + m[3];
            out[o + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
            out[o + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
            float px = m[0] * nx + m[1] * ny + m[2] * nz;
            float py = m[4] * nx + m[5] * ny + m[6] * nz;
            float pz = m[8] * nx + m[9] * ny + m[10] * nz;
            float len = (float) Math.sqrt(px * px + py * py + pz * pz);
            out[o + 3] = px / len;
            out[o + 4] = py / len;
            out[o + 5] = pz / len;
        }
    }
}
