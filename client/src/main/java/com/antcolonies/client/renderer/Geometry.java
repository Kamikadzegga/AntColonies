package com.antcolonies.client.renderer;

import java.util.Arrays;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Quads and boxes for custom geometry, in pixels (1/16 block), with texture coordinates in texels of a square texture.
 * A hot path (thousands of quads a frame): it makes no objects per vertex or box.
 */
public final class Geometry {
    private PoseStack.@Nullable Pose pose;
    private @Nullable VertexConsumer buffer;
    private float textureSize;
    public int light;
    private final Vector3f scratch = new Vector3f();
    private float nx;
    private float ny;
    private float nz;
    /** Set when this Geometry keeps its quads instead of drawing them; the normal as given, before the pose turns it. */
    private final @Nullable Recording recording;
    private float rawX;
    private float rawY;
    private float rawZ;
    /** The pose only moves (JOML's own test): a point is then placed by adding the move, as JOML itself does. */
    private boolean moveOnly;
    private float moveX;
    private float moveY;
    private float moveZ;

    /** The one Geometry the drawing callbacks share (render thread only: they run one at a time and keep nothing). */
    private static final Geometry DRAWING = new Geometry();

    private Geometry() {
        this.recording = null;
    }

    public Geometry(PoseStack.Pose pose, VertexConsumer buffer, float textureSize, int light) {
        this.recording = null;
        begin(pose, buffer, textureSize, light);
    }

    /** A Geometry that keeps what it is given in {@code recording}, to be drawn with {@link #replay} (any number of frames). */
    public Geometry(Recording recording, float textureSize) {
        this.textureSize = textureSize;
        this.recording = recording;
    }

    /** The shared Geometry, set to draw into {@code buffer} with this pose and light (for submitCustomGeometry callbacks). */
    public static Geometry drawing(PoseStack.Pose pose, VertexConsumer buffer, float textureSize, int light) {
        DRAWING.begin(pose, buffer, textureSize, light);
        return DRAWING;
    }

    private void begin(PoseStack.Pose pose, VertexConsumer buffer, float textureSize, int light) {
        this.pose = pose;
        this.buffer = buffer;
        this.textureSize = textureSize;
        this.light = light;
        Matrix4f matrix = pose.pose();
        moveOnly = (matrix.properties() & Matrix4fc.PROPERTY_TRANSLATION) != 0;
        moveX = matrix.m30();
        moveY = matrix.m31();
        moveZ = matrix.m32();
    }

    private void normal(float x, float y, float z) {
        rawX = x;
        rawY = y;
        rawZ = z;
        if (pose != null) {
            pose.normal().transform(scratch.set(x, y, z)).normalize();
            nx = scratch.x;
            ny = scratch.y;
            nz = scratch.z;
        }
    }

    /** One vertex at a point in pixels, with normalized texture coordinates and the current normal. */
    private void vertex(float x, float y, float z, int color, float u, float v) {
        if (recording != null) {
            recording.add(x / 16, y / 16, z / 16, color, u, v, rawX, rawY, rawZ);
            return;
        }
        put(x / 16, y / 16, z / 16, color, u, v);
    }

    /** A vertex at a point already in blocks. */
    private void put(float x, float y, float z, int color, float u, float v) {
        if (moveOnly) {
            addVertex(x + moveX, y + moveY, z + moveZ, color, u, v);
            return;
        }
        pose.pose().transformPosition(x, y, z, scratch);
        addVertex(scratch.x, scratch.y, scratch.z, color, u, v);
    }

    private void addVertex(float x, float y, float z, int color, float u, float v) {
        buffer.vertex(x, y, z, ((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F,
                (color >>> 24) / 255.0F, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
    }

    /** Draws the quads of a recording with this Geometry's pose and light: the same vertices, in the same order. */
    public void replay(Recording recorded) {
        float[] d = recorded.data;
        int[] colors = recorded.colors;
        for (int k = 0; k < recorded.count; k++) {
            int i = k * Recording.STRIDE;
            if (k == 0 || d[i + 5] != rawX || d[i + 6] != rawY || d[i + 7] != rawZ) {
                normal(d[i + 5], d[i + 6], d[i + 7]);
            }
            put(d[i], d[i + 1], d[i + 2], colors[k], d[i + 3], d[i + 4]);
        }
    }

    /** Vertices kept to be drawn again: position (blocks), texture coordinates and the normal, and each one's color. */
    public static final class Recording {
        static final int STRIDE = 8;
        private float[] data = new float[STRIDE * 64];
        private int[] colors = new int[64];
        private int count;

        void add(float x, float y, float z, int color, float u, float v, float nx, float ny, float nz) {
            if (count == colors.length) {
                data = Arrays.copyOf(data, data.length * 2);
                colors = Arrays.copyOf(colors, colors.length * 2);
            }
            int i = count * STRIDE;
            data[i] = x;
            data[i + 1] = y;
            data[i + 2] = z;
            data[i + 3] = u;
            data[i + 4] = v;
            data[i + 5] = nx;
            data[i + 6] = ny;
            data[i + 7] = nz;
            colors[count++] = color;
        }

        public void clear() {
            count = 0;
        }

        /** Vertices kept. */
        public int size() {
            return count;
        }

        /** Whether both keep the same vertices in the same order. */
        public boolean sameAs(Recording other) {
            return count == other.count && Arrays.equals(data, 0, count * STRIDE, other.data, 0, count * STRIDE)
                    && Arrays.equals(colors, 0, count, other.colors, 0, count);
        }
    }
    /** A quad through four corners (counter-clockwise seen from the side it faces), textured with a texel rectangle. */
    public void quad(float[] a, float[] b, float[] c, float[] d, int color, float u0, float v0, float u1, float v1, float nx, float ny, float nz) {
        quad(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2], color, u0, v0, u1, v1, nx, ny, nz);
    }

    private void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
            int color, float u0, float v0, float u1, float v1, float nx, float ny, float nz) {
        normal(nx, ny, nz);
        float s = textureSize;
        vertex(ax, ay, az, color, u0 / s, v1 / s);
        vertex(bx, by, bz, color, u1 / s, v1 / s);
        vertex(cx, cy, cz, color, u1 / s, v0 / s);
        vertex(dx, dy, dz, color, u0 / s, v0 / s);
    }

    /** A quad with a normalized texture coordinate per corner, wound to face along {@code n} without mirroring the sprite. */
    public void quadUv(float[][] p, float[][] uv, int color, float[] n) {
        float abx = p[1][0] - p[0][0];
        float aby = p[1][1] - p[0][1];
        float abz = p[1][2] - p[0][2];
        float acx = p[2][0] - p[0][0];
        float acy = p[2][1] - p[0][1];
        float acz = p[2][2] - p[0][2];
        float cross = (aby * acz - abz * acy) * n[0] + (abz * acx - abx * acz) * n[1] + (abx * acy - aby * acx) * n[2];
        normal(n[0], n[1], n[2]);
        for (int k = 0; k < 4; k++) {
            int i = cross >= 0 ? k : 3 - k;
            vertex(p[i][0], p[i][1], p[i][2], color, uv[i][0], uv[i][1]);
        }
    }

    public void box(float x0, float y0, float z0, float x1, float y1, float z1, int color, float u0, float v0, float u1, float v1) {
        // Down and up.
        quad(x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, shade(color, 0.5F), u0, v0, u1, v1, 0, -1, 0);
        quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, color, u0, v0, u1, v1, 0, 1, 0);
        // North and south.
        int northSouth = shade(color, 0.8F);
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, northSouth, u0, v0, u1, v1, 0, 0, -1);
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, northSouth, u0, v0, u1, v1, 0, 0, 1);
        // West and east.
        int westEast = shade(color, 0.6F);
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, westEast, u0, v0, u1, v1, -1, 0, 0);
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, westEast, u0, v0, u1, v1, 1, 0, 0);
    }

    /** The newer game's Mth.rotLerpRad: from one angle toward another by the short way round, in radians. */
    public static float rotLerpRad(float a, float from, float to) {
        float diff = to - from;
        while (diff < (float) -Math.PI) {
            diff += (float) (Math.PI * 2);
        }
        while (diff >= (float) Math.PI) {
            diff -= (float) (Math.PI * 2);
        }
        return from + a * diff;
    }

    public static int shade(int color, float factor) {
        int a = color >>> 24;
        int r = Math.min(255, (int) (((color >> 16) & 0xFF) * factor));
        int g = Math.min(255, (int) (((color >> 8) & 0xFF) * factor));
        int b = Math.min(255, (int) ((color & 0xFF) * factor));
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** A species color lifted toward white until it reads against the tunnels' dark soil; light colors are left alone. */
    static int visibleOnDark(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int gr = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        float luma = 0.299F * r + 0.587F * gr + 0.114F * b;
        float min = 105;
        if (luma >= min) {
            return rgb & 0xFFFFFF;
        }
        // Scale first (keeps the hue: navy becomes a clear blue, not grey), then blend toward white for what is left.
        float scale = Math.min(2.6F, min / Math.max(luma, 1));
        r = Math.min(255, (int) (r * scale));
        gr = Math.min(255, (int) (gr * scale));
        b = Math.min(255, (int) (b * scale));
        luma = 0.299F * r + 0.587F * gr + 0.114F * b;
        float t = Math.max(0, (min - luma) / (255 - luma));
        r = (int) (r + (255 - r) * t);
        gr = (int) (gr + (255 - gr) * t);
        b = (int) (b + (255 - b) * t);
        return r << 16 | gr << 8 | b;
    }
}
