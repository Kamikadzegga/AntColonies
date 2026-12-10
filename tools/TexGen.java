import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import javax.imageio.ImageIO;
import javax.tools.ToolProvider;

/**
 * Paints every texture of Ant Colonies in code; original art, no third-party textures.
 * Run from the project root with JDK 25: {@code java tools/TexGen.java}.
 */
public class TexGen {
    static final Path TEX = Path.of("common/src/generated/resources/assets/antcolonies/textures");
    static int written;

    // --- Canvas ---

    static final class Img {
        final BufferedImage image;
        final int w;
        final int h;

        Img(int w, int h) {
            this.w = w;
            this.h = h;
            image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        }

        void set(int x, int y, int argb) {
            if (x >= 0 && y >= 0 && x < w && y < h) {
                image.setRGB(x, y, argb);
            }
        }

        int get(int x, int y) {
            return x >= 0 && y >= 0 && x < w && y < h ? image.getRGB(x, y) : 0;
        }

        /** Draws rows of small scales over an icon's plain chitin (its base and light pixels). */
        Img scaled() {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int color = get(x, y);
                    if (color == CH_BASE || color == CH_LIGHT) {
                        int dx = Math.floorMod(x + (y / 2 % 2) * 2, 4);
                        boolean edge = dx == 0 || dx == 3;
                        set(x, y, y % 2 == 0 ? (edge ? CH_BASE : CH_LIGHT) : (edge ? CH_DARK : CH_BASE));
                    }
                }
            }
            return this;
        }

        void fill(int x0, int y0, int x1, int y1, int argb) {
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    set(x, y, argb);
                }
            }
        }

        /** Blends a color over a pixel (alpha of the color). */
        void blend(int x, int y, int argb) {
            int base = get(x, y);
            float a = (argb >>> 24) / 255.0F;
            int ba = base >>> 24;
            int r = (int) (((argb >> 16) & 0xFF) * a + ((base >> 16) & 0xFF) * (1 - a));
            int g = (int) (((argb >> 8) & 0xFF) * a + ((base >> 8) & 0xFF) * (1 - a));
            int b = (int) ((argb & 0xFF) * a + (base & 0xFF) * (1 - a));
            int outA = Math.max(ba, argb >>> 24);
            set(x, y, outA << 24 | r << 16 | g << 8 | b);
        }

        void save(String path) {
            try {
                Path file = TEX.resolve(path + ".png");
                Files.createDirectories(file.getParent());
                ImageIO.write(image, "png", file.toFile());
                written++;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    static int rgb(int r, int g, int b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int argb(int a, int r, int g, int b) {
        return clamp(a) << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static int shade(int color, double f) {
        return (color & 0xFF000000) | clamp((int) (((color >> 16) & 0xFF) * f)) << 16 | clamp((int) (((color >> 8) & 0xFF) * f)) << 8
                | clamp((int) ((color & 0xFF) * f));
    }

    static int gray(int v) {
        return rgb(v, v, v);
    }

    static int hex(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** Fills with a color and per-pixel noise of +-amount. */
    static void noise(Img img, int x0, int y0, int x1, int y1, int color, int amount, Random random) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                double f = 1 + (random.nextDouble() * 2 - 1) * amount / 100.0;
                img.set(x, y, shade(color, f));
            }
        }
    }

    static void border(Img img, int x0, int y0, int x1, int y1, int color) {
        for (int x = x0; x < x1; x++) {
            img.set(x, y0, color);
            img.set(x, y1 - 1, color);
        }
        for (int y = y0; y < y1; y++) {
            img.set(x0, y, color);
            img.set(x1 - 1, y, color);
        }
    }

    static void disc(Img img, double cx, double cy, double r, int color) {
        for (int y = (int) (cy - r - 1); y <= cy + r + 1; y++) {
            for (int x = (int) (cx - r - 1); x <= cx + r + 1; x++) {
                if ((x + 0.5 - cx) * (x + 0.5 - cx) + (y + 0.5 - cy) * (y + 0.5 - cy) <= r * r) {
                    img.set(x, y, color);
                }
            }
        }
    }

    static void line(Img img, int x0, int y0, int x1, int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : i / (double) steps;
            img.set((int) Math.round(x0 + (x1 - x0) * t), (int) Math.round(y0 + (y1 - y0) * t), color);
        }
    }

    /** A 1-px dark outline around every opaque pixel of an item sprite. */
    static void outline(Img img, int color) {
        boolean[][] solid = new boolean[img.w][img.h];
        for (int y = 0; y < img.h; y++) {
            for (int x = 0; x < img.w; x++) {
                solid[x][y] = (img.get(x, y) >>> 24) > 0;
            }
        }
        for (int y = 0; y < img.h; y++) {
            for (int x = 0; x < img.w; x++) {
                if (!solid[x][y] && (x > 0 && solid[x - 1][y] || x + 1 < img.w && solid[x + 1][y]
                        || y > 0 && solid[x][y - 1] || y + 1 < img.h && solid[x][y + 1])) {
                    img.set(x, y, color);
                }
            }
        }
    }

    // --- Ant skins ---

    /** One box of the ant model: its texture corner and size (units = texels). */
    record Box(String part, double u, double v, double w, double h, double d) {}

    record Shape(double thoraxW, double thoraxH, double thoraxL, double headW, double headH, double headL, double gasterW, double gasterH,
                 double gasterL, double mandibleL, double femur, double tibia, double legThickness) {}

    static Shape shape(String caste) {
        return switch (caste) {
            case "worker" -> new Shape(3.4, 3.8, 7.5, 5.2, 4.8, 5.4, 6, 5.6, 8.5, 2.6, 6, 7, 1.0);
            case "soldier" -> new Shape(4.2, 4.2, 8, 8, 6.4, 7.2, 6.4, 5.8, 8, 5, 6.5, 7.5, 1.3);
            default -> new Shape(5.2, 5.2, 10, 6, 5.4, 6, 8, 7.4, 13, 3, 7, 8, 1.2);
        };
    }

    /** The same layout as AntModel.create. */
    static Box[] boxes(String caste) {
        Shape s = shape(caste);
        double t = s.legThickness();
        return new Box[] {
                new Box("thorax", 0, 0, s.thoraxW(), s.thoraxH(), s.thoraxL()),
                new Box("petiole", 76, 0, 2, 2.5, 2.5),
                new Box("hump", 76, 6, s.thoraxW() - 1, 1.2, 3),
                new Box("head", 40, 0, s.headW(), s.headH(), s.headL()),
                new Box("mandible", 96, 0, 1.5, 1.2, s.mandibleL()),
                new Box("antenna", 112, 0, 1, 1, 5),
                new Box("antenna", 112, 7, 0.9, 0.9, 5.5),
                new Box("club", 96, 8, 1.3, 1.3, 1.6),
                new Box("leg", 72, 20, s.femur(), t, t),
                new Box("leg", 72, 24, s.tibia(), t * 0.8, t * 0.8),
                new Box("gaster", 0, 20, s.gasterW(), s.gasterH(), s.gasterL()),
                new Box("tip", 52, 20, s.gasterW() - 2.4, s.gasterH() - 2.4, 1.5),
                new Box("tip", 52, 28, s.gasterW() - 2.4, s.gasterH() - 2.4, 1.2),
                new Box("gaster", 64, 36, s.gasterW() + 0.8, s.gasterH() + 0.8, s.gasterL() - 2),
        };
    }

    /** The six faces of a box in the texture, by name: x0, y0, x1, y1 (texel bounds, rounded out). */
    static int[][] faces(Box b) {
        double u = b.u(), v = b.v(), w = b.w(), h = b.h(), d = b.d();
        double[][] f = {
                {u + d, v, u + d + w, v + d},             // up (top)
                {u + d + w, v, u + d + 2 * w, v + d},     // down
                {u, v + d, u + d, v + d + h},             // west
                {u + d, v + d, u + d + w, v + d + h},     // north (front)
                {u + d + w, v + d, u + 2 * d + w, v + d + h}, // east
                {u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h}, // south (back)
        };
        int[][] out = new int[6][];
        for (int i = 0; i < 6; i++) {
            out[i] = new int[] {(int) Math.floor(f[i][0]), (int) Math.floor(f[i][1]), (int) Math.ceil(f[i][2]), (int) Math.ceil(f[i][3])};
        }
        return out;
    }

    static void antSkins() {
        for (String caste : new String[] {"worker", "soldier", "queen"}) {
            Random random = new Random(caste.hashCode());
            Img img = new Img(128, 64);
            for (Box box : boxes(caste)) {
                int[][] faces = faces(box);
                for (int f = 0; f < 6; f++) {
                    int[] r = faces[f];
                    // Light grey, tinted in game; tops lighter, bottoms darker.
                    int base = gray(f == 0 ? 238 : f == 1 ? 168 : 214);
                    if (box.part().equals("mandible") || box.part().equals("club")) {
                        base = shade(base, 0.72);
                    }
                    if (box.part().equals("leg")) {
                        base = shade(base, 0.85);
                    }
                    noise(img, r[0], r[1], r[2], r[3], base, 6, random);
                    // Darker rims make each segment read as a plate.
                    for (int x = r[0]; x < r[2]; x++) {
                        img.set(x, r[3] - 1, shade(img.get(x, r[3] - 1), 0.8));
                    }
                    for (int y = r[1]; y < r[3]; y++) {
                        img.set(r[0], y, shade(img.get(r[0], y), 0.88));
                    }
                    if (box.part().equals("gaster") && f >= 2) {
                        // The overlapping tergites of the gaster: bands across.
                        int span = r[2] - r[0];
                        for (int x = r[0]; x < r[2]; x++) {
                            int along = f == 3 || f == 5 ? 0 : (x - r[0]);
                            if (f != 3 && f != 5 && along % 3 == 2) {
                                for (int y = r[1]; y < r[3]; y++) {
                                    img.set(x, y, shade(img.get(x, y), 0.78));
                                }
                            }
                        }
                        if (span > 0) {
                            // A glossy highlight along the top of the sides.
                            for (int x = r[0]; x < r[2]; x++) {
                                img.set(x, r[1], shade(img.get(x, r[1]), 1.12));
                            }
                        }
                    }
                    if (box.part().equals("gaster") && f == 0) {
                        for (int y = r[1]; y < r[3]; y++) {
                            if ((y - r[1]) % 3 == 2) {
                                for (int x = r[0]; x < r[2]; x++) {
                                    img.set(x, y, shade(img.get(x, y), 0.82));
                                }
                            }
                        }
                    }
                    if (box.part().equals("thorax") && (f == 2 || f == 4)) {
                        // The thorax's segments: two lines across its sides.
                        int span = r[2] - r[0];
                        for (int k = 1; k <= 2; k++) {
                            int x = r[0] + span * k / 3;
                            for (int y = r[1]; y < r[3]; y++) {
                                img.set(x, y, shade(img.get(x, y), 0.8));
                            }
                        }
                    }
                    if (box.part().equals("leg") && (f >= 2)) {
                        img.set(r[0], r[1], shade(img.get(r[0], r[1]), 0.6));
                        img.set(r[2] - 1, r[1], shade(img.get(r[2] - 1, r[1]), 0.6));
                    }
                }
                if (box.part().equals("head")) {
                    // Compound eyes on both sides, near the middle, with a glint; the face plate in front.
                    for (int side : new int[] {2, 4}) {
                        int[] r = faces[side];
                        double cx = (r[0] + r[2]) / 2.0 + (side == 2 ? -0.6 : 0.6);
                        double cy = r[1] + (r[3] - r[1]) * 0.38;
                        double radius = Math.max(1.0, (r[3] - r[1]) * 0.22);
                        disc(img, cx, cy, radius, gray(28));
                        img.set((int) cx, (int) (cy - radius * 0.4), gray(200));
                    }
                    int[] front = faces[3];
                    int mid = (front[0] + front[2]) / 2;
                    // The clypeus and the antenna sockets.
                    img.set(mid, front[3] - 2, shade(img.get(mid, front[3] - 2), 0.75));
                    img.set(mid - 1, front[3] - 2, shade(img.get(mid - 1, front[3] - 2), 0.75));
                    img.set(front[0] + 1, front[1] + 1, gray(60));
                    img.set(front[2] - 2, front[1] + 1, gray(60));
                }
            }
            img.save("entity/ant/" + caste);
            patterns(caste);
        }
        // Crystals: pale facets, a little see-through.
        Img crystal = new Img(128, 64);
        Random random = new Random(7);
        for (int y = 48; y < 58; y++) {
            for (int x = 0; x < 12; x++) {
                int v = 210 + random.nextInt(40) - ((x + y) % 4 == 0 ? 50 : 0);
                crystal.set(x, y, argb(225, v, v, v));
            }
        }
        crystal.save("entity/ant/crystal");
        // What ants carry.
        Img carry = new Img(32, 16);
        noise(carry, 0, 0, 32, 16, gray(225), 10, random);
        carry.save("entity/ant/carry");
    }

    /**
     * The gaster patterns, each a grey layer over the gaster's faces (tinted with the species' accent color). The
     * pattern part has all five boxes of AntModel.gasterBoxes: the main box, tip, front and the two crossed rounding boxes.
     */
    static void patterns(String caste) {
        Shape s = shape(caste);
        double w = s.gasterW(), h = s.gasterH(), l = s.gasterL();
        Box[] boxes = {
                new Box("gaster", 0, 20, w, h, l),
                new Box("tip", 52, 20, w - 2.4, h - 2.4, 1.5),
                new Box("tip", 52, 28, w - 2.4, h - 2.4, 1.2),
                new Box("round", 64, 36, w - 1.6, h + 0.8, l - 2),
                new Box("round", 64, 36, w + 0.8, h - 1.6, l - 2),
        };
        // Where each box runs along the gaster (z from the petiole).
        double[][] spans = {{0, l}, {l, l + 1.5}, {-1.2, 0}, {1, l - 1}, {1, l - 1}};
        // The two rounding boxes share their texture corner: the faces that show (the narrow box's top and bottom, the
        // wide box's sides) are painted last, so their texels win.
        int[][] order = {{0, 0}, {0, 1}, {0, 2}, {0, 3}, {0, 4}, {0, 5}, {1, 0}, {1, 1}, {1, 2}, {1, 3}, {1, 4}, {1, 5},
                {2, 0}, {2, 1}, {2, 2}, {2, 3}, {2, 4}, {2, 5}, {3, 2}, {3, 3}, {3, 4}, {3, 5}, {4, 0}, {4, 1}, {4, 3}, {4, 5},
                {3, 0}, {3, 1}, {4, 2}, {4, 4}};
        for (String pattern : new String[] {"striped", "banded", "speckled", "faceted", "metallic"}) {
            Img img = new Img(128, 64);
            Random random = new Random(pattern.hashCode() ^ caste.hashCode());
            for (int[] step : order) {
                int b = step[0];
                int f = step[1];
                int[] r = faces(boxes[b])[f];
                for (int y = r[1]; y < r[3]; y++) {
                    for (int x = r[0]; x < r[2]; x++) {
                        int lx = x - r[0];
                        int ly = y - r[1];
                        int span = r[2] - r[0];
                        // z of the texel's middle: the top, bottom and west faces count from the rear, the east face from the front.
                        double z = f == 4 ? spans[b][0] + lx + 0.5 : spans[b][1] - (f == 2 ? lx : ly) - 0.5;
                        boolean cap = f == 3 || f == 5;
                        boolean on = switch (pattern) {
                            case "striped" -> !cap && Math.floorMod((int) Math.floor(z), 3) == 0;
                            case "banded" -> !cap && Math.floorMod((int) Math.floor(z * 6 / l), 3) == 1;
                            case "speckled" -> random.nextInt(5) == 0;
                            case "faceted" -> (lx + ly) % 4 == 0 || (lx - ly + 64) % 4 == 0;
                            default -> f == 0 && Math.abs(lx - span / 2) <= 1 || random.nextInt(9) == 0;
                        };
                        int alpha = pattern.equals("metallic") ? 150 : 235;
                        img.set(x, y, on ? argb(alpha, 240, 240, 240) : 0);
                    }
                }
            }
            img.save("entity/ant/" + caste + "_" + pattern);
        }
    }

    // --- Costumes: what the ants for fun wear ---

    /** The costumes, in the order of the game's Costume enum (and CostumeParts.NAMES). */
    static final String[] COSTUMES = {"cow", "chicken", "sheep", "baker", "bookworm", "party", "pirate", "pig", "rabbit", "fisher", "carpenter",
            "leafcutter", "weaver", "dye"};

    /** The dyes the Dye Ant is splashed with, by letter: red, orange, yellow, lime, light blue (s), blue, magenta. */
    static final String DYE_LETTERS = "roylsbm";
    static final int[] DYE_SPLASHES = {0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x3AB3DA, 0x3C44AA, 0xC74EBD};
    /** The splashes on the head, the thorax and the gaster: a dye each (DYE_ON_*_DYES) and its ovals, see splash. */
    static final String DYE_ON_HEAD_DYES = "ms";
    static final double[][][] DYE_ON_HEAD = {
            {{0.43, 0.26, 0.12, 0.24}, {0.28, 0.15, 0.10, 0.13}, {0.13, 0.10, 0.12, 0.08}, {0.60, 0.10, 0.03, 0.06}},
            {{0.64, 0.80, 0.07, 0.15}, {0.74, 0.90, 0.07, 0.08}}};
    static final String DYE_ON_THORAX_DYES = "borl";
    static final double[][][] DYE_ON_THORAX = {
            {{0.47, 0.15, 0.14, 0.16}, {0.27, 0.21, 0.15, 0.10}, {0.11, 0.24, 0.11, 0.06}, {0.62, 0.33, 0.04, 0.05}},
            {{0.76, 0.62, 0.10, 0.17}, {0.91, 0.56, 0.09, 0.06}, {0.72, 0.36, 0.04, 0.05}},
            {{0.20, 0.80, 0.08, 0.11}, {0.07, 0.84, 0.07, 0.05}},
            {{0.86, 0.14, 0.07, 0.10}}};
    static final String DYE_ON_GASTER_DYES = "rsomlb";
    static final double[][][] DYE_ON_GASTER = {
            {{0.41, 0.27, 0.12, 0.20}, {0.28, 0.37, 0.09, 0.13}, {0.14, 0.41, 0.13, 0.05}, {0.56, 0.08, 0.03, 0.05}},
            {{0.60, 0.70, 0.11, 0.16}, {0.74, 0.64, 0.08, 0.11}, {0.86, 0.60, 0.11, 0.05}, {0.45, 0.54, 0.03, 0.05}},
            {{0.87, 0.22, 0.08, 0.13}, {0.78, 0.36, 0.03, 0.05}},
            {{0.12, 0.80, 0.08, 0.12}, {0.23, 0.68, 0.03, 0.05}},
            {{0.41, 0.86, 0.07, 0.09}},
            {{0.63, 0.22, 0.06, 0.10}, {0.71, 0.12, 0.05, 0.06}}};
    /**
     * The side view's splashes and tray, a caste a block of rows: a letter of DYE_LETTERS is a dye (a capital its dark
     * lower edge, a digit its wet top: the dye's place in DYE_LETTERS), w the tray's wood.
     */
    static final String[][] DYE_SIDE = {{
            "........................",
            "........................",
            "........................",
            "........................",
            "............ryls........",
            "...0rr......www..6m.....",
            "..rrrR..3l..w..o.mm.....",
            "..Rr..4s.L....1o.M......",
            "...R..SS.......O........",
            "........................",
            "........................",
            "........................"}, {
            "........................",
            "........................",
            "........................",
            "........................",
            "............ryls.6m.....",
            "...0rr......www..mmm....",
            "..rrrR..3l..w..o.mmM....",
            "..Rr..4s.L....1o..M.....",
            "...R..SS.......O........",
            "........................",
            "........................",
            "........................"}, {
            "........................",
            "........................",
            "........................",
            "............ryls........",
            "..0rrr...3..www.........",
            ".rrrrR..lll.w.....6m....",
            ".rrR....lL..bb..o.mm....",
            ".Rr..4ss.....B.1oo.M....",
            "..R..sssS.......O.......",
            "......SS................",
            "........................",
            "........................"}};
    /** The sixteen dyes, white to pink: the cakes on the Dye Ant's tray. */
    static final int[] DYE_CAKES = {0xF9FFFE, 0x9D9D97, 0x474F52, 0x1D1D21, 0x835432, 0xB02E26, 0xF9801D, 0xFED83D, 0x80C71F, 0x5E7C16,
            0x169C9C, 0x3AB3DA, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA};
    static final int DYE_TRAY_WOOD = 0x5A3C20;

    /** A texel of dye by its letter in DYE_SIDE: plain, the dark lower edge (capital) or the wet top (digit). */
    static int dye(char letter) {
        if (Character.isDigit(letter)) {
            return mix(hex(DYE_SPLASHES[letter - '0']), hex(0xFFFFFF), 0.34);
        }
        return shade(hex(DYE_SPLASHES[DYE_LETTERS.indexOf(Character.toLowerCase(letter))]), Character.isUpperCase(letter) ? 0.74 : 1);
    }

    /** Whether the point (s, a) is under one of a splash's ovals: each the middle's s and a, half its width and length. */
    static boolean wet(double[][] ovals, double s, double a) {
        for (double[] o : ovals) {
            double u = (s - o[0]) / o[2];
            double v = (a - o[1]) / o[3];
            if (u * u + v * v <= 1) {
                return true;
            }
        }
        return false;
    }

    /** How a box lies on the strip that runs from the foot of its west side over the top to the foot of its east side: see splash. */
    static double[] lay(Box b) {
        return new double[] {2 * b.h() + b.w(), b.d(), b.h(), b.h(), b.h() + b.w(), 0};
    }

    /**
     * A splash of one dye thrown over a box's back: ovals in parts of the strip (see lay) and of the length from the back.
     * {@code lay}: the strip's width and length in texels, where this box's west side, top and east side begin on it, how
     * far from the back the box begins. Darker where a run ends on a side, a wet glint, {@code plates}: the gaster's seams.
     */
    static void splash(Img img, int[][] f, double[] lay, boolean plates, char dye, double[][] ovals) {
        double[][] o = new double[ovals.length][];
        for (int i = 0; i < o.length; i++) {
            o[i] = new double[] {ovals[i][0] * lay[0], ovals[i][1] * lay[1], Math.max(0.5, ovals[i][2] * lay[0]), Math.max(0.5, ovals[i][3] * lay[1])};
        }
        for (int face : new int[] {2, 0, 4}) {
            int[] r = f[face];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    int lx = x - r[0];
                    int ly = y - r[1];
                    double s = face == 2 ? lay[2] - ly - 0.5 : face == 0 ? lay[3] + lx + 0.5 : lay[4] + ly + 0.5;
                    double a = lay[5] + (face == 2 ? lx : face == 0 ? ly : r[2] - 1 - x) + 0.5;
                    if (!wet(o, s, a)) {
                        continue;
                    }
                    boolean foot = face != 0 && !wet(o, face == 2 ? s - 1 : s + 1, a);
                    boolean glint = Math.abs(s - o[0][0] + o[0][2] * 0.4) <= 0.5 && Math.abs(a - o[0][1] + o[0][3] * 0.4) <= 0.5;
                    boolean seam = plates && (face == 0 ? ly : lx) % 3 == 2;
                    int color = hex(DYE_SPLASHES[DYE_LETTERS.indexOf(dye)]);
                    img.set(x, y, glint ? mix(color, hex(0xFFFFFF), 0.34) : shade(color, foot ? 0.74 : seam ? 0.86 : face == 0 ? 1 : 0.93));
                }
            }
        }
    }

    /** One box of a costume, as the client's CostumeParts places it in the texture. */
    record Prop(String name, int u, int v, double w, double h, double d, double grow) {}

    /** Compiles the client's CostumeParts and asks it for a costume's boxes, so the model and its texture never differ. */
    static List<Prop> costumeProps(String costume, String caste) {
        try {
            if (costumeClass == null) {
                Path out = Files.createTempDirectory("costumeparts");
                int failed = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", out.toString(),
                        "client/src/main/java/com/antcolonies/client/model/CostumeParts.java");
                if (failed != 0) {
                    throw new IllegalStateException("CostumeParts.java did not compile");
                }
                costumeClass = new URLClassLoader(new URL[] {out.toUri().toURL()}).loadClass("com.antcolonies.client.model.CostumeParts");
                String[] names = (String[]) costumeClass.getField("NAMES").get(null);
                if (!Arrays.equals(names, COSTUMES)) {
                    throw new IllegalStateException("COSTUMES must list CostumeParts.NAMES, in its order");
                }
            }
            Class<?> dimsClass = costumeClass.getClassLoader().loadClass("com.antcolonies.client.model.CostumeParts$Dims");
            Shape s = shape(caste);
            Object dims = dimsClass.getDeclaredConstructors()[0].newInstance((float) s.thoraxW(), (float) s.thoraxH(), (float) s.thoraxL(),
                    (float) s.headW(), (float) s.headH(), (float) s.headL(), (float) s.gasterW(), (float) s.gasterH(), (float) s.gasterL());
            List<Prop> props = new ArrayList<>();
            for (Object part : (List<?>) costumeClass.getMethod("parts", String.class, dimsClass).invoke(null, costume, dims)) {
                Class<?> c = part.getClass();
                props.add(new Prop((String) c.getMethod("name").invoke(part), (int) c.getMethod("u").invoke(part), (int) c.getMethod("v").invoke(part),
                        (float) c.getMethod("w").invoke(part), (float) c.getMethod("h").invoke(part), (float) c.getMethod("d").invoke(part),
                        (float) c.getMethod("grow").invoke(part)));
            }
            return props;
        } catch (ReflectiveOperationException | java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Class<?> costumeClass;

    /**
     * Clears paint that spilled over a box's edges in the texture. The model's boxes have sizes like 4.2, so two faces
     * that meet share a line of texels, and paint meant for one showed as a line along the edge of the other (a white
     * belly drew a white line down the back). The shared line goes to the face that shows: the top over the underside,
     * a side over the underside, the larger part between two sides. It takes the paint of that face's next line in.
     */
    static void settle(Img img, Box b) {
        double u = b.u(), v = b.v(), w = b.w(), h = b.h(), d = b.d();
        int top = (int) Math.floor(v);
        int split = (int) Math.floor(v + d);
        int bottom = (int) Math.ceil(v + d + h);
        boolean sharedRow = v + d > split;
        int topEnd = sharedRow ? split + 1 : split;
        double edge = u + d + w;
        int upFrom = (int) Math.floor(u + d);
        int column = (int) Math.floor(edge);
        if (edge > column && column - 1 >= upFrom) {
            for (int y = top; y < topEnd; y++) {
                img.set(column, y, img.get(column - 1, y));
            }
        }
        if (sharedRow) {
            int upTo = (int) Math.ceil(edge);
            for (int x = (int) Math.floor(u); x < (int) Math.ceil(u + 2 * d + 2 * w); x++) {
                boolean up = x >= upFrom && x < upTo;
                if (up && split - 1 >= top) {
                    img.set(x, split, img.get(x, split - 1));
                } else if (!up && split + 1 < bottom) {
                    img.set(x, split, img.get(x, split + 1));
                }
            }
        }
        for (double side : new double[] {u + d, edge, u + 2 * d + w}) {
            int x = (int) Math.floor(side);
            if (side > x) {
                int from = side - x >= 0.5 ? x - 1 : x + 1;
                for (int y = topEnd; y < bottom; y++) {
                    img.set(x, y, img.get(from, y));
                }
            }
        }
    }

    /**
     * A band round a leg, from tenth {@code from} to {@code to} of its length counted from the body: on its four long
     * faces (the back one runs the other way in the texture), and on its end when the band reaches the foot.
     */
    static void band(Img img, int[][] leg, int from, int to, int color) {
        for (int f : new int[] {0, 1, 3}) {
            patch(img, leg[f], from, 0, to, 10, color);
        }
        patch(img, leg[5], 10 - to, 0, 10 - from, 10, color);
        if (to == 10) {
            img.fill(leg[4][0], leg[4][1], leg[4][2], leg[4][3], color);
        }
    }

    /** Fills a box's six faces: its top, its sides and its underside, each one colour. */
    static void solid(Img img, int[][] faces, int top, int side, int under) {
        for (int f = 0; f < 6; f++) {
            int[] r = faces[f];
            img.fill(r[0], r[1], r[2], r[3], f == 0 ? top : f == 1 ? under : side);
        }
    }

    /** Every other texel of a face, in rings round the body: across a top or bottom face, down a side. */
    static void rings(Img img, int[][] faces, int a, int b) {
        for (int f = 0; f < 6; f++) {
            int[] r = faces[f];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    int along = f == 0 || f == 1 ? y - r[1] : f == 2 || f == 4 ? x - r[0] : 0;
                    img.set(x, y, along / 2 % 2 == 0 ? a : b);
                }
            }
        }
    }

    /** A patch on a face, given in tenths of the face: from (x0, y0) to (x1, y1). */
    static void patch(Img img, int[] r, int x0, int y0, int x1, int y1, int color) {
        int w = r[2] - r[0];
        int h = r[3] - r[1];
        for (int y = r[1] + h * y0 / 10; y < Math.max(r[1] + h * y0 / 10 + 1, r[1] + h * y1 / 10); y++) {
            for (int x = r[0] + w * x0 / 10; x < Math.max(r[0] + w * x0 / 10 + 1, r[0] + w * x1 / 10); x++) {
                if (x < r[2] && y < r[3]) {
                    img.set(x, y, color);
                }
            }
        }
    }

    /** Wool: pale curls with a darker fleck in every other one, a soft underside. */
    static void wool(Img img, int[][] faces, Random random) {
        for (int f = 0; f < 6; f++) {
            int[] r = faces[f];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    int curl = ((x - r[0]) / 2 + (y - r[1]) / 2) % 2;
                    int color = curl == 0 ? hex(0xF6F2E8) : hex(0xE6DFD0);
                    if ((x - r[0]) % 2 == 1 && (y - r[1]) % 2 == 1 && random.nextInt(3) == 0) {
                        color = hex(0xCFC6B2);
                    }
                    img.set(x, y, f == 1 ? shade(color, 0.86) : color);
                }
            }
        }
    }

    /**
     * entity/ant/costume/<costume>_<caste>: in the ant skin's layout, paint over the ant's own boxes (clear elsewhere)
     * and, in the corners no box uses, the costume's own parts. Opaque or clear only: it is drawn cut out.
     */
    static void costumes() {
        for (String caste : new String[] {"worker", "soldier", "queen"}) {
            Box[] boxes = boxes(caste);
            int[][] thorax = faces(boxes[0]);
            int[][] hump = faces(boxes[2]);
            int[][] head = faces(boxes[3]);
            int[][] mandible = faces(boxes[4]);
            int[][] femur = faces(boxes[8]);
            int[][] tibia = faces(boxes[9]);
            int[][][] gaster = {faces(boxes[10]), faces(boxes[13])};
            for (String costume : COSTUMES) {
                Img img = new Img(128, 64);
                Random random = new Random(costume.hashCode() * 31L + caste.hashCode());
                // --- Paint over the ant's own boxes ---
                switch (costume) {
                    case "cow" -> {
                        int black = hex(0x26211F);
                        int soft = hex(0x3A3330);
                        // Blotches: one over the shoulders, one low on each flank, one round an eye.
                        patch(img, thorax[0], 0, 1, 10, 5, black);
                        patch(img, thorax[2], 1, 0, 5, 7, black);
                        patch(img, thorax[4], 5, 0, 9, 7, black);
                        patch(img, thorax[2], 7, 5, 10, 10, soft);
                        patch(img, hump[0], 0, 0, 6, 10, black);
                        patch(img, head[0], 0, 5, 5, 10, black);
                        patch(img, head[2], 3, 0, 9, 5, black);
                        // The muzzle: pink across the lower face, two nostrils.
                        patch(img, head[3], 1, 6, 9, 10, hex(0xF2A9B6));
                        patch(img, head[3], 1, 9, 9, 10, hex(0xD98C9C));
                        patch(img, head[3], 3, 7, 4, 8, hex(0xB56A7C));
                        patch(img, head[3], 6, 7, 7, 8, hex(0xB56A7C));
                        // Hooves.
                        band(img, tibia, 8, 10, black);
                        for (int[][] g : gaster) {
                            patch(img, g[0], 2, 2, 8, 6, black);
                            patch(img, g[2], 5, 2, 9, 9, black);
                            patch(img, g[4], 1, 0, 4, 6, black);
                        }
                    }
                    case "chicken" -> {
                        // Yellow legs, darker at the feet.
                        solid(img, femur, hex(0xF2B62A), hex(0xE9A520), hex(0xC98612));
                        solid(img, tibia, hex(0xF2B62A), hex(0xE9A520), hex(0xC98612));
                        band(img, tibia, 8, 10, hex(0xB87410));
                        // Folded wings: grey scallops along the gaster's sides.
                        for (int[][] g : gaster) {
                            for (int side : new int[] {2, 4}) {
                                int[] r = g[side];
                                for (int x = r[0] + 1; x < r[2] - 1; x += 3) {
                                    img.set(x, r[1] + (r[3] - r[1]) / 2, hex(0xCFCBC0));
                                    img.set(x + 1, r[1] + (r[3] - r[1]) / 2 + 1, hex(0xCFCBC0));
                                    img.set(x, r[3] - 2, hex(0xBDB8AC));
                                }
                            }
                        }
                    }
                    case "sheep" -> {
                        // The fleece: the same faces are drawn again on the coat that stands off the body.
                        wool(img, thorax, random);
                        wool(img, hump, random);
                        for (int[][] g : gaster) {
                            wool(img, g, random);
                        }
                        // A paler nose.
                        patch(img, head[3], 2, 7, 8, 10, hex(0x8A7A6C));
                    }
                    case "baker" -> {
                        // An apron: white round the lower thorax and under it, a tie at the back; flour on the face.
                        for (int side : new int[] {2, 4}) {
                            patch(img, thorax[side], 0, 4, 7, 10, hex(0xFAFAF4));
                            patch(img, thorax[side], 0, 9, 7, 10, hex(0xD9D7CD));
                            patch(img, thorax[side], 7, 4, 10, 5, hex(0xE6E4DA));
                        }
                        img.fill(thorax[1][0], thorax[1][1], thorax[1][2], thorax[1][3], hex(0xE6E4DA));
                        patch(img, thorax[3], 0, 4, 10, 10, hex(0xFAFAF4));
                        patch(img, head[3], 2, 5, 4, 6, hex(0xFFFFFF));
                        patch(img, head[3], 6, 7, 8, 8, hex(0xFFFFFF));
                        patch(img, head[0], 6, 2, 8, 4, hex(0xFFFFFF));
                        for (int[][] g : gaster) {
                            patch(img, g[0], 3, 0, 7, 2, hex(0xFAFAF4));
                        }
                    }
                    case "bookworm" -> {
                        // Ink on the jaws, and a ribbon bookmark trailing down the gaster.
                        patch(img, mandible[0], 0, 0, 10, 4, hex(0x1E2A5A));
                        for (int[][] g : gaster) {
                            patch(img, g[0], 4, 0, 6, 7, hex(0xB02A2A));
                            patch(img, g[0], 4, 6, 6, 7, hex(0x7E1C1C));
                        }
                    }
                    case "party" -> {
                        // Confetti, everywhere.
                        int[] confetti = {hex(0xFFE040), hex(0x34C0E8), hex(0xE0349A), hex(0x58D858), hex(0xFFFFFF)};
                        int[][][] all = {thorax, head, hump, gaster[0], gaster[1]};
                        for (int[][] part : all) {
                            for (int f = 0; f < 6; f++) {
                                if (f == 1) {
                                    continue;
                                }
                                int[] r = part[f];
                                for (int y = r[1]; y < r[3]; y++) {
                                    for (int x = r[0]; x < r[2]; x++) {
                                        if ((x * 7 + y * 13 + f) % 9 == 0) {
                                            img.set(x, y, confetti[(x + y * 3) % confetti.length]);
                                        }
                                    }
                                }
                            }
                        }
                        // A bow tie.
                        patch(img, thorax[3], 2, 2, 8, 6, hex(0xE0349A));
                        patch(img, thorax[3], 4, 3, 6, 5, hex(0xFFE040));
                    }
                    case "pirate" -> {
                        // A striped shirt, an eyepatch with its strap over the head, a gold earring on the other side.
                        rings(img, thorax, hex(0xC42626), hex(0xF2EFE6));
                        img.fill(thorax[1][0], thorax[1][1], thorax[1][2], thorax[1][3], hex(0x9A1C1C));
                        int[] eye = head[4];
                        double cx = (eye[0] + eye[2]) / 2.0 + 0.6;
                        double cy = eye[1] + (eye[3] - eye[1]) * 0.38;
                        disc(img, cx, cy, Math.max(1.4, (eye[3] - eye[1]) * 0.3), hex(0x141416));
                        for (int x = eye[0]; x < eye[2]; x++) {
                            img.set(x, eye[1], hex(0x141416));
                        }
                        int strap = head[0][1] + (head[0][3] - head[0][1]) * 4 / 10;
                        for (int x = head[0][0]; x < head[0][2]; x++) {
                            img.set(x, strap, hex(0x141416));
                        }
                        int[] ear = head[2];
                        img.set((ear[0] + ear[2]) / 2, ear[3] - 2, hex(0xF2C230));
                        // A red sash round the gaster's front.
                        for (int[][] g : gaster) {
                            patch(img, g[0], 0, 0, 10, 2, hex(0xC42626));
                            patch(img, g[2], 0, 0, 2, 10, hex(0xC42626));
                            patch(img, g[4], 8, 0, 10, 10, hex(0xC42626));
                        }
                    }
                    case "pig" -> {
                        int pale = hex(0xF6C4C0);
                        int mud = hex(0x6E4A30);
                        int wet = hex(0x54361F);
                        // A paler belly and jowls, trotters, and mud up the legs and low on the flanks.
                        img.fill(thorax[1][0], thorax[1][1], thorax[1][2], thorax[1][3], pale);
                        patch(img, head[3], 1, 7, 9, 10, pale);
                        band(img, tibia, 6, 8, mud);
                        band(img, tibia, 8, 10, hex(0x4A3A34));
                        for (int side : new int[] {2, 4}) {
                            patch(img, thorax[side], 0, 6, 6, 10, mud);
                            patch(img, thorax[side], 1, 5, 4, 6, mud);
                            patch(img, thorax[side], 2, 8, 5, 10, wet);
                            patch(img, thorax[side], 7, 7, 10, 10, mud);
                        }
                        for (int[][] g : gaster) {
                            img.fill(g[1][0], g[1][1], g[1][2], g[1][3], pale);
                            // A splash up each flank: a ragged edge, wet at the bottom.
                            for (int side : new int[] {2, 4}) {
                                patch(img, g[side], 0, 6, 10, 10, mud);
                                patch(img, g[side], 1, 5, 4, 6, mud);
                                patch(img, g[side], 6, 4, 8, 6, mud);
                                patch(img, g[side], 2, 8, 9, 10, wet);
                            }
                            patch(img, g[0], 6, 5, 9, 8, mud);
                            patch(img, g[0], 1, 2, 3, 4, mud);
                        }
                    }
                    case "rabbit" -> {
                        int white = hex(0xF7F3EA);
                        int cream = hex(0xE6DCC8);
                        // A white chest and belly, white paws and muzzle, a pink nose.
                        img.fill(thorax[1][0], thorax[1][1], thorax[1][2], thorax[1][3], white);
                        patch(img, thorax[3], 0, 3, 10, 10, white);
                        patch(img, head[3], 2, 6, 8, 10, white);
                        patch(img, head[3], 4, 5, 6, 7, hex(0xE58FA0));
                        band(img, tibia, 7, 10, white);
                        for (int[][] g : gaster) {
                            img.fill(g[1][0], g[1][1], g[1][2], g[1][3], white);
                            patch(img, g[5], 2, 2, 8, 9, cream);
                        }
                    }
                    case "fisher" -> {
                        int coat = hex(0xF2C62A);
                        int fold = hex(0xD9A61C);
                        int dark = hex(0xB07F12);
                        // An oilskin coat over the thorax, buttoned down the front, and green rubber boots.
                        solid(img, thorax, coat, coat, dark);
                        solid(img, hump, hex(0xF8D850), coat, fold);
                        for (int side : new int[] {2, 4}) {
                            int[] r = thorax[side];
                            img.fill(r[0], r[3] - 1, r[2], r[3], fold);
                            for (int x = r[0] + 2; x < r[2]; x += 3) {
                                img.fill(x, r[1] + 1, x + 1, r[3] - 1, fold);
                            }
                        }
                        img.fill(thorax[0][0], thorax[0][1], thorax[0][2], thorax[0][1] + 1, dark);
                        int[] front = thorax[3];
                        int mid = (front[0] + front[2]) / 2;
                        for (int y = front[1] + 1; y < front[3]; y += 2) {
                            img.set(mid, y, hex(0x3A3A40));
                        }
                        band(img, tibia, 6, 10, hex(0x3E6B3A));
                        band(img, tibia, 6, 7, hex(0x5A8A4E));
                    }
                    case "carpenter" -> {
                        // Denim overalls over the thorax, the collar left open, a brass button on each strap, a chest pocket; work boots.
                        int denim = hex(0x3F6DB0);
                        int seam = hex(0x2C4E86);
                        solid(img, thorax, hex(0x4C7CC0), denim, seam);
                        solid(img, hump, hex(0x4C7CC0), denim, seam);
                        int[] bib = thorax[0];
                        // The front of the body is the lowest row of its top face.
                        img.fill(bib[0], bib[3] - 1, bib[2], bib[3], 0);
                        img.set(bib[0], bib[3] - 2, hex(0xE8C24A));
                        img.set(bib[2] - 1, bib[3] - 2, hex(0xE8C24A));
                        int mid = (bib[0] + bib[2]) / 2;
                        img.fill(mid - 1, bib[3] - 5, mid + 1, bib[3] - 3, hex(0x5A8ACC));
                        img.fill(mid - 1, bib[3] - 5, mid + 1, bib[3] - 4, seam);
                        for (int side : new int[] {2, 4}) {
                            int[] r = thorax[side];
                            img.fill(r[0], r[3] - 1, r[2], r[3], seam);
                            // Open at the neck on the sides too: the front is the right end of one side and the left end of the other.
                            int neck = side == 2 ? r[2] - 1 : r[0];
                            img.fill(neck, r[1], neck + 1, r[3], 0);
                        }
                        img.fill(thorax[3][0], thorax[3][1], thorax[3][2], thorax[3][3], 0);
                        band(img, tibia, 7, 10, hex(0xC08A4A));
                        band(img, tibia, 9, 10, hex(0x7A5228));
                    }
                    case "leafcutter" -> {
                        // Nothing painted: the leaf it carries is all it wears.
                    }
                    case "weaver" -> {
                        // Knitted socks.
                        band(img, tibia, 7, 10, hex(0xF4EFE2));
                        band(img, tibia, 7, 8, hex(0x3AA89A));
                    }
                    case "dye" -> {
                        // Splashes of dye thrown over the back, each one colour, running down a side; the eyes and the tray's place stay clear.
                        for (int i = 0; i < DYE_ON_HEAD.length; i++) {
                            splash(img, head, lay(boxes[3]), false, DYE_ON_HEAD_DYES.charAt(i), DYE_ON_HEAD[i]);
                        }
                        for (int i = 0; i < DYE_ON_THORAX.length; i++) {
                            splash(img, thorax, lay(boxes[0]), false, DYE_ON_THORAX_DYES.charAt(i), DYE_ON_THORAX[i]);
                        }
                        splash(img, hump, lay(boxes[2]), false, 'y', new double[][] {{0.5, 0.55, 0.22, 0.3}});
                        // The crossed boxes that round the gaster stand 0.8 in from its corners and 1 from its ends (AntModel.gasterBoxes).
                        double[] main = lay(boxes[10]);
                        double[] crossed = {main[0], main[1], main[2] - 0.8, main[3] + 0.8, main[4] + 0.8, 1};
                        for (int i = 0; i < DYE_ON_GASTER.length; i++) {
                            splash(img, gaster[0], main, true, DYE_ON_GASTER_DYES.charAt(i), DYE_ON_GASTER[i]);
                            splash(img, gaster[1], crossed, true, DYE_ON_GASTER_DYES.charAt(i), DYE_ON_GASTER[i]);
                        }
                    }
                    default -> throw new IllegalStateException(costume);

                }
                // Paint on one face must not show along the edge of the next: see settle.
                for (int own : new int[] {0, 2, 3, 10, 13}) {
                    settle(img, boxes[own]);
                }
                // --- The costume's own parts ---
                for (Prop prop : costumeProps(costume, caste)) {
                    if (prop.grow() > 0) {
                        // A coat stands on a model box's own place in the texture: painted above.
                        continue;
                    }
                    int[][] f = faces(new Box(prop.name(), prop.u(), prop.v(), prop.w(), prop.h(), prop.d()));
                    paintProp(img, prop, f, costume, random);
                }
                img.save("entity/ant/costume/" + costume + "_" + caste);
            }
        }
    }

    /** Paints one of a costume's own parts, by its name. */
    static void paintProp(Img img, Prop prop, int[][] f, String costume, Random random) {
        switch (prop.name()) {
            case "horn" -> {
                solid(img, f, hex(0xF6EED6), hex(0xE2D6B4), hex(0xC9BA92));
                // A darker tip: the top of each side.
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][1], f[side][2], f[side][1] + 1, hex(0xA08E68));
                }
                img.fill(f[0][0], f[0][1], f[0][2], f[0][3], hex(0x8A7856));
            }
            case "ear" -> {
                boolean sheep = costume.equals("sheep");
                solid(img, f, sheep ? hex(0x5A4E44) : hex(0xF4F2EE), sheep ? hex(0x4A4038) : hex(0xE4E0DA), hex(0xE59AAC));
                // Pink inside, seen from the front.
                patch(img, f[3], 2, 2, 8, 8, hex(0xE59AAC));
            }
            case "bell" -> {
                solid(img, f, hex(0xFBE27A), hex(0xF2C230), hex(0xA8781A));
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][3] - 1, f[side][2], f[side][3], hex(0xC8961A));
                    img.set(f[side][0], f[side][1], hex(0xFFF6C0));
                }
            }
            case "dye_tray" -> {
                // A wooden tray with a cake of each dye on it.
                solid(img, f, hex(0x6B4A2A), hex(DYE_TRAY_WOOD), hex(0x3E2914));
                int[] r = f[0];
                for (int y = r[1]; y < r[3]; y++) {
                    for (int x = r[0]; x < r[2]; x++) {
                        img.set(x, y, hex(DYE_CAKES[((y - r[1]) * 4 + x - r[0]) % DYE_CAKES.length]));
                    }
                }
            }
            case "comb", "wattle" -> {
                solid(img, f, hex(0xF0503C), hex(0xD8281E), hex(0xA81A14));
                if (prop.name().equals("comb")) {
                    // Three points: notches in the top edge of each long side.
                    for (int side : new int[] {2, 4}) {
                        int w = f[side][2] - f[side][0];
                        img.set(f[side][0] + w / 3, f[side][1], 0);
                        img.set(f[side][0] + 2 * w / 3, f[side][1], 0);
                    }
                }
            }
            case "beak" -> solid(img, f, hex(0xF8C83A), hex(0xF2B21E), hex(0xD08A10));
            case "tail", "tail_side" -> {
                solid(img, f, hex(0xFFFFFF), hex(0xF6F4EE), hex(0xD8D4C8));
                // Feather shafts and grey tips, on the broad faces.
                for (int side : new int[] {3, 5}) {
                    int[] r = f[side];
                    for (int x = r[0]; x < r[2]; x++) {
                        img.set(x, r[1], (x - r[0]) % 2 == 0 ? hex(0xBDB8AC) : 0);
                        if ((x - r[0]) % 2 == 1) {
                            for (int y = r[1] + 1; y < r[3]; y++) {
                                img.set(x, y, hex(0xDDD9CE));
                            }
                        }
                    }
                }
            }
            case "wool_cap" -> wool(img, f, random);
            case "toque_band" -> {
                solid(img, f, hex(0xFFFFFF), hex(0xF2F0E8), hex(0xD9D7CD));
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][3] - 1, f[side][2], f[side][3], hex(0xD0CEC4));
                }
            }
            case "toque_puff" -> {
                solid(img, f, hex(0xFFFFFF), hex(0xFAFAF4), hex(0xDCDAD0));
                // Pleats down the sides, a shaded lower edge where it billows over the band.
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    for (int x = r[0] + 1; x < r[2]; x += 2) {
                        for (int y = r[1] + 1; y < r[3]; y++) {
                            img.set(x, y, hex(0xE4E2D8));
                        }
                    }
                    img.fill(r[0], r[3] - 1, r[2], r[3], hex(0xCFCDC3));
                }
            }
            case "lens" -> {
                // A gold rim round pale glass, with a glint.
                solid(img, f, hex(0xE9BE44), hex(0xD8A830), hex(0xA87818));
                for (int side : new int[] {3, 5}) {
                    int[] r = f[side];
                    if (r[2] - r[0] > 2 && r[3] - r[1] > 2) {
                        img.fill(r[0] + 1, r[1] + 1, r[2] - 1, r[3] - 1, hex(0xCDEBFA));
                        img.set(r[0] + 1, r[1] + 1, hex(0xFFFFFF));
                    } else {
                        img.fill(r[0], r[1], r[2], r[3], hex(0xCDEBFA));
                        img.fill(r[0], r[1], r[2], r[1] + 1, hex(0xD8A830));
                    }
                }
            }
            case "bridge" -> solid(img, f, hex(0xE9BE44), hex(0xD8A830), hex(0xA87818));
            case "book_red", "book_blue" -> {
                boolean red = prop.name().equals("book_red");
                int cover = red ? hex(0xB02E26) : hex(0x2E5EAE);
                int dark = red ? hex(0x7E1E1A) : hex(0x1E3F7C);
                solid(img, f, cover, hex(0xF2E8CC), dark);
                // Pages on three edges, the spine (the back) in the cover's colour, a gold title bar on top.
                img.fill(f[5][0], f[5][1], f[5][2], f[5][3], dark);
                for (int side : new int[] {2, 3, 4}) {
                    int[] r = f[side];
                    img.fill(r[0], r[1], r[2], r[1] + 1, cover);
                    if (r[3] - r[1] > 1) {
                        img.fill(r[0], r[3] - 1, r[2], r[3], dark);
                    }
                }
                patch(img, f[0], 2, 2, 8, 4, hex(0xE9BE44));
            }
            case "hat_low", "hat_mid", "hat_tip" -> {
                // The party hat: each tier its own two colours, in upright stripes.
                int a = prop.name().equals("hat_mid") ? hex(0x34C0E8) : hex(0xE0349A);
                int b = prop.name().equals("hat_mid") ? hex(0xFFE040) : hex(0x34C0E8);
                solid(img, f, a, a, shade(a, 0.7));
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    for (int x = r[0]; x < r[2]; x++) {
                        if ((x - r[0]) % 2 == 1) {
                            for (int y = r[1]; y < r[3]; y++) {
                                img.set(x, y, b);
                            }
                        }
                    }
                }
            }
            case "pompom" -> {
                solid(img, f, hex(0xFFF7A8), hex(0xFFE040), hex(0xD9B41E));
                for (int side = 2; side < 6; side++) {
                    img.set(f[side][0], f[side][1], hex(0xFFFFFF));
                }
            }
            case "hat_brim" -> {
                solid(img, f, hex(0x2A2A30), hex(0x1C1C20), hex(0x101012));
                // Gold braid round the edge.
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][1], f[side][2], f[side][3], hex(0xE8C030));
                }
            }
            case "hat_crown" -> {
                solid(img, f, hex(0x2E2E36), hex(0x1E1E24), hex(0x101012));
                // A skull on the front: a pale block with two eyes.
                int[] r = f[3];
                int mx = (r[0] + r[2]) / 2;
                img.fill(mx - 1, r[1], mx + 1, r[3] - (r[3] - r[1] > 1 ? 1 : 0), hex(0xF2F0E6));
                if (r[2] - r[0] >= 4) {
                    img.set(mx - 1, r[1], hex(0x1E1E24));
                }
                for (int side : new int[] {2, 4, 5}) {
                    img.fill(f[side][0], f[side][3] - 1, f[side][2], f[side][3], hex(0xC42626));
                }
            }
            case "snout" -> {
                solid(img, f, hex(0xF2A8AE), hex(0xE58E98), hex(0xC8707C));
                // The flat end with its two nostrils.
                int[] r = f[3];
                img.fill(r[0], r[1], r[2], r[3], hex(0xF6B6BA));
                int y = (r[1] + r[3] - 1) / 2;
                img.set(r[0] + (r[2] - r[0] > 3 ? 1 : 0), y, hex(0x9A4A5A));
                img.set(r[2] - 1 - (r[2] - r[0] > 3 ? 1 : 0), y, hex(0x9A4A5A));
            }
            case "pig_ear" -> {
                solid(img, f, hex(0xEFA4A6), hex(0xE08C92), hex(0xD67A86));
                // A darker tip at the front edge.
                img.fill(f[0][0], f[0][1], f[0][2], f[0][1] + 1, hex(0xD67A86));
            }
            case "curl" -> solid(img, f, hex(0xF2A8AE), hex(0xE58E98), hex(0xC8707C));
            case "rabbit_ear" -> {
                solid(img, f, hex(0xB48C62), hex(0xA07850), hex(0x8A6440));
                // Pink inside, seen from the front, with the fur as a rim; a dark tip.
                int[] r = f[3];
                if (r[2] - r[0] > 2) {
                    img.fill(r[0] + 1, r[1] + 1, r[2] - 1, r[3], hex(0xEFA9B4));
                } else {
                    img.fill(r[0], r[1] + 1, r[2], r[3], hex(0xEFA9B4));
                    img.fill(r[0], r[1] + 1, r[0] + 1, r[3], hex(0xA07850));
                }
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][1], f[side][2], f[side][1] + 1, hex(0x6E4E30));
                }
                img.fill(f[0][0], f[0][1], f[0][2], f[0][3], hex(0x6E4E30));
            }
            case "teeth" -> solid(img, f, hex(0xFFFFFF), hex(0xF4F2EA), hex(0xD8D4C8));
            case "cottontail" -> {
                solid(img, f, hex(0xFFFFFF), hex(0xF7F3EA), hex(0xDCD6C8));
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    img.fill(r[0], r[3] - 1, r[2], r[3], hex(0xE4DDCE));
                    img.set(r[0], r[1], hex(0xE4DDCE));
                }
            }
            case "rain_crown" -> {
                solid(img, f, hex(0xF8D850), hex(0xF2C62A), hex(0xB07F12));
                // Seams down from the top, and a dark band where the crown meets the brim.
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    img.set((r[0] + r[2]) / 2, r[1], hex(0xD9A61C));
                    img.fill(r[0], r[3] - 1, r[2], r[3], hex(0x3A3A40));
                }
                int[] r = f[0];
                img.fill((r[0] + r[2]) / 2, r[1], (r[0] + r[2]) / 2 + 1, r[3], hex(0xD9A61C));
            }
            case "rain_brim" -> {
                solid(img, f, hex(0xF2C62A), hex(0xD9A61C), hex(0xB07F12));
                // The long back of the brim a shade deeper, where the rain runs off.
                int[] r = f[0];
                img.fill(r[0], r[3] - 2, r[2], r[3], hex(0xD9A61C));
            }
            case "rod" -> {
                solid(img, f, hex(0x9A6E3A), hex(0x7E5628), hex(0x5E3E1A));
                // A cork grip at the near end and a pale tip at the far one, on every long face (the back face is mirrored).
                for (int side : new int[] {0, 1, 3, 5}) {
                    int[] r = f[side];
                    int grip = side == 5 ? r[2] - 3 : r[0];
                    img.fill(grip, r[1], grip + 3, r[3], hex(0xD8B078));
                    int tip = side == 5 ? r[0] : r[2] - 1;
                    img.fill(tip, r[1], tip + 1, r[3], hex(0xE8E0C8));
                }
            }
            case "line" -> solid(img, f, hex(0xE8E8E8), hex(0xD8D8D8), hex(0xC0C0C0));
            case "float" -> {
                // Red over white, as a float sits in the water.
                solid(img, f, hex(0xE04030), hex(0xF4F2EA), hex(0xD8D4C8));
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    img.fill(r[0], r[1], r[2], (r[1] + r[3] + 1) / 2, hex(0xD03020));
                }
            }
            default -> paintWear(img, prop, f);
        }
    }

    // --- Companions: what they wear, their veteran's marks and the cart ---

    /** What a companion wears: the wear's parts (CostumeParts.WEAR) and the texture's name. */
    static final String[][] WEARS = {{"wear_pirate", "pirate"}, {"wear_explorer", "explorer"}, {"wear_miner", "miner"}, {"wear_crown", "crown"},
            {"wear_chef", "chef"}, {"wear_flower", "flower"}, {"wear_backpack", "backpack"}, {"wear_party", "party"},
            {"wear_plates", "plates_chitin"}, {"wear_plates", "plates_hardened"}, {"wear_plates", "plates_infernal"}, {"wear_plates", "plates_void"},
            {"wear_helm", "helm_chitin"}, {"wear_helm", "helm_hardened"}, {"wear_helm", "helm_infernal"}, {"wear_helm", "helm_void"},
            {"wear_bindle", "bindle"}, {"wear_jumping", "jumping"}};

    /** The five tones of a tier of chitin, outline to shine. */
    static int[] chitinRamp(String tier) {
        for (GearTier gear : GEAR_TIERS) {
            if (gear.name().equals(tier)) {
                return gear.ramp();
            }
        }
        return new int[] {CH_OUT, CH_DARK, CH_BASE, CH_LIGHT, CH_SHINE};
    }

    /** entity/ant/wear/<name>_<caste>: like a costume's texture, but the species' own colours stay in sight under it. */
    static void wears() {
        for (String caste : new String[] {"worker", "soldier", "queen"}) {
            Box[] boxes = boxes(caste);
            int[][] thorax = faces(boxes[0]);
            int[][] head = faces(boxes[3]);
            int[][] femur = faces(boxes[8]);
            int[][] tibia = faces(boxes[9]);
            int[][] gaster = faces(boxes[10]);
            int[][] round = faces(boxes[13]);
            for (String[] wear : WEARS) {
                Img img = new Img(128, 64);
                Random random = new Random(wear[1].hashCode() * 31L + caste.hashCode());
                boolean plates = wear[0].equals("wear_plates") || wear[0].equals("wear_helm");
                int[] ramp = plates ? chitinRamp(wear[1].substring(wear[1].indexOf('_') + 1)) : null;
                switch (wear[1]) {
                    case "pirate" -> {
                        // Only the patch's strap: a companion keeps its own colours.
                        int strap = head[0][1] + (head[0][3] - head[0][1]) * 4 / 10;
                        for (int x = head[0][0]; x < head[0][2]; x++) {
                            img.set(x, strap, hex(0x141416));
                        }
                    }
                    case "backpack" -> {
                        // Two straps down the sides, a buckle on each.
                        for (int side : new int[] {2, 4}) {
                            patch(img, thorax[side], 4, 0, 6, 8, hex(0x6A4426));
                            patch(img, thorax[side], 4, 5, 6, 6, hex(0xD8B45A));
                        }
                    }
                    case "jumping" -> {
                        // Fur in its own colours' light: a moustache under the eyes, bands on the gaster, ringed legs.
                        int cream = hex(0xF4E6C8);
                        int tan = hex(0xC9A06A);
                        patch(img, head[3], 0, 6, 10, 8, cream);
                        patch(img, head[3], 2, 8, 8, 9, tan);
                        patch(img, head[0], 3, 6, 7, 8, cream);
                        patch(img, thorax[0], 0, 8, 10, 10, cream);
                        for (int[][] g : new int[][][] {gaster, round}) {
                            patch(img, g[0], 0, 2, 10, 3, cream);
                            patch(img, g[0], 2, 5, 8, 6, cream);
                            patch(img, g[0], 4, 6, 6, 7, tan);
                            patch(img, g[2], 7, 0, 8, 6, cream);
                            patch(img, g[4], 2, 0, 3, 6, cream);
                        }
                        band(img, tibia, 2, 4, cream);
                        band(img, tibia, 6, 8, tan);
                    }
                    case "bindle" -> {
                        // Dust on its feet from the long road.
                        band(img, tibia, 8, 10, hex(0xA89070));
                        patch(img, thorax[3], 2, 3, 8, 5, hex(0x7E7466));
                    }
                    default -> {
                        // Plates paint nothing on the ant: the suit is all parts of its own.
                    }
                }
                if (!plates) {
                    settle(img, boxes[0]);
                    settle(img, boxes[10]);
                }
                for (Prop prop : costumeProps(wear[0], caste)) {
                    if (prop.grow() > 0) {
                        continue;
                    }
                    int[][] f = faces(new Box(prop.name(), prop.u(), prop.v(), prop.w(), prop.h(), prop.d()));
                    if (plates) {
                        plateProp(img, prop.name(), f, ramp, wear[1]);
                    } else {
                        paintProp(img, prop, f, wear[1], random);
                    }
                }
                img.save("entity/ant/wear/" + wear[1] + "_" + caste);
            }
            marks(caste, thorax, head, gaster, round);
        }
        cart();
        wings();
        laser();
        jaws();
        moreHats();
        wearIcons();
        moreHatIcons();
    }

    /** The plates' parts. The spines and the fins are painted for some tiers only: the others leave them clear. */
    static void plateProp(Img img, String name, int[][] f, int[] ramp, String texture) {
        String tier = texture.substring(texture.indexOf('_') + 1);
        boolean shown = switch (name) {
            case "plate_spine" -> tier.equals("hardened") || tier.equals("infernal");
            case "plate_fin" -> tier.equals("void");
            default -> true;
        };
        if (!shown) {
            return;
        }
        int salt = tier.hashCode();
        if (name.startsWith("plate_")) {
            // A spine or a fin: lit at its tip, dark at its root.
            for (int face = 0; face < 6; face++) {
                int[] r = f[face];
                for (int y = r[1]; y < r[3]; y++) {
                    for (int x = r[0]; x < r[2]; x++) {
                        double down = face < 2 ? 0 : (y - r[1]) / (double) Math.max(1, r[3] - r[1] - 1);
                        double tone = face == 1 ? 0.5 : face == 0 ? 3.6 : 3.8 - down * 2.6;
                        img.set(x, y, shell(ramp, tone + grain(x, y, salt)));
                    }
                }
            }
            return;
        }
        // A lame of shell, as round as paint can make it: bright along the middle of the back and darker to its rims, a lit
        // front edge, a deep shadow where the next lame tucks under its scalloped rear, sides that darken downwards with a
        // groove between scale and scale. The rear is the top face's first row.
        int[] top = f[0];
        int wide = top[2] - top[0];
        int deep = top[3] - top[1];
        double mid = (wide - 1) / 2.0;
        // Lames start their scales at different places, so the grooves of neighbours do not line up.
        int shift = Math.floorMod(top[0] * 7 + top[1] * 3, SCALE_STEP);
        for (int y = top[1]; y < top[3]; y++) {
            for (int x = top[0]; x < top[2]; x++) {
                int back = y - top[1];
                int across = x - top[0];
                double tone = 2.3 + 0.9 * (1 - Math.abs(across - mid) / Math.max(1, mid));
                if (across == 0 || across == wide - 1) {
                    tone -= 0.5;
                }
                boolean tip = Math.floorMod(across + shift, SCALE_STEP) == 0;
                if (back == 0) {
                    tone = 0.9;
                } else if (back == 1 && deep > 3) {
                    tone -= tip ? 1.1 : 0.3;
                } else if (back == deep - 1) {
                    tone += 0.5;
                }
                int color = shell(ramp, tone + grain(x, y, salt));
                int h = hash(x, y, salt);
                boolean inside = back > 1 && back < deep - 1 && across > 0 && across < wide - 1;
                if (tier.equals("hardened") && inside && h % 9 == 0) {
                    // A hairline crack.
                    color = ramp[1];
                } else if (tier.equals("infernal") && (back == 0 || back == 1 && tip && deep > 3) && h % 2 == 0) {
                    // Embers glow in the joints.
                    color = h % 4 == 0 ? rgb(255, 168, 48) : rgb(232, 100, 24);
                } else if (tier.equals("void") && inside && h % 11 == 0) {
                    // A pale star.
                    color = h % 2 == 0 ? rgb(236, 220, 255) : ramp[4];
                }
                img.set(x, y, color);
            }
        }
        for (int side : new int[] {2, 4}) {
            int[] r = f[side];
            int tall = r[3] - r[1];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    // Counted from the rear, as the top's rows are: one side face runs the other way.
                    int back = side == 2 ? x - r[0] : r[2] - 1 - x;
                    int down = y - r[1];
                    double tone = 3.1 - 2.0 * down / Math.max(1, tall - 1);
                    if (back == 0) {
                        tone -= 0.9;
                    } else if (down > 0 && Math.floorMod(back + shift, SCALE_STEP) == 0) {
                        tone -= 0.6;
                    }
                    if (down == tall - 1) {
                        tone = 0.2;
                    }
                    int color = shell(ramp, tone + grain(x, y, salt));
                    int h = hash(x, y, salt);
                    if (tier.equals("infernal") && back == 0 && down < tall - 1 && h % 2 == 0) {
                        color = rgb(232, 100, 24);
                    } else if (tier.equals("hardened") && tall > 3 && down == 1 && back == r[2] - r[0] - 2) {
                        // A rivet at the front.
                        color = ramp[4];
                    }
                    img.set(x, y, color);
                }
            }
        }
        for (int face : new int[] {1, 3, 5}) {
            int[] r = f[face];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    double down = (y - r[1]) / (double) Math.max(1, r[3] - r[1] - 1);
                    double tone = face == 1 ? 0.2 : face == 3 ? 3.3 - down * 1.6 : 1.4 - down * 1.0;
                    img.set(x, y, shell(ramp, tone + grain(x, y, salt)));
                }
            }
        }
    }

    /** A tone of shell between the ramp's first colour (0) and its last (4), in half steps. */
    static int shell(int[] ramp, double tone) {
        double t = Math.max(0, Math.min(ramp.length - 1, tone));
        int step = (int) Math.min(ramp.length - 2, Math.floor(t));
        double part = Math.round((t - step) * 2) / 2.0;
        return lerp(ramp[step], ramp[step + 1], part);
    }

    /** A little unevenness, the same every time for the same texel. */
    static double grain(int x, int y, int salt) {
        return (hash(x, y, salt + 17) % 100 - 50) / 180.0;
    }

    /** What the costumes' own painter does not know. */
    static void paintWear(Img img, Prop prop, int[][] f) {
        int[] front = f[3];
        switch (prop.name()) {
            case "helmet", "helmet_peak", "helmet_ridge" -> {
                boolean ridge = prop.name().equals("helmet_ridge");
                solid(img, f, hex(ridge ? 0xFFC46A : 0xF7A63A), hex(ridge ? 0xF7A63A : 0xEE8A22), hex(0xA85A10));
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][3] - 1, f[side][2], f[side][3], hex(0xC96E14));
                }
                if (prop.name().equals("helmet")) {
                    // A glint on the crown and on each side.
                    img.set(f[0][0] + 1, f[0][1] + 1, hex(0xFFD08A));
                    img.set(f[2][0] + 1, f[2][1], hex(0xFFD08A));
                    img.set(f[4][2] - 2, f[4][1], hex(0xFFD08A));
                }
            }
            case "pencil" -> {
                solid(img, f, hex(0xF6CF3E), hex(0xE2B22A), hex(0xB8861A));
                // From the front: graphite, bare wood, the yellow shaft, a metal band, the eraser. The front is the lowest row of
                // the top, the right end of one side and the left end of the other.
                int[] colors = {hex(0xE0BE8A), hex(0x9AA3AB), hex(0xE58E98)};
                int[] up = f[0];
                img.fill(up[0], up[3] - 1, up[2], up[3], colors[0]);
                img.fill(up[0], up[1] + 1, up[2], up[1] + 2, colors[1]);
                img.fill(up[0], up[1], up[2], up[1] + 1, colors[2]);
                for (int side : new int[] {2, 4}) {
                    int[] r = f[side];
                    boolean frontRight = side == 2;
                    img.fill(frontRight ? r[2] - 1 : r[0], r[1], frontRight ? r[2] : r[0] + 1, r[3], colors[0]);
                    img.fill(frontRight ? r[0] + 1 : r[2] - 2, r[1], frontRight ? r[0] + 2 : r[2] - 1, r[3], colors[1]);
                    img.fill(frontRight ? r[0] : r[2] - 1, r[1], frontRight ? r[0] + 1 : r[2], r[3], colors[2]);
                }
                img.fill(front[0], front[1], front[2], front[3], hex(0x2A2A2E));
                img.fill(f[5][0], f[5][1], f[5][2], f[5][3], hex(0xD0707C));
            }
            case "saw_blade" -> {
                // Steel, lit along its back, with teeth cut into the other edge (clear texels: the blade is drawn cut out).
                solid(img, f, hex(0xD4DADF), hex(0x9AA3AB), hex(0x6E7780));
                for (int face = 0; face < 2; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        img.set(r[0], y, hex(face == 0 ? 0xEEF1F3 : 0x8A939B));
                        if ((y - r[1]) % 2 == 1) {
                            img.set(r[2] - 1, y, 0);
                        }
                    }
                }
                // No edge along the teeth.
                img.fill(f[4][0], f[4][1], f[4][2], f[4][3], 0);
            }
            case "saw_handle" -> {
                solid(img, f, hex(0xB07A42), hex(0x8E5E2E), hex(0x5E3C1A));
                int[] r = f[0];
                // The grip's hole, and a rivet where the blade is held.
                img.set((r[0] + r[2]) / 2, (r[1] + r[3]) / 2, hex(0x3A2410));
                img.set(r[0], r[1], hex(0xD8B45A));
                img.set(r[2] - 1, r[1], hex(0xD8B45A));
            }
            case "leaf", "leaf_stem", "leaf_tail", "leaf_front", "leaf_tip" -> {
                // Fresh green: lit along its upper edge, dark along its lower one, a pale midrib at one height through the
                // pieces of the blade, and veins off it on the big one.
                int rim = hex(0x5A9E36);
                int green = hex(0x8CCB50);
                int lit = hex(0xA8DC70);
                int rib = hex(0xD8F6A8);
                if (prop.name().equals("leaf_stem")) {
                    solid(img, f, hex(0xB4E07A), lit, green);
                    break;
                }
                solid(img, f, lit, green, rim);
                img.fill(f[5][0], f[5][1], f[5][2], f[5][3], hex(0x74B444));
                // The pieces hang at different heights: how far down each the midrib runs.
                double ribAt = switch (prop.name()) {
                    case "leaf_front" -> 0.35;
                    case "leaf_tail" -> 0.65;
                    case "leaf_tip" -> 0.9;
                    default -> 0.55;
                };
                for (int face : new int[] {2, 4}) {
                    int[] r = f[face];
                    int ribY = r[1] + (int) Math.round((r[3] - r[1] - 1) * ribAt);
                    img.fill(r[0], r[1], r[2], r[1] + 1, lit);
                    img.fill(r[0], r[3] - 1, r[2], r[3], rim);
                    img.fill(r[0], ribY, r[2], ribY + 1, rib);
                    if (!prop.name().equals("leaf")) {
                        continue;
                    }
                    // The front is the right end of one broad face and the left end of the other: veins lean to the rear.
                    int back = face == 2 ? -1 : 1;
                    int from = face == 2 ? r[2] - 1 : r[0];
                    for (int along = 1; along < r[2] - r[0] - 2; along += 3) {
                        int x = from + back * along;
                        for (int v = 1; v <= 3; v++) {
                            int vx = x + back * Math.min(v, 2);
                            if (ribY - v > r[1] && vx >= r[0] && vx < r[2]) {
                                img.set(vx, ribY - v, lit);
                            }
                            if (v <= 2 && ribY + v < r[3] - 1 && vx >= r[0] && vx < r[2]) {
                                img.set(vx, ribY + v, lit);
                            }
                        }
                    }
                }
            }
            case "rider", "rider_head" -> {
                solid(img, f, hex(0xB85E30), hex(0x8A3E1E), hex(0x5E2A14));
                if (prop.name().equals("rider_head")) {
                    img.set(front[0], front[1], hex(0x1E120C));
                    img.set(front[2] - 1, front[1], hex(0x1E120C));
                }
            }
            case "thorn" -> {
                solid(img, f, hex(0x5A2E14), hex(0x7A3A1A), hex(0x4A2410));
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][1], f[side][2], f[side][1] + 1, hex(0xC87A3A));
                }
            }
            case "cap", "cap_brim", "cap_pompom" -> {
                // Knitted: every other stitch a shade darker. A teal crown with a cream band, a cream brim and pompom.
                boolean teal = prop.name().equals("cap");
                int a = hex(teal ? 0x3AA89A : 0xF4EFE2);
                int b = hex(teal ? 0x2F9285 : 0xDDD5C2);
                solid(img, f, hex(teal ? 0x4CBCAE : 0xFFFFFF), a, hex(teal ? 0x1F6258 : 0xC4BAA6));
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            img.set(x, y, (x - r[0]) % 2 == 0 ? a : b);
                        }
                    }
                    if (teal && r[3] - r[1] > 1) {
                        img.fill(r[0], r[1], r[2], r[1] + 1, hex(0xF4EFE2));
                    }
                }
            }
            case "scarf", "scarf_end" -> {
                // Teal with a cream stripe every third stitch, along the way it is wound; a fringe on the flying end.
                int[] wool = {hex(0x3AA89A), hex(0x2F9285), hex(0xF4EFE2)};
                solid(img, f, wool[0], wool[1], hex(0x1F6258));
                boolean end = prop.name().equals("scarf_end");
                for (int face = 0; face < 6; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // Round the neck the stripes follow x on top and y on the sides; on the end they follow its length.
                            int along = end ? (face < 2 ? y - r[1] : x - r[0]) : (face < 2 ? x - r[0] : y - r[1]);
                            if (along % 3 == 2 && (face != 1 || end)) {
                                img.set(x, y, wool[2]);
                            }
                        }
                    }
                }
                if (end) {
                    img.fill(f[5][0], f[5][1], f[5][2], f[5][3], wool[2]);
                }
            }
            case "silk_ball" -> {
                // Wound thread: slanting lines round a pale ball.
                solid(img, f, hex(0xFFFFFF), hex(0xF4EFE2), hex(0xC4BAA6));
                for (int face = 0; face < 6; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            if ((x - r[0] + y - r[1]) % 3 == (face % 2 == 0 ? 0 : 1)) {
                                img.set(x, y, hex(face == 1 ? 0xB0A692 : 0xD3CAB6));
                            }
                        }
                    }
                }
            }
            case "needle" -> {
                // Wood with a red knob at the back end: the highest rows of the top, the left end of one side, the right of the other.
                solid(img, f, hex(0xE4C08A), hex(0xC89E62), hex(0x9A7442));
                int knob = hex(0xD8404A);
                img.fill(f[0][0], f[0][1], f[0][2], f[0][1] + 2, knob);
                img.fill(f[1][0], f[1][1], f[1][2], f[1][1] + 2, hex(0xA82A34));
                img.fill(f[2][0], f[2][1], f[2][0] + 2, f[2][3], knob);
                img.fill(f[4][2] - 2, f[4][1], f[4][2], f[4][3], knob);
                img.fill(f[5][0], f[5][1], f[5][2], f[5][3], knob);
            }
            case "patch" -> solid(img, f, hex(0x2A2A30), hex(0x141416), hex(0x0C0C0E));
            case "sun_brim", "sun_crown", "sun_top" -> {
                solid(img, f, hex(0xE4D3A2), hex(0xCDB982), hex(0x8E7A4E));
                if (prop.name().equals("sun_brim")) {
                    for (int side = 2; side < 6; side++) {
                        img.fill(f[side][0], f[side][1], f[side][2], f[side][3], hex(0xB7A26C));
                    }
                } else if (prop.name().equals("sun_crown")) {
                    // The band, and a seam up each side.
                    for (int side = 2; side < 6; side++) {
                        int[] r = f[side];
                        img.fill(r[0], r[3] - 1, r[2], r[3], hex(0x6E4A2A));
                        img.set((r[0] + r[2]) / 2, r[1], hex(0xA8945F));
                    }
                } else {
                    img.set((f[0][0] + f[0][2]) / 2, (f[0][1] + f[0][3]) / 2, hex(0xA8945F));
                }
            }
            case "hard_hat", "hard_peak", "hard_ridge" -> {
                solid(img, f, hex(0xFAD95A), hex(0xEDBE2E), hex(0x9A7414));
                for (int side = 2; side < 6; side++) {
                    img.fill(f[side][0], f[side][3] - 1, f[side][2], f[side][3], hex(0xC79620));
                }
                if (prop.name().equals("hard_hat")) {
                    img.set(f[2][0] + 1, f[2][1], hex(0xFFF0A8));
                    img.set(f[4][2] - 2, f[4][1], hex(0xFFF0A8));
                } else if (prop.name().equals("hard_ridge")) {
                    solid(img, f, hex(0xFFF0A8), hex(0xF5CF45), hex(0xC79620));
                }
            }
            case "lamp" -> {
                solid(img, f, hex(0x8E959C), hex(0x5E666E), hex(0x3A4047));
                img.fill(front[0], front[1], front[2], front[3], hex(0xFFE890));
                img.set(front[0], front[1], hex(0xFFFFFF));
                img.set(front[2] - 1, front[3] - 1, hex(0xE8B83A));
            }
            case "crown_band" -> {
                solid(img, f, 0, GOLD[3], 0);
                // Points: the upper edge is cut between them, each tipped with light; a darker rim below.
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    int h = r[3] - r[1];
                    for (int x = r[0]; x < r[2]; x++) {
                        int step = (x - r[0]) % 2;
                        if (h > 2 && step == 1) {
                            img.set(x, r[1], 0);
                        } else {
                            img.set(x, r[1], GOLD[4]);
                        }
                        img.set(x, r[3] - 1, GOLD[1]);
                    }
                }
            }
            case "crown_velvet" -> solid(img, f, hex(0xA8283C), hex(0x861E30), hex(0x5E1422));
            case "jewel" -> {
                solid(img, f, hex(0x9CF2E4), hex(0x3FC9BC), hex(0x1E7E7A));
                img.set(front[0], front[1], hex(0xE8FFFB));
            }
            case "vine" -> {
                solid(img, f, 0, hex(0x4C8A34), 0);
                for (int side = 2; side < 6; side++) {
                    for (int x = f[side][0]; x < f[side][2]; x += 2) {
                        img.set(x, f[side][1], hex(0x6FB24A));
                    }
                }
            }
            case "bloom0", "bloom1", "bloom2" -> {
                int[][] tones = {{0xFFFFFF, 0xEDE7D8, 0xF2C230}, {0xF59AB8, 0xD96A92, 0xFFE9A0}, {0x8EA8F0, 0x5F78D0, 0xFFE9A0}};
                int[] tone = tones[prop.name().charAt(5) - '0'];
                solid(img, f, hex(tone[0]), hex(tone[1]), hex(0x4C8A34));
                img.set((f[0][0] + f[0][2] - 1) / 2, (f[0][1] + f[0][3] - 1) / 2, hex(tone[2]));
            }
            case "pack", "pocket" -> {
                solid(img, f, hex(0x9A6A3A), hex(0x85572E), hex(0x54341A));
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    img.fill(r[0], r[3] - 1, r[2], r[3], hex(0x643F20));
                    img.fill(r[0], r[1], r[0] + 1, r[3], hex(0x6E4825));
                }
                if (prop.name().equals("pocket")) {
                    img.set((f[5][0] + f[5][2] - 1) / 2, f[5][1], hex(0xD8B45A));
                }
            }
            case "flap" -> {
                solid(img, f, hex(0xB07E48), hex(0x9A6A3A), hex(0x6E4825));
                int[] r = f[0];
                img.fill(r[0] + 1, r[1], r[0] + 2, r[3], hex(0x6A4426));
                img.fill(r[2] - 2, r[1], r[2] - 1, r[3], hex(0x6A4426));
            }
            case "bedroll" -> {
                solid(img, f, hex(0x7FA06A), hex(0x688A56), hex(0x4C6A3E));
                // Two ties round it, a curl on each end.
                for (int face : new int[] {0, 1, 3, 5}) {
                    int[] r = f[face];
                    int w = r[2] - r[0];
                    img.fill(r[0] + w / 4, r[1], r[0] + w / 4 + 1, r[3], hex(0x6A4426));
                    img.fill(r[2] - 1 - w / 4, r[1], r[2] - w / 4, r[3], hex(0x6A4426));
                }
                for (int face : new int[] {2, 4}) {
                    img.fill(f[face][0], f[face][1], f[face][2], f[face][3], hex(0x8FB27A));
                    img.set(f[face][0], f[face][1], hex(0x4C6A3E));
                }
            }
            case "sad_eye" -> {
                // Pale and wide, the pupils turned down; on a big face the tears stand along the lower lid.
                solid(img, f, hex(0xD8D2C4), hex(0xBDB6A8), hex(0x8CC6EC));
                int tall = front[3] - front[1];
                img.fill(front[0], front[1], front[2], front[3], hex(0xF4F0E6));
                int pupil = front[1] + (tall > 2 ? 1 : tall / 2);
                img.fill(front[0] + (front[2] - front[0] > 2 ? 1 : 0), pupil, front[2] - (front[2] - front[0] > 3 ? 1 : 0), pupil + 1, hex(0x1E1A20));
                if (tall > 2) {
                    img.fill(front[0], front[3] - 1, front[2], front[3], hex(0x8CC6EC));
                }
            }
            case "brow" -> solid(img, f, hex(0x3A2E28), hex(0x2A201C), hex(0x1A1412));
            case "tear" -> {
                solid(img, f, hex(0xB8E4FA), hex(0x7CC4F0), hex(0x4C9AD0));
                img.set(front[0], front[1], hex(0xE8F8FF));
            }
            case "stick" -> {
                solid(img, f, hex(0x9A7448), hex(0x7C5A34), hex(0x5A3E20));
                for (int face : new int[] {0, 3, 5}) {
                    int[] r = f[face];
                    for (int x = r[0] + 2; x < r[2]; x += 4) {
                        img.set(x, r[1], hex(0x5A3E20));
                    }
                }
            }
            case "knot" -> solid(img, f, hex(0xD4584A), hex(0xB03A32), hex(0x7A2420));
            case "cloth" -> {
                solid(img, f, hex(0xC84A40), hex(0xB23C34), hex(0x86282A));
                // Cream spots in a loose lattice, folds drawn up to the knot, shade where it hangs full.
                for (int face : new int[] {2, 3, 4, 5}) {
                    int[] r = f[face];
                    img.fill(r[0], r[3] - 1, r[2], r[3], hex(0x8E2E2C));
                    img.set((r[0] + r[2]) / 2, r[1], hex(0x8E2E2C));
                    img.set(r[0] + 1, r[1] + 1, hex(0xF2E4C8));
                    img.set(r[2] - 1, r[3] - 2, hex(0xF2E4C8));
                }
                img.set(f[0][0], f[0][1] + 1, hex(0xF2E4C8));
                img.set(f[0][2] - 1, f[0][3] - 1, hex(0xF2E4C8));
            }
            case "big_eye" -> {
                // Nearly black in a pale rim, a large white glint above, a warm reflection below.
                solid(img, f, hex(0xC9A06A), hex(0xA87E4C), hex(0x7E5C34));
                img.fill(front[0], front[1], front[2], front[3], hex(0x16120F));
                int mx = (front[0] + front[2] - 1) / 2;
                img.set(front[0], front[1], hex(0xFFFFFF));
                if (front[2] - front[0] > 2) {
                    img.set(front[0] + 1, front[1], hex(0xD8E6F0));
                }
                img.set(Math.min(front[2] - 1, mx + 1), front[3] - 1, hex(0x8A5A2E));
            }
            case "small_eye" -> {
                solid(img, f, hex(0x2C2622), hex(0x16120F), hex(0x0C0A08));
                for (int side : new int[] {2, 3, 4}) {
                    img.set(f[side][0], f[side][1], hex(0xE8EEF4));
                }
            }
            case "tuft" -> {
                solid(img, f, hex(0xF4E6C8), hex(0xDCC49A), hex(0xB08A58));
                for (int side = 2; side < 6; side++) {
                    img.set(f[side][0], f[side][1], hex(0xFFF6E0));
                }
            }
            case "palp" -> solid(img, f, hex(0xF4E6C8), hex(0xE6D2AA), hex(0xB08A58));
            default -> throw new IllegalStateException("No paint for the costume part " + prop.name());
        }
    }

    /**
     * entity/ant/marks/<step>_<caste>: a veteran's bands round the rear of the gaster, like its own tergites: one more a
     * step, bone at first and gold from the third; the last step adds a collar.
     */
    static void marks(String caste, int[][] thorax, int[][] head, int[][] gaster, int[][] round) {
        for (int step = 1; step <= 4; step++) {
            Img img = new Img(128, 64);
            boolean gold = step >= 3;
            int light = gold ? GOLD[4] : hex(0xF0E6CC);
            int main = gold ? GOLD[3] : hex(0xD6C8A4);
            int edge = gold ? GOLD[1] : hex(0x3A2E22);
            int length = gaster[0][3] - gaster[0][1];
            for (int i = 0; i < Math.min(3, step); i++) {
                int z = length - 2 - i * 3;
                // The rounding boxes of the gaster start one texel behind its front.
                ring(img, gaster, z, main, light);
                ring(img, gaster, z - 1, edge, edge);
                ring(img, round, z - 1, main, light);
                ring(img, round, z - 2, edge, edge);
            }
            if (step >= 4) {
                ring(img, thorax, 1, main, light);
                ring(img, thorax, 2, edge, edge);
            }
            img.save("entity/ant/marks/" + step + "_" + caste);
        }
    }

    /** A band round a body box, {@code z} texels behind its front: across its top (paler in the middle) and down both sides. */
    static void ring(Img img, int[][] faces, int z, int color, int sheen) {
        int[] top = faces[0];
        int row = top[3] - 1 - z;
        if (row < top[1] || row >= top[3]) {
            return;
        }
        int third = (top[2] - top[0]) / 3;
        img.fill(top[0], row, top[2], row + 1, color);
        img.fill(top[0] + third, row, top[2] - third, row + 1, sheen);
        // The front is the right end of one side face and the left end of the other.
        int west = faces[2][2] - 1 - z;
        int east = faces[4][0] + z;
        if (west >= faces[2][0]) {
            img.fill(west, faces[2][1], west + 1, faces[2][3], color);
        }
        if (east < faces[4][2]) {
            img.fill(east, faces[4][1], east + 1, faces[4][3], color);
        }
    }

    /** entity/ant/cart: planks, posts, iron-bound wheels (CartModel's layout). */
    static void cart() {
        Img img = new Img(64, 32);
        int[] wood = ramp(0x4E3419, 0x6B4924, 0x8A6233, 0xA67B45, 0xC09659);
        // Boards: the grain runs along each, a dark seam between two.
        board(img, 0, 0, 8, 1, 9, wood, true);
        board(img, 0, 10, 8, 3, 1, wood, false);
        board(img, 34, 0, 1, 3, 7, wood, false);
        board(img, 24, 10, 2, 5, 2, ramp(0x3E2812, 0x553819, 0x6B4924, 0x805A30, 0x966E40), false);
        board(img, 34, 10, 1, 1, 6, wood, false);
        board(img, 0, 14, 10, 1, 1, ramp(0x3A3F45, 0x4C535A, 0x646C74, 0x7E878F, 0x9AA3AB), false);
        board(img, 0, 16, 6, 2, 1, wood, false);
        // A wheel's bar: an iron tyre at both ends, a spoke between.
        int[][] wheel = faces(new Box("wheel", 0, 20, 1, 5.6, 2.3));
        solid(img, wheel, hex(0x7E878F), hex(0x5A626A), hex(0x434A51));
        for (int face = 2; face < 6; face++) {
            int[] r = wheel[face];
            img.fill(r[0], r[1] + 1, r[2], r[3] - 1, wood[1]);
            for (int y = r[1] + 1; y < r[3] - 1; y++) {
                img.set((r[0] + r[2] - 1) / 2, y, wood[3]);
            }
        }
        int[][] hub = faces(new Box("hub", 24, 18, 1.4, 1.4, 1.4));
        solid(img, hub, hex(0xC9A04A), hex(0xB0883A), hex(0x7E5E22));
        img.save("entity/ant/cart");
    }

    /** One wooden box: lit above, dark below, streaks along the grain and a seam every third line. */
    static void board(Img img, int u, int v, int w, int h, int d, int[] wood, boolean deep) {
        int[][] f = faces(new Box("board", u, v, w, h, d));
        for (int face = 0; face < 6; face++) {
            int[] r = f[face];
            int base = face == 0 ? 3 : face == 1 ? 1 : 2;
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    int line = deep && face < 2 ? x - r[0] : y - r[1];
                    int along = deep && face < 2 ? y : x;
                    int tone = base;
                    if (h >= 3 && face >= 2 && y == r[3] - 1 || deep && face < 2 && line % 3 == 2) {
                        tone = Math.max(0, base - 2);
                    } else if (h >= 3 && face >= 2 && y == r[1]) {
                        tone = base + 1;
                    } else if ((along * 5 + line * 3) % 11 < 3) {
                        tone = base + ((along + line) % 2 == 0 ? 1 : -1);
                    }
                    img.set(x, y, wood[Math.clamp(tone, 0, wood.length - 1)]);
                }
            }
        }
    }

    // --- Equipment worn by Guard Ants ---

    static final int[] VOID_SHELL = ramp(0x10081A, 0x281442, 0x46286E, 0x7850AA, 0xD6AAFF);
    static final int[] MEMBRANE = ramp(0x8E86C6, 0xAEBBDF, 0xCBD6EE, 0xE6ECF8, 0xFBFDFF);
    static final int[] DIAMOND = ramp(0x0E4F5C, 0x1A8793, 0x30BDC4, 0x74E4E0, 0xC6FAF4, 0xFFFFFF);
    static final int[] NETHERITE = ramp(0x1B1516, 0x31292A, 0x443A3B, 0x5A545A, 0x77737A);
    static final int[] END_ROD = ramp(0x8E8478, 0xB8AFA4, 0xDCD3C4, 0xF6EFE0, 0xFFFFFF);
    static final int[] REDSTONE = ramp(0x5A0A04, 0xAA0F01, 0xE01E0E, 0xFF5A3C, 0xFFC0A8);
    /** The orange of an ember in infernal chitin. */
    static final int EMBER = 0xFFEC7828;

    /** The six faces of a box with whole sizes, in the order of {@link #faces}. */
    static int[][] boxFaces(int u, int v, int w, int h, int d) {
        return faces(new Box("box", u, v, w, h, d));
    }

    /** Paints rows of letters into one face of a box, from its top left texel. */
    static void face(Img img, int[] rect, String[] rows, Object... pairs) {
        paint(img, rect[0], rect[1], rows, pairs);
    }

    /**
     * entity/ant/wings: two sheets of membrane on spars of void chitin, and the clamp and post that hold them
     * (WingsModel's layout). A sheet's first row is its hinge edge, its last the spar; its underside is its top again.
     */
    static void wings() {
        Img img = new Img(64, 16);
        Object[] colors = {'O', VOID_SHELL[0], 'S', VOID_SHELL[1], 's', VOID_SHELL[2], 'p', VOID_SHELL[3], 'P', VOID_SHELL[4],
                'v', MEMBRANE[0], 'c', MEMBRANE[1], 'b', MEMBRANE[2], 'a', MEMBRANE[3], 'w', MEMBRANE[4],
                'd', hex(0xA6D2DC), 'e', hex(0x9F96D2)};
        // One vein runs the length of each sheet, with a pale band between it and the spar; the ragged rear greens.
        String[] fore = {
                ".bc.cb.cd.....",
                "Sbbbcbbbcbbe..",
                "Svvvvvvvvvvbe.",
                ".SSaaaawaaaaab",
                "...SSSssssppp."};
        String[] hind = {
                ".bc.cd...",
                "Svvvvce..",
                "Saawaabe.",
                ".SSsspp.."};
        // Top, then the underside beside it.
        paint(img, 5, 0, fore, colors);
        paint(img, 19, 0, fore, colors);
        paint(img, 4, 8, hind, colors);
        paint(img, 13, 8, hind, colors);
        int[][] clamp = boxFaces(38, 0, 2, 1, 2);
        face(img, clamp[0], new String[] {"sp", "ss"}, colors);
        face(img, clamp[1], new String[] {"OO", "OO"}, colors);
        for (int side = 2; side < 6; side++) {
            face(img, clamp[side], new String[] {"sS"}, colors);
        }
        // A pale rivet on the outer end.
        face(img, clamp[4], new String[] {"SP"}, colors);
        int[][] post = boxFaces(46, 0, 1, 2, 1);
        face(img, post[0], new String[] {"p"}, colors);
        face(img, post[1], new String[] {"O"}, colors);
        for (int side = 2; side < 6; side++) {
            face(img, post[side], new String[] {"s", "S"}, colors);
        }
        img.save("entity/ant/wings");
    }

    /**
     * entity/ant/laser and laser_glow: a saddle and a gun body of void chitin, an end rod for a barrel, and a red cell
     * and emitter that shine (LaserModel's layout). Faces that lie against another box stay empty.
     */
    static void laser() {
        Img img = new Img(64, 16);
        Img glow = new Img(64, 16);
        Object[] colors = {'O', VOID_SHELL[0], 'S', VOID_SHELL[1], 's', VOID_SHELL[2], 'p', VOID_SHELL[3], 'P', VOID_SHELL[4],
                'q', END_ROD[0], 'r', END_ROD[1], 'R', END_ROD[2], 'W', END_ROD[3], 'w', END_ROD[4],
                'd', REDSTONE[1], 'D', REDSTONE[2], 'F', REDSTONE[3], 'f', REDSTONE[4]};
        // A top face's last row is its front; a left side reads rear to front, a right side front to rear.
        int[][] saddle = boxFaces(0, 0, 5, 2, 5);
        face(img, saddle[0], new String[] {"SssSS", "sppsS", "spsps", "sPpps", "SsssS"}, colors);
        face(img, saddle[1], new String[] {"OOOOO", "OSSSO", "OSSSO", "OSSSO", "OOOOO"}, colors);
        face(img, saddle[2], new String[] {"sppPs", "OSsSO"}, colors);
        face(img, saddle[4], new String[] {"sPpps", "OSsSO"}, colors);
        face(img, saddle[3], new String[] {"spPps", "OSSSO"}, colors);
        face(img, saddle[5], new String[] {"SsssS", "OSSSO"}, colors);
        int[][] neck = boxFaces(0, 7, 2, 1, 2);
        for (int side = 2; side < 6; side++) {
            face(img, neck[side], new String[] {"SO"}, colors);
        }
        // The body: a pale back, a seam before its front ring, a light at its rear.
        int[][] body = boxFaces(20, 0, 3, 3, 6);
        face(img, body[0], new String[] {"sps", "pSp", "pSs", "sSp", "pSs", "SsS"}, colors);
        face(img, body[1], new String[] {"OOO", "OSO", "OSO", "OSO", "OSO", "OOO"}, colors);
        face(img, body[2], new String[] {"spPpSp", "SspsOs", "OSSSOS"}, colors);
        face(img, body[4], new String[] {"pSpPps", "sOspsS", "SOSSSO"}, colors);
        face(img, body[3], new String[] {"sps", "sOs", "SSS"}, colors);
        face(img, body[5], new String[] {"sps", "SFS", "OSO"}, colors);
        int[][] cell = boxFaces(8, 7, 1, 1, 4);
        face(img, cell[0], new String[] {"D", "F", "f", "F"}, colors);
        face(img, cell[2], new String[] {"dDFD"}, colors);
        face(img, cell[4], new String[] {"DFDd"}, colors);
        face(img, cell[3], new String[] {"F"}, colors);
        face(img, cell[5], new String[] {"d"}, colors);
        // The barrel: lit above, grey below, one joint along it.
        int[][] barrel = boxFaces(38, 0, 2, 2, 4);
        face(img, barrel[0], new String[] {"wW", "RR", "wW", "wW"}, colors);
        face(img, barrel[1], new String[] {"rr", "qq", "rr", "rr"}, colors);
        face(img, barrel[2], new String[] {"WrWW", "RqRR"}, colors);
        face(img, barrel[4], new String[] {"WWrW", "RRqR"}, colors);
        int[][] collar = boxFaces(52, 0, 3, 3, 1);
        face(img, collar[0], new String[] {"pPp"}, colors);
        face(img, collar[1], new String[] {"OSO"}, colors);
        face(img, collar[2], new String[] {"p", "s", "S"}, colors);
        face(img, collar[4], new String[] {"p", "s", "S"}, colors);
        face(img, collar[3], new String[] {"sps", "pOs", "SsS"}, colors);
        face(img, collar[5], new String[] {"sps", "sOs", "SSS"}, colors);
        int[][] tip = boxFaces(52, 4, 2, 2, 1);
        face(img, tip[0], new String[] {"FF"}, colors);
        face(img, tip[1], new String[] {"dD"}, colors);
        face(img, tip[2], new String[] {"F", "D"}, colors);
        face(img, tip[4], new String[] {"F", "D"}, colors);
        face(img, tip[3], new String[] {"fF", "FD"}, colors);
        img.save("entity/ant/laser");
        // What shines: the cell, the emitter and the light at the body's rear. Deeper reds, so the glow adds up to red, not white.
        face(glow, cell[0], new String[] {"D", "D", "F", "D"}, colors);
        face(glow, cell[2], new String[] {"dDDD"}, colors);
        face(glow, cell[4], new String[] {"DDDd"}, colors);
        face(glow, cell[3], new String[] {"D"}, colors);
        face(glow, cell[5], new String[] {"d"}, colors);
        face(glow, tip[0], new String[] {"DF"}, colors);
        face(glow, tip[1], new String[] {"dd"}, colors);
        face(glow, tip[2], new String[] {"D", "d"}, colors);
        face(glow, tip[4], new String[] {"D", "d"}, colors);
        face(glow, tip[3], new String[] {"FD", "Dd"}, colors);
        face(glow, body[5], new String[] {"...", ".D."}, colors);
        glow.save("entity/ant/laser_glow");
    }

    /** entity/ant/jaws: a netherite cuff with an ember in it, and a diamond arm, hook and tooth (JawsModel's layout). */
    static void jaws() {
        Img img = new Img(32, 8);
        Object[] colors = {'k', NETHERITE[0], 'n', NETHERITE[1], 'N', NETHERITE[2], 'm', NETHERITE[3], 'M', NETHERITE[4],
                '0', DIAMOND[0], '1', DIAMOND[1], '2', DIAMOND[2], '3', DIAMOND[3], '4', DIAMOND[4], 'W', DIAMOND[5], 'e', EMBER};
        int[][] cuff = boxFaces(0, 0, 2, 2, 2);
        face(img, cuff[0], new String[] {"Nm", "mM"}, colors);
        face(img, cuff[1], new String[] {"kk", "kn"}, colors);
        for (int side = 2; side < 6; side++) {
            face(img, cuff[side], new String[] {"mN", "nk"}, colors);
        }
        face(img, cuff[3], new String[] {"Me", "nk"}, colors);
        // The diamond brightens from the cuff to the point.
        int[][] arm = boxFaces(8, 0, 1, 1, 2);
        face(img, arm[0], new String[] {"3", "4"}, colors);
        face(img, arm[1], new String[] {"0", "1"}, colors);
        face(img, arm[2], new String[] {"12"}, colors);
        face(img, arm[4], new String[] {"21"}, colors);
        face(img, arm[3], new String[] {"2"}, colors);
        face(img, arm[5], new String[] {"1"}, colors);
        int[][] hook = boxFaces(16, 0, 1, 1, 3);
        face(img, hook[0], new String[] {"3", "4", "W"}, colors);
        face(img, hook[1], new String[] {"1", "1", "2"}, colors);
        face(img, hook[2], new String[] {"223"}, colors);
        face(img, hook[4], new String[] {"322"}, colors);
        face(img, hook[3], new String[] {"4"}, colors);
        face(img, hook[5], new String[] {"1"}, colors);
        int[][] tooth = boxFaces(24, 0, 1, 1, 1);
        face(img, tooth[0], new String[] {"4"}, colors);
        face(img, tooth[1], new String[] {"1"}, colors);
        for (int side = 2; side < 6; side++) {
            face(img, tooth[side], new String[] {"3"}, colors);
        }
        img.save("entity/ant/jaws");
    }

    /** The companion gear's icons: lit from the top left, a dark outline of each thing's own colour. */
    static void wearIcons() {
        // Ant plates: the armor laid out as the ant wears it, seen from above: head, thorax and gaster plates on two straps,
        // feelers and legs showing. Each tier in the shapes of its gear.
        gear("chitin_ant_plates", GEAR_CHITIN,
                "...a........a...",
                "....a.5544.a....",
                ".....5W5443.....",
                "......5443......",
                "..a....Bb....a..",
                "...a.554433.a...",
                ".aaa5W544332aaa.",
                ".....443322.....",
                "...a...Bb...a...",
                "..a.55544433.a..",
                ".a.5W54444332.a.",
                ".a.1111111111.a.",
                "...5544433322...",
                "....11111111....",
                "....54433221....",
                "................");
        gear("hardened_chitin_ant_plates", GEAR_HARDENED,
                "...a........a...",
                "....a.5544.a....",
                ".....5B54B3.....",
                ".....544332.....",
                "..a....Bb....a..",
                "...a55544433a...",
                ".aaa5B5443B2aaa.",
                "....44433322....",
                "...a...Bb...a...",
                "..a5555444433a..",
                ".a.5B544433B2.a.",
                ".a.1111111111.a.",
                "...5B544433B2...",
                "...1111111111...",
                "...5544433322...",
                "................");
        gear("infernal_chitin_ant_plates", GEAR_INFERNAL,
                "...a.5....3.a...",
                "....a555443a....",
                ".....5W5443.....",
                "......5443......",
                "..a....Bb....a..",
                "...a.554433.a...",
                ".aaa5W544332aaa.",
                ".....44YG22.....",
                "...a...Bb...a...",
                "..a.55544433.a..",
                ".a55W544443322a.",
                ".a.1gG1YG1Gg1.a.",
                "...5544433322...",
                "....1gGYGg11....",
                "....54433221....",
                "................");
        gear("void_chitin_ant_plates", GEAR_VOID,
                "...+........+...",
                "....a.5544.a....",
                ".....5WGY43.....",
                "......5443......",
                "..a....Bb....a..",
                "5..a.554433.a..3",
                "54aa5W544332aa32",
                ".....443322.....",
                "...a...Bb...a...",
                "..a.55544433.a..",
                ".a.5W54444332.a.",
                ".a.1144433211.a.",
                "...5511gG1122...",
                "....55411322....",
                "......4332......",
                "................");
        icon("ant_hat_pirate", new String[] {
                "................",
                "................",
                "......gggg......",
                "....ggkkkkgg....",
                "..ggkkaaabkkgg..",
                ".gyakaawwwbkbcg.",
                ".gaabkwwwwwkbbg.",
                "gyaabkwkwkwkbbcg",
                "gaaabkwwwwwkbbcg",
                "gaabbbkwkwkbbbcg",
                "gabbbwkkkkkwbbcg",
                ".gybbbwwwwwbbcg.",
                ".ggyybbbbbbcygg.",
                "...gggyyyyggg...",
                "......gggg......",
                "................"},
                'k', hex(0x0F0F12), 'a', hex(0x3A3A44), 'b', hex(0x28282F), 'c', hex(0x1C1C21), 'w', hex(0xF2F0E6), 'g', hex(0xB98A22),
                'y', hex(0xE8C030));
        icon("ant_hat_explorer", new String[] {
                "................",
                "................",
                ".......oo.......",
                ".....oolloo.....",
                "....owllmmmo....",
                "...owllmmmmdo...",
                "...olllmmmmdo...",
                "..owllmmmmmddo..",
                "..ollmmmmmmddo..",
                "..osssssssssso..",
                ".otttttttttttto.",
                "owwllllmmmmmmddo",
                "ollmmmmmmmmmdddo",
                ".oodddddddddooo.",
                "...oooooooooo...",
                "................"},
                'o', hex(0x5E4C2A), 'w', hex(0xF4E8C4), 'l', hex(0xE4D3A2), 'm', hex(0xCDB982), 'd', hex(0xA8945F), 's', hex(0x6E4A2A),
                't', hex(0x4E3319));
        icon("ant_hat_miner", new String[] {
                "................",
                "................",
                "......oooo......",
                "....oowwllo.....",
                "...owllwlmmoo...",
                "..owllowlommdo..",
                "..ollmowlommdo..",
                ".owlmmogggommdo.",
                ".ollmogywgogmdo.",
                ".olmmogyyYgomdo.",
                ".olmmmogggommdo.",
                "owllmmmoooommddo",
                "ollmmmmmmmmmdddo",
                ".oddddddddddddo.",
                "..oooooooooooo..",
                "................"},
                'o', hex(0x5E450C), 'w', hex(0xFFF0A8), 'l', hex(0xFAD95A), 'm', hex(0xEDBE2E), 'd', hex(0xC79620), 'g', hex(0x5E666E),
                'y', hex(0xFFE890), 'Y', hex(0xE8B83A));
        icon("ant_hat_crown", new String[] {
                "................",
                "................",
                "................",
                "..o....oo....o..",
                ".owo..owlo..olo.",
                ".olo..ollo..omo.",
                ".owlooolmooolmo.",
                ".ollmvvlmvvlmmo.",
                ".olmmrvlmvrmmdo.",
                ".olmrrrmmrrrmdo.",
                ".owllllmmmmmddo.",
                ".olmjjmttmjjmdo.",
                ".olmjimtimjimdo.",
                ".odddddddddddno.",
                "..oooooooooooo..",
                "................"},
                'o', hex(0x4A330A), 'w', hex(0xFFF4BE), 'l', GOLD[4], 'm', GOLD[3], 'd', GOLD[2], 'n', GOLD[1], 'v', hex(0xA8283C), 'r', hex(0x861E30),
                'j', hex(0x8EA8F0), 'i', hex(0x5F78D0), 't', hex(0x3FC9BC));
        icon("ant_hat_chef", new String[] {
                "................",
                ".....ooo.ooo....",
                "...oowWwowwwo...",
                "..owWWwwwwwllo..",
                ".owWwwwlwwwlllo.",
                ".owwlwwlwwllwlo.",
                ".owwlwwlwwllldo.",
                "..owlwwlwwlldo..",
                "...olwwlwwldo...",
                "...owwwlwlldo...",
                "...owwwlwlldo...",
                "...odddddddno...",
                "...owWwwlllldo..",
                "...owwwwllldo...",
                "....oooooooo....",
                "................"},
                'o', hex(0x6A7280), 'W', hex(0xFFFFFF), 'w', hex(0xF4F6F6), 'l', hex(0xE0E5EA), 'd', hex(0xC2C9D2), 'n', hex(0x9AA3B0));
        icon("ant_hat_flower", new String[] {
                "................",
                "................",
                "......pp........",
                ".....pqyp.ww....",
                "..ww.gppgwwwy...",
                ".wywwGggGGwwg...",
                ".wwwgg..gGgGgbb.",
                "..wgG......gbcyb",
                ".gGg........gbbc",
                ".gG..........Gg.",
                "bbg..........gp.",
                "bycbG......gGpyp",
                "cbbgggG..Gggwwpp",
                "..cGggwwGgGwywg.",
                "....gwywwggwww..",
                ".....www........"},
                'g', hex(0x4C8A34), 'G', hex(0x6FB24A), 'p', hex(0xF59AB8), 'q', hex(0xD96A92), 'y', hex(0xF2C230), 'w', hex(0xFFFFFF), 'b', hex(0x8EA8F0),
                'c', hex(0x5F78D0));
        icon("ant_backpack", new String[] {
                "................",
                "..oooooooooooo..",
                ".oGggtgggtgGGGo.",
                ".ogGGtGGGtGggeo.",
                ".oeeeteeeteeeeo.",
                "..oooooooooooo..",
                "...owllllllmo...",
                "..owllllllmmmo..",
                "..ollsmmmsmmdo..",
                "..omdsdddsddno..",
                ".obobsbbbsbobbo.",
                ".obobkbbbkbobco.",
                ".obobbbyybbobco.",
                ".occocccccococo.",
                "..oooooooooooo..",
                "................"},
                'o', hex(0x3A2410), 'G', hex(0x8FB27A), 'g', hex(0x7FA06A), 'e', hex(0x55753F), 't', hex(0x6A4426), 'w', hex(0xC89658), 'l', hex(0xB07E48),
                'm', hex(0x9A6A3A), 'd', hex(0x85572E), 'n', hex(0x6E4825), 's', hex(0x5A3A1E), 'b', hex(0x8E5E33), 'c', hex(0x6E4825), 'k', hex(0xD8B45A),
                'y', hex(0xD8B45A));
        icon("ant_hat_party", new String[] {
                ".......YY.......",
                ".....OYWYyO.....",
                ".....OyYyqO.....",
                "......OooO......",
                "......oBpo......",
                "......oPro......",
                ".....oPppqo.....",
                ".....oPpyqo.....",
                "....oPpyyqco....",
                "....oPYyybco....",
                "...oPYyybbcro...",
                "...oYYybbbpro...",
                "..oYYybbbpprqo..",
                "..oYybbbpppqqo..",
                "...oooooooooo...",
                "................"},
                'o', hex(0x6E1448), 'O', hex(0x8E6A1A), 'W', hex(0xFFF7A8), 'Y', hex(0xFFE86A), 'y', hex(0xF4C430), 'q', hex(0xC8901E),
                'B', hex(0x7CDCF4), 'b', hex(0x34C0E8), 'c', hex(0x1E8EC0), 'P', hex(0xF472BC), 'p', hex(0xE0349A), 'r', hex(0xA81E72));
        // The cart: a plank box open at the top, one iron-rimmed wheel in front, the drawbar to the right.
        icon("ant_cart", new String[] {
                "................",
                "................",
                "..ooooooooooo...",
                ".owWLLlLLlLlmo..",
                ".oLdddddddddmo..",
                ".owWLLlLLllLmo..",
                ".olLllmllmlLdo..",
                ".odddddddddddooo",
                ".owLlOGGgOLlmLlo",
                ".omlOGdLdgOlmooo",
                ".oooGddLddgooo..",
                "...OGLLkLLxO....",
                "...OgddLddxO....",
                "....OgdLdxO.....",
                ".....OgxxO......",
                "......OOO......."},
                'o', hex(0x3E2812), 'O', hex(0x2E3238), 'w', hex(0xC09659), 'W', hex(0xD8B070), 'L', hex(0xB48A50), 'l', hex(0xA67B45), 'm', hex(0x8A6233),
                'd', hex(0x5A3C1C), 'G', hex(0xC4CCD4), 'g', hex(0x8E98A2), 'x', hex(0x5A636C), 'k', hex(0xC9A04A));
        equipmentIcons();
    }

    /** item/ant_wings, item/ant_laser and item/diamond_jaws: each as the ant wears it, in the colours of its worn texture. */
    static void equipmentIcons() {
        // The pair from behind, raised: long fore wings, short hind wings, one vein from each root, and the clamp that holds them.
        icon("ant_wings", new String[] {
                "................",
                "oo............oo",
                "oawo........oabo",
                "owaao......oaabo",
                "oaavao....oavabo",
                ".oavabo..obavbo.",
                ".obaVao..oaVaco.",
                "..oaVaboobaVbo..",
                "...obVVooVVco...",
                "....ooVsSVoo....",
                "..oooosPsSoooo..",
                ".oaavVSsSKVvabo.",
                ".obaacoSKocaaco.",
                "..obdo.KK.odco..",
                "...oo..OO..oo...",
                "................"},
                'o', hex(0x3F3E78), 'O', hex(0x1A0E2C), 'K', VOID_SHELL[1], 'S', VOID_SHELL[2], 's', VOID_SHELL[3], 'P', VOID_SHELL[4],
                'a', MEMBRANE[3], 'w', MEMBRANE[4], 'b', MEMBRANE[2], 'c', MEMBRANE[1], 'v', MEMBRANE[0], 'V', hex(0x6C68B0), 'd', hex(0xA6D2DC));
        // The gun from its side: saddle and neck, the body with its cell on top, the barrel, and the collar and emitter at its end.
        icon("ant_laser", new String[] {
                "................",
                "..xxxx..........",
                ".xDFfFx.........",
                ".oooooo.....oo..",
                "opPpSpo....oPpx.",
                "oppsSsokkkkkpsFx",
                "opssSsowWWRWssfx",
                "ossSOSoRRrqRsSDx",
                "oSSSOSokkkkkSSx.",
                ".oooooo....ooo..",
                "..oPso..........",
                "ooosSoooo.......",
                "opPpppssSo......",
                "osSooooSOo......",
                ".oo....oo.......",
                "................"},
                'o', hex(0x1A0E2C), 'O', VOID_SHELL[0], 'S', VOID_SHELL[1], 's', VOID_SHELL[2], 'p', VOID_SHELL[3], 'P', VOID_SHELL[4],
                'k', hex(0x5E564C), 'q', END_ROD[0], 'r', END_ROD[1], 'R', END_ROD[2], 'W', END_ROD[3], 'w', END_ROD[4],
                'x', REDSTONE[0], 'D', REDSTONE[2], 'F', REDSTONE[3], 'f', REDSTONE[4]);
        // The pincers from above, points up: netherite cuffs, a diamond arm out and a hook back in, a tooth inside each.
        icon("diamond_jaws", new String[] {
                "................",
                ".....o....o.....",
                "....oWo..o3o....",
                "...o44o..o32o...",
                ".o443o....o321o.",
                "o443o......o321o",
                "o43o........o21o",
                "o4332o....o2221o",
                "o43oo......oo21o",
                "o433o......o221o",
                ".o432o....o321o.",
                ".o4322o..o2221o.",
                "..o332kkkk221o..",
                "...okMmNmNnko...",
                "...okmNeenNko...",
                "....okkkkkko...."},
                'o', DIAMOND[0], '1', DIAMOND[1], '2', DIAMOND[2], '3', DIAMOND[3], '4', DIAMOND[4], 'W', DIAMOND[5],
                'k', NETHERITE[0], 'n', NETHERITE[1], 'N', NETHERITE[2], 'm', NETHERITE[3], 'M', NETHERITE[4], 'e', EMBER);
    }

    static void icon(String name, String[] rows, Object... colors) {
        Img img = item();
        paint(img, 0, 0, rows, colors);
        img.save("item/" + name);
    }

    // --- Companions: the second set of hats, wizard to halo ---

    /** The second set of hats a Guard Ant can wear: the wear's parts (CostumeParts.MORE_HATS) and the texture's name. */
    static final String[][] MORE_HATS = {{"wear_wizard", "wizard"}, {"wear_cowboy", "cowboy"}, {"wear_top_hat", "top_hat"}, {"wear_viking", "viking"},
            {"wear_winter", "winter"}, {"wear_propeller", "propeller"}, {"wear_straw", "straw"}, {"wear_detective", "detective"},
            {"wear_jester", "jester"}, {"wear_halo", "halo"}, {"wear_halo_glow", "halo_glow"}};

    static final int[] HAT_INDIGO = ramp(0x17123E, 0x272068, 0x3B3398, 0x554EC2, 0x8680E8);
    static final int[] HAT_LEATHER = ramp(0x47290F, 0x6B411D, 0x905E2D, 0xB37E44, 0xD5A869);
    static final int[] HAT_SILK = ramp(0x07070B, 0x15151D, 0x252531, 0x3B3B4E, 0x6C6C88);
    static final int[] HAT_CRIMSON = ramp(0x520B18, 0x851626, 0xB42537, 0xD64558, 0xF28A92);
    static final int[] HAT_IRON = ramp(0x282D34, 0x474F59, 0x6B7581, 0x95A0AC, 0xC9D1D9);
    static final int[] HAT_BRASS = ramp(0x55380E, 0x86601E, 0xB5872E, 0xDAB24E, 0xF4DC8C);
    static final int[] HAT_HORN = ramp(0x6A5638, 0x97815D, 0xC2AE88, 0xE3D5B3, 0xF8F0DC);
    static final int[] HAT_RED = ramp(0x5C0D12, 0x8E191D, 0xBA2829, 0xDB4B3F, 0xF28068);
    static final int[] HAT_CREAM = ramp(0x8C846F, 0xB7AD96, 0xDBD3BE, 0xF3EDDF, 0xFFFFFF);
    static final int[] HAT_BLUE = ramp(0x0E2466, 0x1A40A2, 0x2E64D4, 0x5890EE, 0x9AC4FF);
    static final int[] HAT_YELLOW = ramp(0x86660A, 0xBC9612, 0xE9C522, 0xFFE352, 0xFFF4A4);
    static final int[] HAT_GREEN = ramp(0x0C4A22, 0x187A38, 0x2AA852, 0x56D078, 0x9CECAA);
    static final int[] HAT_STRAW = ramp(0x866620, 0xB58E36, 0xD6B354, 0xEFD27C, 0xFCEEB0);
    static final int[] HAT_TWEED = ramp(0x3A291A, 0x5B432E, 0x7E6248, 0xA18569, 0xC5AD91);
    static final int[] HAT_RIBBON = ramp(0x1E120A, 0x382212, 0x56361E, 0x7A5230, 0xA2764C);
    static final int[] HAT_RUST = ramp(0x4A1A0C, 0x742A14, 0x9C4020, 0xC25E34, 0xE08A58);
    static final int[] HAT_PURPLE = ramp(0x2A0D4A, 0x461A7A, 0x682AAC, 0x914ED6, 0xBE8AF2);
    static final int[] HAT_HALO = ramp(0xB07C1E, 0xDCA830, 0xF4CC48, 0xFFE87C, 0xFFFAD2);
    static final int[] HAT_TAN = ramp(0x70501F, 0x987336, 0xBC9650, 0xD9B872, 0xEFD9A2);
    /** The halo's light: a pale veil you see through, the whole of the light's texture. */
    static final int HALO_LIGHT = 0x48FFE98A;

    /** entity/ant/wear/<hat>_<caste> for the second set of hats: a texture each, all of it the hat's own parts. */
    static void moreHats() {
        for (String caste : new String[] {"worker", "soldier", "queen"}) {
            for (String[] hat : MORE_HATS) {
                Img img = new Img(128, 64);
                for (Prop prop : costumeProps(hat[0], caste)) {
                    int[][] f = faces(new Box(prop.name(), prop.u(), prop.v(), prop.w(), prop.h(), prop.d()));
                    if (hat[0].equals("wear_halo_glow")) {
                        for (int[] face : f) {
                            img.fill(face[0], face[1], face[2], face[3], HALO_LIGHT);
                        }
                    } else {
                        hatPart(img, prop.name(), f, hat[1].hashCode());
                    }
                }
                img.save("entity/ant/wear/" + hat[1] + "_" + caste);
            }
        }
    }

    /** One texel of a hat: tone {@code t} of its ramp (0 dark to 4 light), a little uneven. */
    static void hatTone(Img img, int x, int y, int[] ramp, double t, int salt) {
        img.set(x, y, shell(ramp, t + grain(x, y, salt)));
    }

    /**
     * Shades a box of a hat as cloth: its top paler in the middle, its sides paler up than down and darker at their
     * ends, its underside dark. {@code lift} moves every tone.
     */
    static void felt(Img img, int[][] f, int[] ramp, double lift, int salt) {
        for (int face = 0; face < 6; face++) {
            int[] r = f[face];
            int w = r[2] - r[0];
            int h = r[3] - r[1];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    double t;
                    if (face == 0) {
                        double dx = w <= 2 ? 0 : Math.abs(x - r[0] - (w - 1) / 2.0) / ((w - 1) / 2.0);
                        double dy = h <= 2 ? 0 : Math.abs(y - r[1] - (h - 1) / 2.0) / ((h - 1) / 2.0);
                        t = 3.4 - 0.8 * Math.max(dx, dy);
                    } else if (face == 1) {
                        t = 0.8;
                    } else {
                        double down = h <= 1 ? 0.45 : (y - r[1]) / (double) (h - 1);
                        t = 3.1 - 1.6 * down;
                        if (w > 2 && (x == r[0] || x == r[2] - 1)) {
                            t -= 0.45;
                        }
                    }
                    hatTone(img, x, y, ramp, t + lift, salt);
                }
            }
        }
    }

    /** A row round a box's four sides, counted up from their lower edge: a band or a rim. */
    static void hatBand(Img img, int[][] f, int up, int[] ramp, double t, int salt) {
        for (int side = 2; side < 6; side++) {
            int[] r = f[side];
            int y = r[3] - 1 - up;
            if (y < r[1]) {
                continue;
            }
            for (int x = r[0]; x < r[2]; x++) {
                boolean end = r[2] - r[0] > 2 && (x == r[0] || x == r[2] - 1);
                hatTone(img, x, y, ramp, t - (end ? 0.5 : 0), salt);
            }
        }
    }

    /** Knitting: each stitch a column, every other one a shade deeper. */
    static void knit(Img img, int[][] f, int[] ramp, double lift, int salt) {
        felt(img, f, ramp, lift, salt);
        for (int face = 0; face < 6; face++) {
            int[] r = f[face];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    if ((x - r[0]) % 2 == 1) {
                        img.set(x, y, lerp(img.get(x, y), ramp[0], 0.22));
                    }
                }
            }
        }
    }

    /** Paints one part of a hat of the second set, by its name. Rows of a top face run from the rear to the front. */
    static void hatPart(Img img, String name, int[][] f, int salt) {
        int[] top = f[0];
        int[] front = f[3];
        int w = top[2] - top[0];
        int d = top[3] - top[1];
        switch (name) {
            // --- Wizard: indigo felt, a gold band with a buckle, stars up the cone and one at its point ---
            case "wiz_brim", "wiz_brim_front" -> {
                felt(img, f, HAT_INDIGO, -0.3, salt);
                if (name.equals("wiz_brim")) {
                    // The rim catches the light.
                    for (int x = top[0]; x < top[2]; x++) {
                        hatTone(img, x, top[1], HAT_INDIGO, 3.4, salt);
                        hatTone(img, x, top[3] - 1, HAT_INDIGO, 3.4, salt);
                    }
                    for (int y = top[1]; y < top[3]; y++) {
                        hatTone(img, top[0], y, HAT_INDIGO, 3.4, salt);
                        hatTone(img, top[2] - 1, y, HAT_INDIGO, 3.4, salt);
                    }
                    roundBrim(img, f, 1);
                }
            }
            case "wiz_cone", "wiz_cone_mid", "wiz_bend", "wiz_tip" -> {
                felt(img, f, HAT_INDIGO, name.equals("wiz_cone") ? 0 : name.equals("wiz_cone_mid") ? 0.2 : 0.45, salt);
                if (name.equals("wiz_cone")) {
                    hatBand(img, f, 0, GOLD, 2.6, salt);
                    img.set((front[0] + front[2] - 1) / 2, front[3] - 1, GOLD[4]);
                    if ((front[2] - front[0]) % 2 == 0) {
                        img.set((front[0] + front[2]) / 2, front[3] - 1, GOLD[4]);
                    }
                }
                if (name.equals("wiz_tip")) {
                    // A gold star at the very point.
                    img.fill(top[0], top[1], top[2], top[3], GOLD[4]);
                    hatBand(img, f, f[2][3] - f[2][1] - 1, GOLD, 3.4, salt);
                } else {
                    // Stars: one to a side, each at its own height.
                    double[][] spots = {{0.75, 0.2}, {0.2, 0.0}, {0.3, 0.5}, {0.8, 0.0}};
                    for (int side = 2; side < 6; side++) {
                        int[] r = f[side];
                        int rows = r[3] - r[1] - (name.equals("wiz_cone") ? 1 : 0);
                        double[] spot = spots[(side + name.length()) % 4];
                        if (rows > 0 && r[2] - r[0] > 1) {
                            img.set(r[0] + (int) Math.round(spot[0] * (r[2] - r[0] - 1)), r[1] + (int) Math.round(spot[1] * (rows - 1)), GOLD[4]);
                        }
                    }
                }
            }
            // --- Cowboy: tan leather, a dark band with studs and a silver star ---
            case "cow_brim", "cow_brim_front", "cow_curl" -> {
                felt(img, f, HAT_LEATHER, name.equals("cow_curl") ? 0.2 : -0.2, salt);
                if (!name.equals("cow_brim_front")) {
                    // A line of stitches inside the outer edge, and the edge itself worn pale.
                    for (int y = top[1]; y < top[3]; y++) {
                        for (int x = top[0]; x < top[2]; x++) {
                            boolean edge = x == top[0] || x == top[2] - 1 || y == top[1] || y == top[3] - 1;
                            boolean inner = !edge && (x == top[0] + 1 || x == top[2] - 2 || y == top[1] + 1 || y == top[3] - 2);
                            if (edge) {
                                hatTone(img, x, y, HAT_LEATHER, 3.5, salt);
                            } else if (inner && (x + y) % 2 == 0 && w > 4 && d > 3) {
                                hatTone(img, x, y, HAT_LEATHER, 1.2, salt);
                            }
                        }
                    }
                }
            }
            case "cow_crown", "cow_ridge" -> {
                felt(img, f, HAT_LEATHER, name.equals("cow_ridge") ? 0.5 : 0.1, salt);
                if (name.equals("cow_crown")) {
                    hatBand(img, f, 0, HAT_RIBBON, 1.2, salt);
                    for (int side = 2; side < 6; side++) {
                        for (int x = f[side][0] + 1; x < f[side][2]; x += 2) {
                            img.set(x, f[side][3] - 1, HAT_BRASS[3]);
                        }
                    }
                    img.set((front[0] + front[2] - 1) / 2, front[3] - 1, hex(0xE8EEF2));
                    // The pinch between the two ridges is in shadow.
                    for (int y = top[1]; y < top[3]; y++) {
                        for (int x = top[0] + 1; x < top[2] - 1; x++) {
                            hatTone(img, x, y, HAT_LEATHER, 1.6, salt);
                        }
                    }
                }
            }
            // --- Top hat: black silk with a sheen down one side of the front, a crimson band ---
            case "top_brim", "top_brim_front", "top_crown", "top_lid" -> {
                felt(img, f, HAT_SILK, name.equals("top_lid") ? 0.3 : 0, salt);
                if (name.equals("top_crown")) {
                    for (int side = 2; side < 6; side++) {
                        int[] r = f[side];
                        int sheen = r[0] + (r[2] - r[0]) / 3;
                        for (int y = r[1]; y < r[3]; y++) {
                            hatTone(img, sheen, y, HAT_SILK, 3.9 - 1.2 * (y - r[1]) / Math.max(1.0, r[3] - r[1] - 1), salt);
                        }
                    }
                    int rows = Math.max(1, (front[3] - front[1]) / 4);
                    for (int up = 0; up < rows; up++) {
                        hatBand(img, f, up, HAT_CRIMSON, up == rows - 1 ? 2.8 : 1.8, salt);
                    }
                } else if (name.equals("top_lid")) {
                    // The lid's rim is bright; its middle sinks.
                    for (int y = top[1] + 1; y < top[3] - 1; y++) {
                        for (int x = top[0] + 1; x < top[2] - 1; x++) {
                            hatTone(img, x, y, HAT_SILK, 1.8, salt);
                        }
                    }
                } else if (name.equals("top_brim")) {
                    for (int x = top[0]; x < top[2]; x++) {
                        hatTone(img, x, top[1], HAT_SILK, 3.6, salt);
                        hatTone(img, x, top[3] - 1, HAT_SILK, 3.6, salt);
                    }
                    for (int y = top[1]; y < top[3]; y++) {
                        hatTone(img, top[0], y, HAT_SILK, 3.6, salt);
                        hatTone(img, top[2] - 1, y, HAT_SILK, 3.6, salt);
                    }
                    roundBrim(img, f, 1);
                }
            }
            // --- Viking: an iron cap with a brass rim, crest and nose guard, horns of pale bone ---
            case "vik_cap", "vik_dome" -> {
                felt(img, f, HAT_IRON, name.equals("vik_dome") ? 0.4 : 0, salt);
                // The crest runs from front to rear over the top.
                int mid = (top[0] + top[2] - 1) / 2;
                for (int y = top[1]; y < top[3]; y++) {
                    hatTone(img, mid, y, HAT_BRASS, 3.3, salt);
                    if (w % 2 == 0) {
                        hatTone(img, mid + 1, y, HAT_BRASS, 2.7, salt);
                    }
                }
                for (int side : new int[] {3, 5}) {
                    int[] r = f[side];
                    int x = (r[0] + r[2] - 1) / 2;
                    for (int y = r[1]; y < r[3]; y++) {
                        hatTone(img, x, y, HAT_BRASS, 3.0 - (y - r[1]) * 0.5, salt);
                        if ((r[2] - r[0]) % 2 == 0) {
                            hatTone(img, x + 1, y, HAT_BRASS, 2.5 - (y - r[1]) * 0.5, salt);
                        }
                    }
                }
                if (name.equals("vik_cap")) {
                    hatBand(img, f, 0, HAT_BRASS, 2.2, salt);
                    // Rivets along the rim.
                    for (int side = 2; side < 6; side++) {
                        for (int x = f[side][0] + 1; x < f[side][2]; x += 2) {
                            img.set(x, f[side][3] - 1, HAT_BRASS[4]);
                        }
                    }
                }
            }
            case "vik_bridge", "vik_nose" -> {
                felt(img, f, HAT_BRASS, 0, salt);
                if (name.equals("vik_nose")) {
                    img.set(front[0], front[1], HAT_BRASS[4]);
                }
            }
            case "vik_horn_l", "vik_horn_r", "vik_horn_tip_l", "vik_horn_tip_r" -> {
                boolean tip = name.contains("tip");
                // Bone that pales to its point; a brass ring where the horn leaves the cap. The cap's side is the left end
                // of the right horn's front and top, and the right end of the left horn's.
                boolean right = name.endsWith("_r");
                felt(img, f, HAT_HORN, tip ? 0.3 : -0.3, salt);
                for (int face : new int[] {0, 1, 3, 5}) {
                    int[] r = f[face];
                    int len = r[2] - r[0];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // The back face runs the other way.
                            int along = right == (face != 5) ? x - r[0] : r[2] - 1 - x;
                            if (!tip && along == 0) {
                                hatTone(img, x, y, HAT_BRASS, face == 1 ? 1.0 : 2.8, salt);
                            } else if (tip && along == len - 1) {
                                hatTone(img, x, y, HAT_HORN, face == 1 ? 2.6 : 4.0, salt);
                            } else if (!tip && along == 1 && len > 2) {
                                hatTone(img, x, y, HAT_HORN, face == 1 ? 0.2 : 1.2, salt);
                            }
                        }
                    }
                }
            }
            // --- Winter: red knitting with a pale zigzag, a pale cuff, a white pompom and bobbles ---
            case "win_cuff" -> {
                knit(img, f, HAT_CREAM, 0, salt);
                hatBand(img, f, 0, HAT_CREAM, 1.3, salt);
            }
            case "win_cap", "win_top" -> {
                knit(img, f, HAT_RED, name.equals("win_top") ? 0.3 : 0, salt);
                if (name.equals("win_cap")) {
                    // The zigzag: the lowest rows of each side, stitch by stitch.
                    for (int side = 2; side < 6; side++) {
                        int[] r = f[side];
                        int rows = r[3] - r[1];
                        for (int x = r[0]; x < r[2]; x++) {
                            int step = (x - r[0]) % 2;
                            if (rows >= 3) {
                                hatTone(img, x, r[3] - 1 - step, HAT_CREAM, 3.2, salt);
                            } else if (step == 0) {
                                hatTone(img, x, r[3] - 1, HAT_CREAM, 3.2, salt);
                            }
                        }
                    }
                }
            }
            case "win_pom" -> {
                felt(img, f, HAT_CREAM, 0.6, salt);
                // Tufts: darker flecks, never two together.
                for (int face = 0; face < 6; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            if ((x + y) % 2 == 0 && hash(x, y, salt) % 3 == 0) {
                                hatTone(img, x, y, HAT_CREAM, 1.6, salt);
                            }
                        }
                    }
                }
            }
            // --- Propeller cap: four panels, a red bill, a red propeller on a yellow stalk ---
            case "prop_cap", "prop_dome" -> {
                // Front left red, front right blue, rear right yellow, rear left green, seen from above.
                int[][] panel = {HAT_RED, HAT_BLUE, HAT_YELLOW, HAT_GREEN};
                felt(img, f, HAT_RED, name.equals("prop_dome") ? 0.3 : 0, salt);
                for (int face = 0; face < 6; face++) {
                    int[] r = f[face];
                    int fw = r[2] - r[0];
                    int fh = r[3] - r[1];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            boolean leftHalf = x - r[0] < (fw + 1) / 2;
                            int[] colour = switch (face) {
                                case 0, 1 -> y - r[1] >= fh / 2 ? (leftHalf ? panel[0] : panel[1]) : (leftHalf ? panel[3] : panel[2]);
                                case 3 -> leftHalf ? panel[0] : panel[1];
                                case 4 -> leftHalf ? panel[1] : panel[2];
                                case 5 -> leftHalf ? panel[2] : panel[3];
                                default -> leftHalf ? panel[3] : panel[0];
                            };
                            double t;
                            if (face == 0) {
                                t = name.equals("prop_dome") ? 3.5 : 3.0;
                            } else if (face == 1) {
                                t = 0.8;
                            } else {
                                t = 3.0 - 1.5 * (fh <= 1 ? 0.4 : (y - r[1]) / (double) (fh - 1));
                            }
                            hatTone(img, x, y, colour, t, salt);
                        }
                    }
                }
            }
            case "prop_bill" -> felt(img, f, HAT_RED, 0.1, salt);
            case "prop_stalk", "prop_hub" -> felt(img, f, HAT_YELLOW, name.equals("prop_hub") ? 0.6 : -0.2, salt);
            case "propeller" -> {
                felt(img, f, HAT_RED, 0.2, salt);
                // Each blade pales to its tip; the middle is the dark of the hub's shadow.
                for (int face : new int[] {0, 1, 3, 5}) {
                    int[] r = f[face];
                    int len = r[2] - r[0];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            double out = Math.abs(x - r[0] - (len - 1) / 2.0) / ((len - 1) / 2.0);
                            hatTone(img, x, y, HAT_RED, (face == 1 ? 0.6 : 1.6) + 2.4 * out, salt);
                        }
                    }
                }
            }
            // --- Straw hat: rings of plaited straw, a frayed rim, a blue ribbon ---
            case "straw_brim", "straw_brim_front" -> {
                felt(img, f, HAT_STRAW, 0, salt);
                for (int face = 0; face < 2; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // The plait goes round the crown: ring after ring, pale and deep.
                            int ring = Math.min(Math.min(x - r[0], r[2] - 1 - x), Math.min(y - r[1], r[3] - 1 - y));
                            double t = (face == 0 ? 3.0 : 1.2) - (ring % 2 == 0 ? 0 : 0.9);
                            if (ring == 0) {
                                // Loose ends along the rim.
                                t = (face == 0 ? 3.8 : 1.6) - ((x + y) % 2 == 0 ? 0 : 1.5);
                            }
                            hatTone(img, x, y, HAT_STRAW, t, salt);
                        }
                    }
                }
                if (name.equals("straw_brim")) {
                    roundBrim(img, f, 2);
                }
            }
            case "straw_crown", "straw_top" -> {
                felt(img, f, HAT_STRAW, name.equals("straw_top") ? 0.4 : 0.1, salt);
                if (name.equals("straw_crown")) {
                    // Plaits lie in rows; the ribbon is the lowest of them.
                    for (int side = 2; side < 6; side++) {
                        int[] r = f[side];
                        for (int y = r[1]; y < r[3]; y++) {
                            for (int x = r[0]; x < r[2]; x++) {
                                if ((x + y) % 2 == 0) {
                                    img.set(x, y, lerp(img.get(x, y), HAT_STRAW[0], 0.25));
                                }
                            }
                        }
                    }
                    hatBand(img, f, 0, HAT_BLUE, 2.2, salt);
                    if (front[3] - front[1] >= 3) {
                        hatBand(img, f, 1, HAT_BLUE, 3.2, salt);
                    }
                }
            }
            // --- Detective: a deerstalker of brown check, its flaps tied up with a dark bow ---
            case "deer_cap", "deer_top", "deer_bill", "deer_bill_back", "deer_flap" -> {
                boolean flap = name.equals("deer_flap");
                int[] cloth = HAT_TAN;
                felt(img, f, cloth, flap ? 0.5 : name.equals("deer_top") ? 0.3 : 0, salt);
                for (int face = 0; face < 6; face++) {
                    if (face == 1) {
                        continue;
                    }
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // The check: squares of two texels, every other one brown.
                            if (((x - r[0]) / 2 + (y - r[1]) / 2 + (flap ? 1 : 0)) % 2 == 1) {
                                img.set(x, y, lerp(img.get(x, y), HAT_TWEED[0], 0.7));
                            }
                        }
                    }
                }
                if (flap) {
                    // The flap's edge is bound.
                    hatBand(img, f, 0, HAT_TWEED, 0.4, salt);
                }
            }
            case "deer_bow" -> {
                felt(img, f, HAT_RUST, 0.4, salt);
                // The knot in the middle, a loop to each side.
                for (int face : new int[] {0, 3, 5}) {
                    int[] r = f[face];
                    int mid = (r[0] + r[2] - 1) / 2;
                    for (int y = r[1]; y < r[3]; y++) {
                        hatTone(img, mid, y, HAT_RUST, 1.0, salt);
                        if ((r[2] - r[0]) % 2 == 0) {
                            hatTone(img, mid + 1, y, HAT_RUST, 1.0, salt);
                        }
                    }
                }
            }
            // --- Jester: one half purple and one green, gold trim and bells ---
            case "jest_band" -> {
                felt(img, f, GOLD, 0, salt);
                // Points of the two halves' colours hang into the gold: purple on the left, green on the right.
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    int fw = r[2] - r[0];
                    for (int x = r[0]; x < r[2]; x++) {
                        boolean right = side == 4 || side == 3 && x - r[0] >= (fw + 1) / 2 || side == 5 && x - r[0] < fw / 2;
                        if ((x - r[0]) % 2 == 1) {
                            hatTone(img, x, r[3] - 1, right ? HAT_GREEN : HAT_PURPLE, 2.6, salt);
                        } else {
                            hatTone(img, x, r[3] - 1, GOLD, 3.4, salt);
                        }
                    }
                }
            }
            case "jest_cap" -> {
                felt(img, f, HAT_PURPLE, 0, salt);
                for (int face : new int[] {0, 3, 5}) {
                    int[] r = f[face];
                    int fw = r[2] - r[0];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // The right half, which is the back face's left.
                            boolean right = face == 5 ? x - r[0] < fw / 2 : x - r[0] >= (fw + 1) / 2;
                            if (right) {
                                img.set(x, y, shell(HAT_GREEN, face == 0 ? 3.0 : 2.4));
                            }
                        }
                    }
                }
                felt(img, new int[][] {f[4], f[4], f[4], f[4], f[4], f[4]}, HAT_GREEN, 0, salt);
            }
            case "jest_horn_l", "jest_tail_l" -> {
                felt(img, f, HAT_PURPLE, name.startsWith("jest_tail") ? 0.3 : 0, salt);
                hatBand(img, f, 0, GOLD, 2.8, salt);
            }
            case "jest_horn_r", "jest_tail_r" -> {
                felt(img, f, HAT_GREEN, name.startsWith("jest_tail") ? 0.3 : 0, salt);
                hatBand(img, f, 0, GOLD, 2.8, salt);
            }
            case "jest_bell" -> {
                felt(img, f, GOLD, 0.1, salt);
                for (int side = 2; side < 6; side++) {
                    int[] r = f[side];
                    // A glint above, the slit below.
                    img.set(r[0], r[1], hex(0xFFF8D0));
                    img.set((r[0] + r[2] - 1) / 2, r[3] - 1, GOLD[0]);
                }
                img.set(top[0], top[1], hex(0xFFF8D0));
            }
            // --- Halo: a ring of pale gold ---
            case "halo_bar", "halo_side" -> {
                for (int face = 0; face < 6; face++) {
                    int[] r = f[face];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            hatTone(img, x, y, HAT_HALO, face == 0 ? 3.2 : face == 1 ? 1.2 : 2.2, salt);
                        }
                    }
                }
                // A white glint on each bar.
                img.set(top[0] + (top[2] - top[0]) / 3, top[1], HAT_HALO[4]);
            }
            default -> throw new IllegalStateException("No paint for the hat part " + name);
        }
    }

    /**
     * Rounds a brim: the texels nearest each corner are cut away, on top, underneath and at the ends of the rim. The cut
     * counts from each corner, so it is the same whichever way a face runs.
     */
    static void roundBrim(Img img, int[][] f, int cut) {
        for (int face = 0; face < 2; face++) {
            int[] r = f[face];
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    if (Math.min(x - r[0], r[2] - 1 - x) + Math.min(y - r[1], r[3] - 1 - y) < cut) {
                        img.set(x, y, 0);
                    }
                }
            }
        }
        for (int side = 2; side < 6; side++) {
            int[] r = f[side];
            img.fill(r[0], r[1], r[0] + cut, r[3], 0);
            img.fill(r[2] - cut, r[1], r[2], r[3], 0);
        }
    }

    /** The second set of hats' icons: each hat as it sits on a head, lit from the top left, outlined in its own dark. */
    static void moreHatIcons() {
        // A cone that bends over to a gold star, stars up its side, a buckled band, a round brim.
        icon("ant_hat_wizard", new String[] {
                "................",
                ".........ooo....",
                ".......oo432o...",
                "......o4332o1o..",
                "......o432o.oYo.",
                ".....o4Y32o..o..",
                ".....o43321o....",
                "....o433Y21o....",
                "....o4332221o...",
                "...ogGYYGGggo...",
                ".o443333222211o.",
                "o43332222221111o",
                ".oo2221111111oo.",
                "...oooooooooo...",
                "................",
                "................"},
                'o', HAT_INDIGO[0], '1', HAT_INDIGO[1], '2', HAT_INDIGO[2], '3', HAT_INDIGO[3], '4', HAT_INDIGO[4], 'g', GOLD[1], 'G', GOLD[2],
                'Y', GOLD[4]);
        // Two ridges with the pinch between them, a studded band with a silver star, a brim rolled up at both ends.
        icon("ant_hat_cowboy", new String[] {
                "................",
                "................",
                "................",
                "....ooo..ooo....",
                "...o443oo432o...",
                "...o43312332o...",
                "...o43322221o...",
                "oo.o43322221o.oo",
                "o4ookkbksbkkoo2o",
                "o34433332222221o",
                ".o333322222211o.",
                "..oo22221111oo..",
                "....oooooooo....",
                "................",
                "................",
                "................"},
                'o', HAT_LEATHER[0], '1', HAT_LEATHER[1], '2', HAT_LEATHER[2], '3', HAT_LEATHER[3], '4', HAT_LEATHER[4], 'k', HAT_RIBBON[1],
                'b', HAT_BRASS[3], 's', hex(0xE8EEF2));
        // A tall crown wider at its lid, a sheen down its left, a crimson band, a narrow brim.
        icon("ant_hat_top_hat", new String[] {
                "................",
                "...oooooooooo...",
                "..o4433332221o..",
                "..oo33222211oo..",
                "...o34322211o...",
                "...o34322211o...",
                "...o34322211o...",
                "...o24322111o...",
                "...o24322111o...",
                "...oRpRRRRrro...",
                "...oRpRRRrrro...",
                ".oo3332222111oo.",
                "o44333222221111o",
                ".oo2221111111oo.",
                "...oooooooooo...",
                "................"},
                'o', HAT_SILK[0], '1', HAT_SILK[1], '2', HAT_SILK[2], '3', HAT_SILK[3], '4', HAT_SILK[4], 'r', HAT_CRIMSON[1], 'R', HAT_CRIMSON[2],
                'p', HAT_CRIMSON[3]);
        // An iron dome, a brass crest that runs down into the nose guard, a riveted rim, a horn up from each side.
        icon("ant_hat_viking", new String[] {
                "................",
                ".mm..........mm.",
                "mwWm........mWHm",
                "mWHm..nnnn..mHhm",
                ".mWHmo4YB3omHhm.",
                ".mHHo43YB32oHhm.",
                ".mho433YB221ohm.",
                "...o433YB221o...",
                "..nYyYBYYBYybn..",
                "..nBBBBYBBBbbn..",
                "..nnnnnYBnnnnn..",
                "......nYBn......",
                "......nBbn......",
                ".......nn.......",
                "................",
                "................"},
                'o', HAT_IRON[0], '1', HAT_IRON[1], '2', HAT_IRON[2], '3', HAT_IRON[3], '4', HAT_IRON[4], 'n', HAT_BRASS[0], 'b', HAT_BRASS[1],
                'B', HAT_BRASS[2], 'Y', HAT_BRASS[3], 'y', HAT_BRASS[4], 'm', HAT_HORN[0], 'h', HAT_HORN[1], 'H', HAT_HORN[2], 'W', HAT_HORN[3],
                'w', HAT_HORN[4]);
        // Red knitting with a pale zigzag, a ribbed cuff turned up, a pompom.
        icon("ant_hat_winter", new String[] {
                "................",
                "......cccc......",
                ".....cwwfec.....",
                ".....cffedc.....",
                "....oocddcoo....",
                "...o44332221o...",
                "..o4433322221o..",
                "..o4333222211o..",
                "..o3f322f221fo..",
                "..of3f2f2f1f1o..",
                "..o3322221111o..",
                ".cwfwfwfefefedc.",
                ".cfefefeeededdc.",
                ".cededededddddc.",
                "..cccccccccccc..",
                "................"},
                'o', HAT_RED[0], '1', HAT_RED[1], '2', HAT_RED[2], '3', HAT_RED[3], '4', HAT_RED[4], 'c', HAT_CREAM[0], 'd', HAT_CREAM[1],
                'e', HAT_CREAM[2], 'f', HAT_CREAM[3], 'w', HAT_CREAM[4]);
        // Three of the four panels, a red bill, and the propeller on its stalk.
        icon("ant_hat_propeller", new String[] {
                "................",
                ".oooooommoooooo.",
                "oPppRRmWwmRRrrro",
                ".ooooomwYmooooo.",
                "......mwYm......",
                "....oommmmnn....",
                "...oPpWwwYcBn...",
                "..oPpRWwYYcBbn..",
                "..oppRwwYYcBbn..",
                "..opRRwYYyBBbn..",
                "..oRRrYYyyBbbn..",
                "..orrryyyybbbn..",
                ".oPPppRRRronnn..",
                ".opppRRRrro.....",
                "..oooooooo......",
                "................"},
                'o', HAT_RED[0], 'r', HAT_RED[1], 'R', HAT_RED[2], 'p', HAT_RED[3], 'P', HAT_RED[4], 'm', HAT_YELLOW[0], 'y', HAT_YELLOW[1],
                'Y', HAT_YELLOW[2], 'w', HAT_YELLOW[3], 'W', HAT_YELLOW[4], 'n', HAT_BLUE[0], 'b', HAT_BLUE[1], 'B', HAT_BLUE[2], 'c', HAT_BLUE[3]);
        // A low crown with a blue ribbon on a wide brim: the plait goes round in rings, its ends loose at the rim.
        icon("ant_hat_straw", new String[] {
                "................",
                "................",
                "....kkkkkkkk....",
                "...k44443332k...",
                "...k33332221k...",
                "...k43434232k...",
                "...kCccccBBbk...",
                ".kkkcccBBBbbkkk.",
                "k443kkkkkkkk322k",
                "k43344443333222k",
                "k32233332222111k",
                ".k443333322221k.",
                "..k3232322121k..",
                "...kkkkkkkkkk...",
                "................",
                "................"},
                'k', hex(0x5E4412), '1', HAT_STRAW[0], '2', HAT_STRAW[1], '3', HAT_STRAW[2], '4', HAT_STRAW[4], 'b', HAT_BLUE[0], 'B', HAT_BLUE[1],
                'c', HAT_BLUE[2], 'C', HAT_BLUE[3]);
        // A deerstalker from its side: a bill at each end, the check of its cloth, the bow that ties its flaps on top.
        icon("ant_hat_detective", new String[] {
                "................",
                "................",
                "...ooo....ooo...",
                "..opRRo..oRRro..",
                "..oRRrroorRrro..",
                "...ooooRRoooo...",
                "..o44KK33KK22o..",
                "..o43KK33Kk22o..",
                "..oKK33KK22kko..",
                "..oKK33Kk22kko..",
                ".oo33KK22kk21oo.",
                "o4433Kk22kk1121o",
                ".oooooooooooooo.",
                "................",
                "................",
                "................"},
                'o', HAT_TWEED[0], 'k', HAT_TWEED[1], 'K', HAT_TWEED[2], '1', HAT_TAN[1], '2', HAT_TAN[2], '3', HAT_TAN[3], '4', HAT_TAN[4],
                'r', HAT_RUST[1], 'R', HAT_RUST[2], 'p', HAT_RUST[3]);
        // Two horns, purple and green, that flop over to a gold bell each; a gold band.
        icon("ant_hat_jester", new String[] {
                "................",
                "..oooo....nnnn..",
                ".o4433o..ndccbn.",
                "o43o332oondcnban",
                "o32oo322ccbnnban",
                "gwyg.o32cbn.gyYg",
                "gyYg.o32cbn.gYGg",
                ".gg.o332cbbn.gg.",
                "...o4332ccban...",
                "...o3322cbban...",
                "..gwyyYyYYyYGg..",
                "..gYYGYYGYGGGg..",
                "..gggggggggggg..",
                "................",
                "................",
                "................"},
                'o', HAT_PURPLE[0], '1', HAT_PURPLE[1], '2', HAT_PURPLE[2], '3', HAT_PURPLE[3], '4', HAT_PURPLE[4], 'n', HAT_GREEN[0],
                'a', HAT_GREEN[1], 'b', HAT_GREEN[2], 'c', HAT_GREEN[3], 'd', HAT_GREEN[4], 'g', GOLD[0], 'G', GOLD[1], 'Y', GOLD[2], 'y', GOLD[3],
                'w', GOLD[4]);
        // A ring of gold seen from a little above, the near side thicker, and the sparks of its light.
        icon("ant_hat_halo", new String[] {
                "................",
                ".......w........",
                "......www.......",
                ".......w.....w..",
                "....oooooooo....",
                "..oo55444433oo..",
                ".o5544oooo3322o.",
                "o544oo....oo322o",
                "o443o......o221o",
                "o44333oooo22211o",
                ".o333322222111o.",
                "..oo22221111oo..",
                "....oooooooo....",
                "..w.............",
                "................",
                "................"},
                'o', hex(0x8A5A10), '1', HAT_HALO[0], '2', HAT_HALO[1], '3', HAT_HALO[2], '4', HAT_HALO[3], '5', HAT_HALO[4], 'w', hex(0xFFF6C0));
    }

    /**
     * The costumes' rows of entity/ant_side.png: from row 16, a row per costume and caste, the same in all four frames
     * (only the legs move). Drawn over the tinted ant, in its own colours.
     */
    static void sideCostumes(Img img) {
        String[] castes = {"worker", "soldier", "queen"};
        for (int c = 0; c < COSTUMES.length; c++) {
            for (int k = 0; k < 3; k++) {
                boolean queen = castes[k].equals("queen");
                boolean soldier = castes[k].equals("soldier");
                // Where the parts of sideAnt's sprite are: the head's middle and half sizes, the thorax's span and top, the gaster.
                double hcx = queen ? 19.8 : soldier ? 19.6 : 18.9;
                int hx = (int) Math.round(hcx - 0.5);
                int hr = soldier ? 3 : 2;
                double hcy = soldier ? 6.0 : 6.3;
                int headTop = (int) Math.ceil(hcy - (soldier ? 2.4 : 1.7));
                int top = queen ? 5 : 6;
                int x0 = 11;
                int x1 = queen ? 17 : 16;
                double gcx = queen ? 5.8 : 6.0;
                double grx = queen ? 5.3 : soldier ? 3.9 : 4.2;
                double gry = queen ? 3.1 : 2.3;
                double gcy = queen ? 6.6 : 7.2;
                int row = (16 + c * 3 + k) * SIDE_CELL_H;
                for (int frame = 0; frame < 4; frame++) {
                    int ox = frame * SIDE_CELL_W;
                    switch (COSTUMES[c]) {
                        case "cow" -> {
                            // Horns, a patch on the shoulders and one on the head, a pink muzzle, the bell.
                            img.set(ox + hx - 1, row + headTop - 1, hex(0xF6EED6));
                            img.set(ox + hx + 1, row + headTop - 1, hex(0xF6EED6));
                            img.set(ox + hx + 1, row + headTop - 2, hex(0xA08E68));
                            img.set(ox + x0 + 2, row + top, hex(0x26211F));
                            img.set(ox + x0 + 3, row + top, hex(0x26211F));
                            img.set(ox + x0 + 3, row + top + 1, hex(0x26211F));
                            img.set(ox + hx - 1, row + headTop + 1, hex(0x26211F));
                            img.set(ox + hx + hr, row + (int) hcy + 1, hex(0xF2A9B6));
                            img.set(ox + hx + hr - 1, row + (int) hcy + 2, hex(0xD98C9C));
                            img.set(ox + x1 + 1, row + 9, hex(0xF2C230));
                        }
                        case "chicken" -> {
                            // A comb, a beak with the wattle under it, tail feathers up behind.
                            img.set(ox + hx - 1, row + headTop - 1, hex(0xD8281E));
                            img.set(ox + hx, row + headTop - 2, hex(0xF0503C));
                            img.set(ox + hx, row + headTop - 1, hex(0xD8281E));
                            img.set(ox + hx + 1, row + headTop - 1, hex(0xD8281E));
                            int bx = Math.min(hx + hr, SIDE_CELL_W - 3);
                            img.set(ox + bx + 1, row + (int) hcy, hex(0xF2B21E));
                            img.set(ox + bx, row + (int) hcy, hex(0xF8C83A));
                            img.set(ox + bx, row + (int) hcy + 1, hex(0xD8281E));
                            int tx = Math.max(1, (int) Math.round(gcx - grx));
                            int ty = (int) Math.round(gcy - gry);
                            img.set(ox + tx, row + ty, hex(0xFFFFFF));
                            img.set(ox + tx, row + ty - 1, hex(0xF6F4EE));
                            img.set(ox + Math.max(1, tx - 1), row + ty - 2, hex(0xFFFFFF));
                            img.set(ox + tx + 1, row + ty - 2, hex(0xBDB8AC));
                            img.set(ox + tx + 1, row + ty - 1, hex(0xFFFFFF));
                        }
                        case "sheep" -> {
                            // The fleece: over the gaster and the thorax, a tuft on the head; off the cell's edges.
                            for (int y = 1; y < SIDE_CELL_H; y++) {
                                for (int x = 1; x < SIDE_CELL_W - 1; x++) {
                                    double dx = (x + 0.5 - gcx) / (grx + 0.6);
                                    double dy = (y + 0.5 - (gcy - 0.4)) / (gry + 0.7);
                                    boolean onGaster = dx * dx + dy * dy <= 1;
                                    boolean onThorax = x >= x0 && x <= x1 && y >= top - 2 && y <= 7;
                                    if (onGaster || onThorax) {
                                        img.set(ox + x, row + y, (x / 2 + y / 2) % 2 == 0 ? hex(0xF6F2E8) : hex(0xE2DBCB));
                                    }
                                }
                            }
                            img.set(ox + hx - 1, row + headTop - 1, hex(0xF6F2E8));
                            img.set(ox + hx, row + headTop - 1, hex(0xE2DBCB));
                            img.set(ox + hx - 2, row + headTop + 1, hex(0x4A4038));
                        }
                        case "baker" -> {
                            // The toque: a band and the puff over it; the apron under the thorax.
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 1, hex(0xE6E4DA));
                            }
                            for (int x = hx - 2; x <= hx + 2; x++) {
                                img.set(ox + x, row + headTop - 2, hex(0xFAFAF4));
                            }
                            for (int x = hx - 2; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 3, hex(0xFFFFFF));
                            }
                            for (int x = x0 + 2; x <= x1; x++) {
                                img.set(ox + x, row + 8, hex(0xFAFAF4));
                                img.set(ox + x, row + 7, hex(0xFAFAF4));
                            }
                        }
                        case "bookworm" -> {
                            // Glasses round the eye, two books on the back.
                            int ex = (int) Math.round(hcx + 0.6);
                            int ey = (int) Math.round(hcy - 0.8);
                            img.set(ox + ex - 1, row + ey, hex(0xD8A830));
                            img.set(ox + ex + 1, row + ey, hex(0xD8A830));
                            img.set(ox + ex, row + ey - 1, hex(0xD8A830));
                            img.set(ox + ex, row + ey + 1, hex(0xD8A830));
                            img.set(ox + ex, row + ey, hex(0xCDEBFA));
                            for (int x = x0 + 1; x <= x0 + 4; x++) {
                                img.set(ox + x, row + top - 1, hex(0xB02E26));
                            }
                            img.set(ox + x0 + 4, row + top - 1, hex(0xF2E8CC));
                            for (int x = x0 + 1; x <= x0 + 3; x++) {
                                img.set(ox + x, row + top - 2, hex(0x2E5EAE));
                            }
                        }
                        case "party" -> {
                            // The cone hat with its pompom; confetti on the back.
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 1, (x - hx) % 2 == 0 ? hex(0xE0349A) : hex(0x34C0E8));
                            }
                            img.set(ox + hx - 1, row + headTop - 2, hex(0x34C0E8));
                            img.set(ox + hx, row + headTop - 2, hex(0xFFE040));
                            img.set(ox + hx, row + headTop - 3, hex(0xE0349A));
                            // A soldier's head sits high: its pompom takes the tip's place, off the cell's top row.
                            img.set(ox + hx, row + Math.max(1, headTop - 4), hex(0xFFF7A8));
                            img.set(ox + x0 + 2, row + top, hex(0xFFE040));
                            img.set(ox + x0 + 4, row + top + 1, hex(0x34C0E8));
                            img.set(ox + (int) gcx - 2, row + (int) (gcy - gry) + 1, hex(0xE0349A));
                            img.set(ox + (int) gcx + 1, row + (int) gcy, hex(0x58D858));
                            img.set(ox + (int) gcx - 1, row + (int) gcy + 1, hex(0xFFFFFF));
                        }
                        case "pirate" -> {
                            // The hat: a brim wider than the head, the crown with its skull; the patch; the striped shirt.
                            for (int x = hx - hr; x <= hx + hr; x++) {
                                img.set(ox + x, row + headTop - 1, hex(0x1C1C20));
                            }
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 2, hex(0x2E2E36));
                                img.set(ox + x, row + headTop - 3, hex(0x2E2E36));
                            }
                            img.set(ox + hx, row + headTop - 2, hex(0xF2F0E6));
                            img.set(ox + hx - hr, row + headTop - 1, hex(0xE8C030));
                            img.set(ox + hx + hr, row + headTop - 1, hex(0xE8C030));
                            int ex = (int) Math.round(hcx + 0.6);
                            int ey = (int) Math.round(hcy - 0.8);
                            img.set(ox + ex, row + ey, hex(0x141416));
                            img.set(ox + ex - 1, row + ey - 1, hex(0x141416));
                            img.set(ox + ex + 1, row + ey, hex(0x141416));
                            for (int x = x0 + 1; x <= x1 - 1; x++) {
                                for (int y = top + 1; y <= 7; y++) {
                                    img.set(ox + x, row + y, (x - x0) % 2 == 1 ? hex(0xC42626) : hex(0xF2EFE6));
                                }
                            }
                        }
                        case "pig" -> {
                            // The snout out in front, a flop ear, the curl of a tail, mud under the belly.
                            int sx = Math.min(hx + hr + 1, SIDE_CELL_W - 2);
                            img.set(ox + sx, row + (int) hcy, hex(0xF6B6BA));
                            img.set(ox + sx, row + (int) hcy + 1, hex(0xE58E98));
                            img.set(ox + hx, row + headTop - 1, hex(0xE08C92));
                            img.set(ox + hx + 1, row + headTop, hex(0xD67A86));
                            // The tail's curl ends a pixel in from the cell's edge.
                            int tx = Math.max(2, (int) Math.round(gcx - grx) - 1);
                            int ty = (int) Math.round(gcy) - 1;
                            img.set(ox + tx, row + ty, hex(0xF2A8AE));
                            img.set(ox + tx, row + ty - 1, hex(0xE58E98));
                            img.set(ox + tx - 1, row + ty - 2, hex(0xF2A8AE));
                            img.set(ox + x0 + 1, row + 8, hex(0x6E4A30));
                            img.set(ox + x0 + 2, row + 8, hex(0x54361F));
                            img.set(ox + (int) gcx, row + (int) Math.round(gcy + gry) - 1, hex(0x6E4A30));
                            img.set(ox + (int) gcx + 1, row + (int) Math.round(gcy + gry) - 1, hex(0x6E4A30));
                        }
                        case "rabbit" -> {
                            // Two long ears laid back, the white tail, a white chest and a tooth.
                            int fur = hex(0xC8A27A);
                            // The ears' tips stay off the cell's top row: on a soldier's high head they start a row lower.
                            int et = headTop + Math.max(0, 5 - headTop);
                            img.set(ox + hx - 1, row + et - 1, hex(0xEFA9B4));
                            img.set(ox + hx - 1, row + et - 2, hex(0xEFA9B4));
                            img.set(ox + hx - 2, row + et - 3, fur);
                            img.set(ox + hx - 2, row + et - 4, hex(0x6E4E30));
                            img.set(ox + hx - 2, row + et - 1, fur);
                            img.set(ox + hx - 3, row + et - 2, fur);
                            img.set(ox + hx - 3, row + et - 3, hex(0x6E4E30));
                            int tx = Math.max(1, (int) Math.round(gcx - grx) - 1);
                            int ty = (int) Math.round(gcy) - 1;
                            img.set(ox + tx, row + ty, hex(0xFFFFFF));
                            img.set(ox + tx, row + ty + 1, hex(0xE4DDCE));
                            img.set(ox + tx + 1, row + ty, hex(0xF7F3EA));
                            for (int x = x1 - 2; x <= x1; x++) {
                                img.set(ox + x, row + 8, hex(0xF7F3EA));
                            }
                            img.set(ox + x1, row + 7, hex(0xF7F3EA));
                            img.set(ox + hx + hr, row + (int) hcy + 2, hex(0xFFFFFF));
                        }
                        case "fisher" -> {
                            // The rain hat with its long back brim, the yellow coat, the rod up over the back with its float.
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 2, hex(0xF8D850));
                                img.set(ox + x, row + headTop - 1, hex(0x3A3A40));
                            }
                            for (int x = hx - hr - 1; x <= hx + hr; x++) {
                                img.set(ox + x, row + headTop, x < hx - 1 ? hex(0xD9A61C) : hex(0xF2C62A));
                            }
                            for (int x = x0 + 1; x <= x1 - 1; x++) {
                                for (int y = top; y <= 7; y++) {
                                    img.set(ox + x, row + y, y == 7 ? hex(0xD9A61C) : hex(0xF2C62A));
                                }
                            }
                            for (int i = 0; i < 5; i++) {
                                img.set(ox + x0 + 2 - i, row + top - 1 - (i + 1) / 2, i == 4 ? hex(0xE8E0C8) : hex(0x7E5628));
                            }
                            img.set(ox + x0 - 2, row + top - 2, hex(0xD8D8D8));
                            img.set(ox + x0 - 2, row + top - 1, hex(0xD03020));
                        }
                        case "carpenter" -> {
                            // The hard hat with its peak, the overalls, the saw rising over the back.
                            for (int x = hx - hr; x <= hx + hr; x++) {
                                img.set(ox + x, row + headTop - 1, hex(0xEE8A22));
                            }
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 2, hex(0xF7A63A));
                            }
                            img.set(ox + Math.min(hx + hr + 1, SIDE_CELL_W - 2), row + headTop - 1, hex(0xC96E14));
                            for (int x = x0 + 1; x <= x1 - 1; x++) {
                                for (int y = top; y <= 7; y++) {
                                    img.set(ox + x, row + y, y == 7 ? hex(0x2C4E86) : y == top ? hex(0x4C7CC0) : hex(0x3F6DB0));
                                }
                            }
                            img.set(ox + x1 - 1, row + top - 1, hex(0x8E5E2E));
                            for (int i = 1; i <= 4; i++) {
                                img.set(ox + x1 - 1 - i, row + top - 1 - i / 3, hex(i % 2 == 0 ? 0xD4DADF : 0x9AA3AB));
                            }
                        }
                        case "leafcutter" -> {
                            // The leaf: held in the jaws, leaning back over the head a pixel a row, inside the cell; the rider on top.
                            int lx = Math.min(hx + hr + 1, SIDE_CELL_W - 2);
                            int bottom = headTop - 1;
                            int crown = Math.max(1, headTop - 4);
                            for (int y = bottom; y <= (int) hcy + 1; y++) {
                                img.set(ox + lx, row + y, hex(0x8CCB50));
                            }
                            for (int y = bottom; y >= crown; y--) {
                                int lean = bottom - y;
                                int from = hx - 2 - lean;
                                int to = lx - lean;
                                for (int x = from; x <= to; x++) {
                                    boolean corner = (y == crown || y == bottom) && (x == from || x == to);
                                    if (!corner) {
                                        img.set(ox + x, row + y, x == hx - lean ? hex(0xD8F6A8) : y == crown ? hex(0xA8DC70) : hex(0x8CCB50));
                                    }
                                }
                            }
                            int riderRow = Math.max(1, crown - 1);
                            int riderX = hx - (bottom - crown);
                            img.set(ox + riderX, row + riderRow, hex(0x8A3E1E));
                            img.set(ox + riderX + 1, row + riderRow, hex(0x8A3E1E));
                            img.set(ox + (x0 + x1) / 2, row + top - 1, hex(0xC87A3A));
                            img.set(ox + (x0 + x1) / 2 - 2, row + top - 1, hex(0xC87A3A));
                        }
                        case "weaver" -> {
                            // The cap with its brim and pompom, the scarf with its end flying, the ball of silk and its needles.
                            for (int x = hx - hr; x <= hx + hr; x++) {
                                img.set(ox + x, row + headTop - 1, hex(0xF4EFE2));
                            }
                            for (int x = hx - 1; x <= hx + 1; x++) {
                                img.set(ox + x, row + headTop - 2, hex(0x3AA89A));
                            }
                            img.set(ox + hx, row + headTop - 3, hex(0xFFFFFF));
                            for (int y = top; y <= 7; y++) {
                                img.set(ox + x1, row + y, (y - top) % 3 == 2 ? hex(0xF4EFE2) : hex(0x3AA89A));
                            }
                            img.set(ox + x1 - 1, row + top - 1, hex(0x3AA89A));
                            img.set(ox + x1 - 2, row + top - 1, hex(0xF4EFE2));
                            img.set(ox + x1 - 3, row + top - 2, hex(0x3AA89A));
                            int bx = (int) Math.round(gcx);
                            int by = (int) Math.round(gcy - gry) - 1;
                            img.fill(ox + bx - 1, row + by - 1, ox + bx + 1, row + by + 1, hex(0xF4EFE2));
                            img.set(ox + bx, row + by, hex(0xD3CAB6));
                            // The needles' heads, kept off the cell's top row on the Queen's tall gaster.
                            img.set(ox + bx - 2, row + Math.max(1, by - 2), hex(0xD8404A));
                            img.set(ox + bx + 1, row + Math.max(1, by - 2), hex(0xC89E62));
                        }
                        case "dye" -> {
                            // Splashes of dye on the gaster, the flank and the head (not over the eye), the tray of cakes on the back: DYE_SIDE.
                            for (int y = 0; y < SIDE_CELL_H; y++) {
                                for (int x = 0; x < SIDE_CELL_W; x++) {
                                    char letter = DYE_SIDE[k][y].charAt(x);
                                    if (letter != '.') {
                                        img.set(ox + x, row + y, letter == 'w' ? hex(DYE_TRAY_WOOD) : dye(letter));
                                    }
                                }
                            }
                        }
                        default -> throw new IllegalStateException(COSTUMES[c]);

                    }
                }
            }
        }
    }

    // --- Formicarium inside ---

    static void terrariumInside() {
        Img img = new Img(64, 64);
        Random random = new Random(11);
        // Soil: light and neutral (tinted by climate), with grains and pebbles.
        noise(img, 0, 0, 16, 16, gray(230), 9, random);
        for (int i = 0; i < 14; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            img.set(x, y, gray(170 + random.nextInt(30)));
            if (random.nextBoolean()) {
                img.set(x + 1, y, gray(250));
            }
        }
        // Tunnels: the carved floor, darker grains.
        noise(img, 16, 0, 32, 16, gray(200), 12, random);
        for (int i = 0; i < 20; i++) {
            img.set(16 + random.nextInt(16), random.nextInt(16), gray(140));
        }
        // The surface: grass-like specks (tinted green, sand or snow).
        noise(img, 32, 0, 48, 16, gray(222), 14, random);
        for (int i = 0; i < 30; i++) {
            int x = 32 + random.nextInt(16);
            int y = random.nextInt(16);
            img.set(x, y, gray(255));
            img.set(x, y + 1, gray(190));
        }
        // Smooth white (eggs, larvae, crumbs, the lab's helix), mushroom cap spots, crystal facets.
        noise(img, 48, 0, 56, 8, gray(246), 3, random);
        noise(img, 56, 0, 64, 8, gray(235), 5, random);
        img.set(58, 2, gray(255));
        img.set(61, 4, gray(255));
        img.set(59, 6, gray(255));
        for (int y = 8; y < 16; y++) {
            for (int x = 48; x < 56; x++) {
                img.set(x, y, gray((x + y) % 3 == 0 ? 255 : 215));
            }
        }
        img.save("entity/terrarium_inside");
    }

    // --- Blocks ---

    static Img block(int color, int amount, long seed) {
        Img img = new Img(16, 16);
        noise(img, 0, 0, 16, 16, color, amount, new Random(seed));
        return img;
    }

    static void planks(Img img, int color, Random random) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double grain = 1 + (random.nextDouble() - 0.5) * 0.12 + (Math.sin((x + random.nextInt(2)) * 1.3) * 0.03);
                img.set(x, y, shade(color, grain));
            }
            if (y % 4 == 3) {
                for (int x = 0; x < 16; x++) {
                    img.set(x, y, shade(color, 0.7));
                }
            }
        }
        for (int row = 0; row < 4; row++) {
            int seam = (row * 7 + 3) % 16;
            for (int y = row * 4; y < row * 4 + 3; y++) {
                img.set(seam, y, shade(color, 0.72));
            }
        }
    }

    static void bricks(Img img, int color, Random random, int mortar) {
        noise(img, 0, 0, 16, 16, color, 10, random);
        for (int y = 0; y < 16; y += 4) {
            for (int x = 0; x < 16; x++) {
                img.set(x, y, mortar);
            }
            int offset = (y / 4) % 2 == 0 ? 0 : 4;
            for (int x = offset; x < 16; x += 8) {
                for (int k = 0; k < 4; k++) {
                    img.set(x, y + k, mortar);
                }
            }
        }
    }

    // --- The Generator and the Genetic Laboratory ---

    // The machines' palettes. Their faces are shaded symmetrically: lighter at the top, the same edge all round.
    static final int[] ENAMEL = ramp(0x9AA3A8, 0xB9C1C5, 0xD3D9DC, 0xE4E9EB, 0xF3F6F7);
    static final int[] GRAPHITE = ramp(0x1C2125, 0x2A3035, 0x3D454B, 0x566067);
    static final int[] STEEL = ramp(0x2E3338, 0x40474D, 0x545C63, 0x69727A, 0x808991, 0x99A2AA, 0xB4BCC3);
    static final int[] TEAL = ramp(0x0B3C44, 0x135E68, 0x1F8E99, 0x47C6CF, 0x9EF0F2, 0xE4FFFF);
    static final int[] FIRE = ramp(0x6E1A07, 0xB23A0E, 0xE06A16, 0xFAA62E, 0xFFDA6E, 0xFFF4C4);
    static final int[] COAL = ramp(0x151517, 0x232326, 0x333338, 0x4A4A50, 0x62626A);
    static final int HELIX_A = 0xFF4FE3FF;
    static final int HELIX_B = 0xFFE04FFF;

    /** A grid of letters as pixels: each letter's colour from the pairs given; '.' leaves the pixel as it is. */
    static void paint(Img img, int x0, int y0, String[] rows, Object... pairs) {
        Map<Character, Integer> colors = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            colors.put((Character) pairs[i], (Integer) pairs[i + 1]);
        }
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                Integer c = colors.get(rows[y].charAt(x));
                if (c != null) {
                    img.set(x0 + x, y0 + y, c);
                }
            }
        }
    }

    /**
     * Brushed metal: a gradient from tone {@code top} to tone {@code bottom} of the ramp, broken by short horizontal
     * streaks; {@code streak} is their strength, in tones.
     */
    static void brushed(Img img, int x0, int y0, int x1, int y1, int[] ramp, double top, double bottom, double streak, long seed) {
        Random random = new Random(seed);
        for (int y = y0; y < y1; y++) {
            double t = y1 - y0 <= 1 ? top : top + (bottom - top) * (y - y0) / (double) (y1 - y0 - 1);
            int x = x0;
            while (x < x1) {
                int run = 2 + random.nextInt(5);
                double offset = (random.nextInt(5) - 2) / 2.0 * streak;
                for (int k = 0; k < run && x < x1; k++, x++) {
                    img.set(x, y, ramp[Math.clamp((int) Math.round(t + offset), 0, ramp.length - 1)]);
                }
            }
        }
    }

    /** A machine face: a brushed panel, the same darker edge all round, and a graphite kickplate along the foot. */
    static Img casing(int[] ramp, double top, double bottom, double streak, long seed) {
        Img img = new Img(16, 16);
        brushed(img, 0, 0, 16, 13, ramp, top, bottom, streak, seed);
        brushed(img, 0, 13, 16, 16, GRAPHITE, 2.4, 1, 0.5, seed + 1);
        for (int i = 0; i < 16; i++) {
            img.set(i, 0, ramp[Math.max(0, (int) Math.round(bottom) - 1)]);
            if (i < 13) {
                img.set(0, i, ramp[Math.max(0, (int) Math.round(bottom) - 1)]);
                img.set(15, i, ramp[Math.max(0, (int) Math.round(bottom) - 1)]);
            }
            img.set(i, 13, GRAPHITE[3]);
        }
        return img;
    }

    /** A recessed window: the same dark frame on all four sides. */
    static void frame(Img img, int x0, int y0, int x1, int y1, int color) {
        for (int x = x0; x < x1; x++) {
            img.set(x, y0, color);
            img.set(x, y1 - 1, color);
        }
        for (int y = y0; y < y1; y++) {
            img.set(x0, y, color);
            img.set(x1 - 1, y, color);
        }
    }

    /** The Generator, off and on: the lab's enamel body ({@link #labBody}), a dark chamber between casing and lid, the burn core. */
    static void generator() {
        for (boolean on : new boolean[] {false, true}) {
            String suffix = on ? "_on" : "";
            // --- Front: three hooded power cells, lit hotter from left to right while it burns, and the status light ---
            Img front = labBody(171);
            for (int cell = 0; cell < 3; cell++) {
                for (int x = 4 + cell * 3; x < 6 + cell * 3; x++) {
                    front.set(x, 9, GRAPHITE[2]);
                    front.set(x, 10, on ? FIRE[3 + cell] : GRAPHITE[0]);
                    front.set(x, 11, on ? FIRE[2 + cell] : GRAPHITE[0]);
                }
            }
            front.set(7, 12, on ? 0xFF6CDA4E : GRAPHITE[2]);
            front.set(8, 12, on ? 0xFF6CDA4E : GRAPHITE[2]);
            front.save("block/generator_front" + suffix);

            // --- Sides: an energy conduit, a graphite channel with a line of light running through it ---
            Img side = labBody(172);
            for (int x = 3; x < 13; x++) {
                side.set(x, 10, GRAPHITE[2]);
                side.set(x, 11, GRAPHITE[1]);
            }
            for (int x = 4; x < 12; x++) {
                // Segments of light, a gap between each pair.
                boolean gap = (x - 4) % 3 == 2;
                side.set(x, 10, gap ? GRAPHITE[0] : on ? TEAL[4] : TEAL[1]);
                side.set(x, 11, gap ? GRAPHITE[0] : on ? TEAL[3] : TEAL[0]);
            }
            side.save("block/generator_side" + suffix);

            // --- Lid: the heat exchanger, square rings of fins round a centre that glows while it burns ---
            Img top = new Img(16, 16);
            brushed(top, 0, 0, 16, 16, ENAMEL, 4.0, 3.0, 0.35, 177);
            frame(top, 0, 0, 16, 16, ENAMEL[1]);
            top.fill(4, 4, 12, 12, GRAPHITE[0]);
            frame(top, 3, 3, 13, 13, GRAPHITE[2]);
            frame(top, 5, 5, 11, 11, STEEL[3]);
            frame(top, 6, 6, 10, 10, GRAPHITE[1]);
            top.fill(7, 7, 9, 9, on ? FIRE[4] : GRAPHITE[3]);
            if (on) {
                top.set(7, 7, FIRE[5]);
                frame(top, 6, 6, 10, 10, FIRE[1]);
            }
            top.save("block/generator_top" + suffix);
        }
        // The chamber floor and the underside of the lid, and the two electrodes: brushed graphite.
        Img deck = new Img(16, 16);
        brushed(deck, 0, 0, 16, 16, GRAPHITE, 2.4, 1.2, 0.5, 178);
        frame(deck, 4, 4, 12, 12, GRAPHITE[3]);
        deck.save("block/generator_deck");

        // --- The chamber's plating. The model uses columns 2-13 of rows 2-7 of each (between the corner posts) ---
        // Front: a viewport with cut corners in a steel frame, a teal pip either side (cutout).
        Img port = plating(181);
        for (int y = 2; y < 8; y++) {
            for (int x = 3; x < 13; x++) {
                boolean corner = (y == 2 || y == 7) && (x == 3 || x == 12);
                boolean rim = y == 2 || y == 7 || x == 3 || x == 12;
                port.set(x, y, corner ? GRAPHITE[1] : rim ? STEEL[y == 2 ? 5 : 3] : 0);
            }
        }
        // The corners of the opening filled in, so it reads as an octagon rather than a box.
        for (int[] p : new int[][] {{4, 3}, {11, 3}, {4, 6}, {11, 6}}) {
            port.set(p[0], p[1], STEEL[2]);
        }
        port.set(2, 4, TEAL[3]);
        port.set(2, 5, TEAL[2]);
        port.set(13, 4, TEAL[3]);
        port.set(13, 5, TEAL[2]);
        port.save("block/generator_chamber_front");
        // Sides: one narrow slit in a steel frame, a row of cooling fins over and under it (cutout).
        Img slit = plating(182);
        for (int x = 2; x < 14; x++) {
            slit.set(x, 2, x % 2 == 0 ? GRAPHITE[3] : GRAPHITE[0]);
            slit.set(x, 7, x % 2 == 0 ? GRAPHITE[3] : GRAPHITE[0]);
        }
        for (int y = 3; y < 7; y++) {
            for (int x = 3; x < 13; x++) {
                boolean rim = y == 3 || y == 6 || x == 3 || x == 12;
                slit.set(x, y, rim ? STEEL[y == 3 ? 5 : 3] : 0);
            }
        }
        slit.set(3, 3, GRAPHITE[1]);
        slit.set(12, 3, GRAPHITE[1]);
        slit.set(3, 6, GRAPHITE[1]);
        slit.set(12, 6, GRAPHITE[1]);
        slit.save("block/generator_chamber_side");
        // Back: upright cooling fins, and the exhaust port in a steel ring.
        Img fins = plating(183);
        for (int y = 2; y < 8; y++) {
            for (int x = 2; x < 14; x++) {
                fins.set(x, y, x % 2 == 0 ? GRAPHITE[3] : GRAPHITE[0]);
            }
        }
        fins.fill(5, 3, 11, 7, STEEL[3]);
        fins.fill(6, 4, 10, 6, GRAPHITE[0]);
        fins.set(5, 3, GRAPHITE[1]);
        fins.set(10, 3, GRAPHITE[1]);
        fins.set(5, 6, GRAPHITE[1]);
        fins.set(10, 6, GRAPHITE[1]);
        fins.save("block/generator_chamber_back");

        // --- The burn core. Idle: a dark slug with a few dull red seams ---
        Img core = new Img(16, 16);
        brushed(core, 0, 0, 16, 16, COAL, 3.0, 1.4, 0.8, 184);
        for (int[] seam : new int[][] {{6, 7}, {7, 7}, {9, 8}, {5, 9}, {10, 6}, {8, 10}, {6, 5}, {9, 5}}) {
            core.set(seam[0], seam[1], FIRE[0]);
        }
        core.save("block/generator_core");
        plasma();
    }

    /** The Generator's chamber plating: brushed graphite panels, a seam down every fourth column. */
    static Img plating(long seed) {
        Img img = new Img(16, 16);
        brushed(img, 0, 0, 16, 16, GRAPHITE, 2.6, 1.4, 0.5, seed);
        for (int y = 0; y < 16; y++) {
            for (int x = 2; x < 16; x += 4) {
                img.set(x, y, GRAPHITE[0]);
            }
        }
        for (int x = 0; x < 16; x++) {
            if (x % 4 != 2) {
                img.set(x, 2, GRAPHITE[3]);
            }
        }
        return img;
    }

    /**
     * One side of the Droplet Centrifuge or the Generator: the lab's enamel {@link #casing} with a dark open band
     * (rows 2-7) between two posts. The machine paints its own panel over rows 9-12.
     */
    static Img labBody(long seed) {
        Img img = casing(ENAMEL, 4.2, 2.6, 0.35, seed);
        img.fill(2, 2, 14, 8, GRAPHITE[0]);
        for (int x = 0; x < 16; x++) {
            img.set(x, 1, ENAMEL[1]);
            img.set(x, 8, ENAMEL[1]);
        }
        for (int y = 2; y < 8; y++) {
            img.set(1, y, ENAMEL[1]);
            img.set(14, y, ENAMEL[1]);
        }
        return img;
    }

    /** The Genetic Laboratory, idle and working: a helix display in front, a sample cylinder on each side, a hatch on top. */
    static void geneticLab() {
        for (boolean lit : new boolean[] {false, true}) {
            String suffix = lit ? "_working" : "";
            // --- Front: the helix display ---
            Img front = casing(ENAMEL, 4.2, 2.6, 0.35, 81);
            for (int y = 3; y < 12; y++) {
                for (int x = 3; x < 13; x++) {
                    front.set(x, y, GRAPHITE[0]);
                }
            }
            frame(front, 3, 3, 13, 12, GRAPHITE[2]);
            int a = lit ? HELIX_A : shade(HELIX_A, 0.55);
            int b = lit ? HELIX_B : shade(HELIX_B, 0.55);
            int rung = lit ? TEAL[3] : GRAPHITE[3];
            paint(front, 4, 4, new String[] {
                    ".arrrrb.",
                    "..a..b..",
                    "...ab...",
                    "...ba...",
                    "..b..a..",
                    ".brrrra.",
                    "..b..a.."},
                    'a', a, 'b', b, 'r', rung);
            front.set(7, 12, lit ? 0xFF6CDA4E : GRAPHITE[2]);
            front.set(8, 12, lit ? 0xFF6CDA4E : GRAPHITE[2]);
            front.save("block/genetic_laboratory_front" + suffix);

            // --- Side: the sample cylinder ---
            Img side = casing(ENAMEL, 4.2, 2.6, 0.35, 82);
            int[] liquid = lit ? new int[] {TEAL[2], TEAL[3], TEAL[4]} : new int[] {TEAL[1], TEAL[2], TEAL[3]};
            for (int y = 3; y < 12; y++) {
                for (int x = 5; x < 11; x++) {
                    int color;
                    if (y == 3 || y == 11) {
                        color = GRAPHITE[2];                       // the caps
                    } else if (x == 5 || x == 10) {
                        color = GRAPHITE[1];                       // the glass's edge, both sides alike
                    } else if (y == 4) {
                        color = lit ? TEAL[1] : TEAL[0];           // the space over the liquid
                    } else {
                        color = liquid[x == 7 || x == 8 ? 2 : 1]; // round: lightest in the middle
                    }
                    side.set(x, y, color);
                }
            }
            if (lit) {
                side.set(7, 7, TEAL[5]);
                side.set(8, 9, TEAL[5]);
            }
            side.save("block/genetic_laboratory_side" + suffix);

            // --- Top: the sample hatch ---
            Img top = new Img(16, 16);
            brushed(top, 0, 0, 16, 16, ENAMEL, 4.0, 3.0, 0.35, 83);
            frame(top, 0, 0, 16, 16, ENAMEL[1]);
            for (int y = 4; y < 12; y++) {
                for (int x = 4; x < 12; x++) {
                    top.set(x, y, lit ? TEAL[3] : TEAL[1]);
                }
            }
            for (int y = 6; y < 10; y++) {
                for (int x = 6; x < 10; x++) {
                    top.set(x, y, lit ? TEAL[4] : TEAL[2]);  // lighter in the middle of the glass
                }
            }
            frame(top, 3, 3, 13, 13, GRAPHITE[2]);
            top.save("block/genetic_laboratory_top" + suffix);
        }
    }

    // --- Stained glass: white layers a dyed colony block lays over its clear glass, tinted by its dye ---

    /** How much of the dye a pane's body takes, of 255: faint, so what is behind the glass stays plain to see. */
    static final int STAIN_BODY = 48;
    /** The sheen that crosses a pane on the slant of the clear glass's glints: its core, its edges and a thin second streak. */
    static final int STAIN_SHEEN = 78;
    static final int STAIN_SHEEN_EDGE = 62;
    /** The line of pooled colour along a frame beam, as strong all the way along it, and the softer line inside it. */
    static final int STAIN_RIM = 208;
    static final int STAIN_RIM_SOFT = 84;

    static void glassStain() {
        // The body: a slanted sheen that runs on unbroken from block to block, whichever way they join.
        Img body = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int slant = (x + y) % 16;
                int alpha = slant >= 5 && slant <= 7 ? STAIN_SHEEN : slant == 4 || slant == 8 || slant == 12 ? STAIN_SHEEN_EDGE : STAIN_BODY;
                body.set(x, y, argb(alpha, 255, 255, 255));
            }
        }
        body.save("block/glass_stain");
        // The rim: its upper half the line along a beam, its lower half the softer line inside that. Halves, not rows,
        // so the lines keep their strength in the smaller copies the game draws far away.
        Img rim = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                rim.set(x, y, argb(y >= 8 ? STAIN_RIM_SOFT : STAIN_RIM, 255, 255, 255));
            }
        }
        rim.save("block/glass_stain_rim");
        // The slot icon's near glass, 14 pixels square as a side of the open case is: a light wash over what is in the
        // case, and round it a line of colour. Three such sides meet at the icon's corners, so the line is kept soft.
        Img icon = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int edge = x > 13 || y > 13 ? 2 : Math.min(Math.min(x, 13 - x), Math.min(y, 13 - y));
                icon.set(x, y, argb(edge == 0 ? 176 : edge == 1 ? 112 : (x + y) % 8 == 3 ? 88 : 66, 255, 255, 255));
            }
        }
        icon.save("block/case_icon/glass_stain");
        // Its far glass, behind what is in the case: strong and even, as a rim would double where the two far walls meet.
        Img back = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                back.set(x, y, argb((x + y) % 8 == 3 ? 180 : 160, 255, 255, 255));
            }
        }
        back.save("block/case_icon/glass_stain_back");
    }

    static void blocks() {
        Random random = new Random(3);
        // Formicarium: oak frame and clear glass.
        Img wood = new Img(16, 16);
        planks(wood, rgb(150, 108, 64), random);
        wood.save("block/terrarium_wood");
        Img glass = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                glass.set(x, y, argb(28, 220, 240, 255));
            }
        }
        line(glass, 2, 12, 6, 8, argb(110, 255, 255, 255));
        line(glass, 3, 13, 8, 8, argb(70, 255, 255, 255));
        glass.save("block/terrarium_glass");
        // The glass of a stacked nest: one short glint, as a long streak would repeat on every block of a wall.
        Img pane = new Img(16, 16);
        pane.fill(0, 0, 16, 16, argb(28, 220, 240, 255));
        line(pane, 2, 4, 4, 2, argb(80, 255, 255, 255));
        line(pane, 3, 5, 5, 3, argb(45, 255, 255, 255));
        pane.save("block/formicarium_pane");
        glassStain();

        // Chamber floors. No borders: touching chambers' floors run into each other.
        // Nest Chamber: soft earth with bits of bedding.
        Img nestTop = block(rgb(150, 104, 76), 12, 31);
        for (int i = 0; i < 14; i++) {
            nestTop.set(random.nextInt(16), random.nextInt(16), rgb(200, 170, 110));
        }
        nestTop.save("block/nest_chamber_top");
        // Queen Chamber: dark earth with golden flecks.
        Img queenTop = block(rgb(120, 86, 50), 12, 32);
        for (int i = 0; i < 10; i++) {
            queenTop.set(random.nextInt(16), random.nextInt(16), rgb(232, 190, 80));
        }
        queenTop.save("block/queen_chamber_top");
        // Foraging Site: loose soil with twigs and pebbles.
        Img scavTop = block(rgb(124, 92, 62), 14, 22);
        line(scavTop, 2, 3, 7, 6, rgb(150, 110, 60));
        line(scavTop, 9, 12, 14, 10, rgb(150, 110, 60));
        scavTop.set(11, 4, rgb(140, 140, 140));
        scavTop.set(4, 12, rgb(160, 160, 160));
        scavTop.save("block/foraging_site_top");
        // Harvesting Site: fungus-covered soil.
        Img gardenTop = block(rgb(190, 176, 146), 12, 25);
        for (int i = 0; i < 18; i++) {
            gardenTop.set(random.nextInt(16), random.nextInt(16), rgb(232, 224, 204));
        }
        for (int i = 0; i < 8; i++) {
            gardenTop.set(random.nextInt(16), random.nextInt(16), rgb(80, 140, 60));
        }
        gardenTop.save("block/harvesting_site_top");
        // Hunting Ground: trampled earth with dark stains of the catch.
        Img huntTop = block(rgb(112, 86, 64), 14, 33);
        for (int i = 0; i < 6; i++) {
            huntTop.set(random.nextInt(16), random.nextInt(16), rgb(110, 34, 28));
        }
        line(huntTop, 3, 12, 7, 12, rgb(210, 204, 186));
        huntTop.save("block/hunting_ground_top");
        // Storage: a plank floor for the heap.
        Img inside = new Img(16, 16);
        planks(inside, rgb(120, 88, 52), random);
        inside.save("block/storage_inside");
        upgradeStation();

        geneticLab();
        wildNests();
    }

    // --- Items ---

    static Img item() {
        return new Img(16, 16);
    }

    /** Glass, lit from the top left: E and O its outline, W to c its tones, x and y a cork seen through it. */
    static final Object[] GLASS = {'E', hex(0x567C8C), 'O', hex(0x2A4452), 'W', hex(0xFFFFFF), 'H', hex(0xEAF6F8), 'a', hex(0xD3EAF1),
            'b', hex(0xB4D5E2), 'c', hex(0x8FB6C6), 'x', hex(0xC2A680), 'y', hex(0x9E8462)};
    static final Object[] CORK = {'N', hex(0x7A5428), 'n', hex(0x4E3216), 'K', hex(0xE8C48C), 'k', hex(0xC89A5E), 'q', hex(0x9A6C38)};
    static final String[] CORK_ROWS = {
            "................",
            ".....NNNNNn.....",
            "....NKKkkkqn....",
            "....nKkkkqqn...."};

    /** A palette with more letters added to it. */
    static Object[] and(Object[] base, Object... more) {
        Object[] out = Arrays.copyOf(base, base.length + more.length);
        System.arraycopy(more, 0, out, base.length, more.length);
        return out;
    }

    /** A test tube's glass from its lip down, full of pale light for what it holds. */
    static Img tube() {
        Img img = item();
        paint(img, 0, 4, new String[] {
                "...EHHWHHHabO...",
                "....EHxxxyyO....",
                "....EWabbbcO....",
                "....EWabbbcO....",
                "....EHabbbcO....",
                "....EHabbbcO....",
                "....EaabbbcO....",
                "....EHabbbcO....",
                "....EHabbccO....",
                "....EabbbccO....",
                ".....ObbccO.....",
                "......OOOO......"}, GLASS);
        return img;
    }

    static void items() {
        // Tweezers: two sprung steel arms from one joint, open at the tips.
        Img tweezers = item();
        paint(tweezers, 0, 0, new String[] {
                "...........e....",
                "..........eWo...",
                ".........eLD....",
                ".........eLD..e.",
                "........eLD..eLo",
                ".......eLD..LLSo",
                "......eLD..LSSo.",
                ".....eLD..LSoo..",
                ".....eLD.LSo....",
                "....eLDLLSo.....",
                "...eLDLSSo......",
                "..eLDLSoo.......",
                "..eLSSo.........",
                "..oSDo..........",
                "...oo...........",
                "................"},
                'e', hex(0x5A6472), 'o', hex(0x2E343E), 'W', hex(0xFFFFFF), 'L', hex(0xE4EAF0), 'S', hex(0xAEB8C4), 'D', hex(0x737E8C));
        tweezers.save("item/tweezers");
        // The empty tube: clear through its middle, the glass thick at its foot.
        Img testTube = item();
        paint(testTube, 0, 4, new String[] {
                "...EHHWHHHabO...",
                "....EHxxxyyO....",
                "....EW....cO....",
                "....EW....cO....",
                "....EH....cO....",
                "....EH....cO....",
                "....Ea....cO....",
                "....EH...bcO....",
                "....EH...bcO....",
                "....Ea..abcO....",
                ".....OabbcO.....",
                "......OOOO......"}, GLASS);
        paint(testTube, 0, 0, CORK_ROWS, CORK);
        testTube.save("item/test_tube");
        // Filled tubes: the glass and what never changes, and the ants' bodies as a second layer in the species' colour.
        int antLeg = hex(0x2E1A10);
        Object[] body = {'A', gray(255), 'B', gray(222), 'C', gray(184)};
        // Workers: a knot of ants at the foot of the tube, their feelers up.
        Img antTube = tube();
        Img antOverlay = item();
        paint(antTube, 0, 0, CORK_ROWS, CORK);
        paint(antTube, 0, 8, new String[] {
                ".....k.k........",
                "......k.k.k.....",
                ".........k......",
                ".......k........",
                ".......k........",
                ".....k.........."}, 'k', antLeg);
        paint(antOverlay, 0, 10, new String[] {
                "......A.........",
                ".....AB..A......",
                ".....BC.AAB.....",
                "......AABBC.....",
                "......BBCC......"}, body);
        antTube.save("item/ant_test_tube");
        antOverlay.save("item/ant_test_tube_overlay");
        // The Queen: one big ant under a crown.
        Img queenTube = tube();
        Img queenOverlay = item();
        paint(queenTube, 0, 0, new String[] {
                "....n..nn..n....",
                "...nYnnYWnnYn...",
                "...NYYYYyyydn...",
                "...NyRyBByRdn..."},
                'N', hex(0x80570F), 'n', hex(0x4E3408), 'W', hex(0xFFFFFF), 'Y', hex(0xFFF4B0), 'y', hex(0xF4CC4E), 'd', hex(0xC39028),
                'R', hex(0xE0355F), 'B', hex(0x3FB5B9));
        paint(queenTube, 0, 5, new String[] {
                "......k..k......",
                "................",
                "................",
                ".....k....k.....",
                "......k..k......",
                ".....k....k....."}, 'k', antLeg);
        paint(queenOverlay, 0, 6, new String[] {
                "......AABB......",
                ".......AB.......",
                ".......AB.......",
                ".......AB.......",
                ".......BB.......",
                "......AABB......",
                "......ABBC......",
                "......ABCC......",
                ".......CC......."}, 'A', gray(255), 'B', gray(226), 'C', gray(190));
        queenTube.save("item/queen_test_tube");
        queenOverlay.save("item/queen_test_tube_overlay");
        // A Genetic Sample: a blue screw cap, the tube full of the species' colour, a helix turning in it.
        Img sample = tube();
        Img sampleOverlay = item();
        paint(sample, 0, 0, new String[] {
                "................",
                "....NNNNNNNn....",
                "....NBbBbBdn....",
                "....NbdbdbDn...."},
                'N', hex(0x1E5C8C), 'n', hex(0x0E2E50), 'B', hex(0x9CE0F6), 'b', hex(0x3E9CD4), 'd', hex(0x2470A8), 'D', hex(0x174E80));
        // One strand of the helix is white in the glass and shows through gaps in the tinted layer.
        paint(sample, 0, 8, new String[] {
                "......W.........",
                ".......W........",
                "........W.......",
                ".........W......",
                "........W.......",
                ".......W........",
                "......W........."}, 'W', hex(0xFFFFFF));
        paint(sampleOverlay, 0, 6, new String[] {
                ".....MMMMML.....",
                ".....LllllS.....",
                ".....L.RRDS.....",
                ".....Ll.DSS.....",
                ".....LlD.SS.....",
                ".....LDRR.S.....",
                ".....LlD.SS.....",
                ".....ll.DSS.....",
                "......RRD......."}, 'M', gray(255), 'L', gray(236), 'l', gray(212), 'S', gray(180), 'D', gray(120), 'R', gray(248));
        sample.save("item/genetic_sample");
        sampleOverlay.save("item/genetic_sample_overlay");
        // Eggs: three pale eggs in a clutch.
        Img eggs = item();
        Img eggOverlay = item();
        Object[] shell = {'e', hex(0x8C7A5C), 'o', hex(0x54452F), 'W', hex(0xFFFFFF), '1', hex(0xFBF6E6), '2', hex(0xEADFC2), '3', hex(0xCFBE98),
                '4', hex(0xAA946C)};
        paint(eggs, 1, 8, new String[] {
                "..eeee..",
                ".e1112o.",
                "e1W1223o",
                "e1112234",
                "e1122334",
                ".o23344o",
                "..oooo.."}, shell);
        paint(eggs, 8, 8, new String[] {
                "..eee..",
                ".e112o.",
                "e1W122o",
                "e11223o",
                "e12233o",
                "e22334o",
                ".o344o.",
                "..ooo.."}, shell);
        paint(eggs, 5, 1, new String[] {
                "..eee..",
                ".e112o.",
                "e1W122o",
                "e11122o",
                "e11223o",
                "e12233o",
                "e22334o",
                ".o334o.",
                "..ooo.."}, shell);
        // The species shows through each shell as a tint low on its far side.
        int faint = argb(0x70, 255, 255, 255);
        int strong = argb(0xA0, 255, 255, 255);
        paint(eggOverlay, 7, 5, new String[] {
                "..a",
                ".ab",
                "abb"}, 'a', faint, 'b', strong);
        paint(eggOverlay, 3, 11, new String[] {
                "..a",
                ".ab",
                "abb"}, 'a', faint, 'b', strong);
        paint(eggOverlay, 11, 11, new String[] {
                "..a",
                ".ab",
                "abb"}, 'a', faint, 'b', strong);
        eggs.save("item/ant_egg");
        eggOverlay.save("item/ant_egg_overlay");
        // Larvae: three plump ringed grubs, each with its head in the species' colour.
        Img larvae = item();
        Img larvaOverlay = item();
        Object[] grub = {'e', hex(0x8C7A5C), 'o', hex(0x54452F), 'W', hex(0xFFFFFF), '1', hex(0xFCF8EA), '2', hex(0xF0E6CC), '3', hex(0xDCCBA4),
                '4', hex(0xB89F74), 's', hex(0xC4AE84)};
        String[] grubA = {
                "..eeeeee..",
                ".e1W1121eo",
                "e11s12s22o",
                "e12s22s33o",
                ".o2s33s4o.",
                "..oooooo.."};
        String[] grubB = {
                "..eeeeee..",
                ".e1W1212eo",
                "e11s12s12o",
                "e22s23s23o",
                ".o3s34s4o.",
                "..oooooo.."};
        String[] grubHead = {"ab", "bc"};
        Object[] headTint = {'a', gray(255), 'b', gray(226), 'c', gray(192)};
        paint(larvae, 5, 0, grubA, grub);
        paint(larvaOverlay, 6, 2, grubHead, headTint);
        paint(larvae, 0, 5, grubB, grub);
        paint(larvaOverlay, 7, 7, grubHead, headTint);
        paint(larvae, 5, 10, grubA, grub);
        paint(larvaOverlay, 6, 12, grubHead, headTint);
        larvae.save("item/ant_larva");
        larvaOverlay.save("item/ant_larva_overlay");
        // Ant Food: a heap of sweet seed pellets with a leaf laid on it.
        Img food = item();
        Object[] grain = {'e', hex(0x7A5A26), 'o', hex(0x4A3418), 'W', hex(0xFFF6D0), '1', hex(0xF4DC9C), '2', hex(0xDDBB70), '3', hex(0xC29A52),
                '4', hex(0x96703A), 'g', hex(0x8CCB50), 'G', hex(0x5A9E36), 'd', hex(0x2E6A22)};
        String[] round5 = {
                ".eeo.",
                "eW12o",
                "e123o",
                "e234o",
                ".ooo."};
        String[] round6 = {
                ".eeeo.",
                "eW112o",
                "e1223o",
                "e2334o",
                ".oooo."};
        paint(food, 5, 2, round5, grain);
        paint(food, 2, 5, round6, grain);
        paint(food, 8, 5, round5, grain);
        paint(food, 0, 9, round5, grain);
        paint(food, 10, 9, round5, grain);
        paint(food, 4, 10, round6, grain);
        paint(food, 9, 0, new String[] {
                "...dd.",
                "..dgGd",
                ".dgGGd",
                "dgGGd.",
                ".ddd.."}, grain);
        food.save("item/ant_food");
        // Mineral Ant Food: pressed grey cubes, flecked with iron and redstone.
        Img mineral = item();
        Object[] pressed = {'e', hex(0x5A6472), 'o', hex(0x2E343E), 'W', hex(0xFFFFFF), '1', hex(0xE4EAF0), '2', hex(0xC0C8D2), '3', hex(0x98A2AE),
                '4', hex(0x6E7786), 'R', hex(0xE0352B), 'u', hex(0xC08A58)};
        paint(mineral, 4, 1, new String[] {
                ".eeeee.",
                "eW1112o",
                "e11122o",
                "e3333uo",
                "e3R344o",
                "e34444o",
                ".ooooo."}, pressed);
        paint(mineral, 0, 7, new String[] {
                ".eeeee.",
                "eW1112o",
                "e1u122o",
                "e33333o",
                "e33344o",
                "e34u44o",
                ".ooooo."}, pressed);
        paint(mineral, 7, 8, new String[] {
                ".eeeeee.",
                "eW11122o",
                "e111R22o",
                "e333333o",
                "e3u3444o",
                "e344444o",
                ".oooooo."}, pressed);
        mineral.save("item/mineral_ant_food");
        // Crystal Ant Food: violet pellets with shards of crystal standing in them.
        Img crystal = item();
        paint(crystal, 0, 0, new String[] {
                "................",
                "......eo........",
                ".....eW2o...e...",
                ".....e123o.eWo..",
                "..e..e1234oe12o.",
                ".eWo.e1234oe123o",
                ".e12oe2234oe234o",
                ".e123e2334o234o.",
                ".e2334oo4oo34o..",
                "..eeeoeeeoeeeo..",
                ".eW12oW112oW12o.",
                ".e1Y3o1223o123o.",
                ".e234o2Y34o2Y4o.",
                "..ooo.oooo.ooo..",
                "................",
                "................"},
                'e', hex(0x5A318F), 'o', hex(0x341A56), 'W', hex(0xFFFFFF), '1', hex(0xF3D8FF), '2', hex(0xC489F7), '3', hex(0x9054CE),
                '4', hex(0x6A3AA6), 'Y', hex(0xFFE27A));
        crystal.save("item/crystal_ant_food");
        // Nether Ant Food: lumps of wart with embers alive in them.
        Img nether = item();
        Object[] wart = {'e', hex(0x7A1410), 'o', hex(0x3E0808), 'W', hex(0xFFB0A0), '1', hex(0xF0604A), '2', hex(0xC8301E), '3', hex(0x961812),
                '4', hex(0x680E0E), 'Y', hex(0xFFE27A), 'y', hex(0xFF9A2A)};
        paint(nether, 4, 1, new String[] {
                "..eeeo..",
                ".eW112o.",
                "e11y223o",
                "e1yY233o",
                "e22y334o",
                "e233344o",
                ".o3444o.",
                "..oooo.."}, wart);
        paint(nether, 0, 7, new String[] {
                "..eeeo..",
                ".eW112o.",
                "e112223o",
                "e122y33o",
                "e22yY34o",
                "e233y44o",
                ".o3444o.",
                "..oooo.."}, wart);
        paint(nether, 8, 8, new String[] {
                "..eeo..",
                ".eW12o.",
                "e1y223o",
                "eyY233o",
                "e2y334o",
                "e23344o",
                ".oooo.."}, wart);
        nether.save("item/nether_ant_food");
        royalJelly();
        // Nuptial Pheromone: a corked conical flask of pink scent, a heart of light in it.
        Img pheromone = item();
        paint(pheromone, 0, 0, new String[] {
                "................",
                "......NNNn......",
                "......NKkn......",
                ".....EHHHbO.....",
                "......EHbO......",
                "......EHbO......",
                "......EabO......",
                ".....EHaabO.....",
                "....EHppppcO....",
                "....E112223Q....",
                "...EH1h2h233Q...",
                "..EH11hhh2334Q..",
                "..E1122h23344Q..",
                "..Q1222333444Q..",
                "...QQQQQQQQQQ...",
                "................"},
                and(and(GLASS, CORK), 'p', hex(0xFFE0F2), '1', hex(0xFFB0DC), '2', hex(0xF07CC0), '3', hex(0xD0509A), '4', hex(0x9A2E6A),
                        'h', hex(0xFFF4FA), 'Q', hex(0x5A1A40)));
        pheromone.save("item/nuptial_pheromone");
        // Evolution Catalyst: a violet orb with a spark of change alight in it, throwing motes.
        Img catalyst = item();
        paint(catalyst, 0, 0, new String[] {
                "............y...",
                "...........yWy..",
                ".....eeeee..y...",
                "...ee44443oo....",
                "..e4555Y4332o...",
                "..e455YY43322o..",
                ".e455YWWY33221o.",
                ".e44YWWWWY3221o.",
                ".e443YWWY32211o.",
                ".e4333YY322111o.",
                ".e33322Y221111o.",
                "..o322222111oo..",
                "..o2222111110...",
                ".y.oo11111oo....",
                ".....ooooo......",
                "................"},
                'e', hex(0x5A318F), 'o', hex(0x2E1250), '0', hex(0x2E1250), '1', hex(0x4A1E82), '2', hex(0x6E36B4), '3', hex(0x9458DC),
                '4', hex(0xBC8CF4), '5', hex(0xE4CCFF), 'W', hex(0xFFFFFF), 'Y', hex(0xFFF2A8), 'y', hex(0xF2C94A));
        catalyst.save("item/evolution_catalyst");
        // Genetic Reroll Serum: a syringe, its barrel half full of green.
        Img serum = item();
        paint(serum, 0, 0, new String[] {
                "................",
                "...........eH...",
                "............Hm..",
                ".......eH...HmN.",
                "........HH.HN.o.",
                ".......eGmmN....",
                "......ePPamN....",
                ".....e11PPbNN...",
                "....eW122Po.o...",
                "...e11233o......",
                "....o233o.......",
                "...Hmo3o........",
                "...nN.o.........",
                "..n.............",
                ".n..............",
                "................"},
                'e', hex(0x567C8C), 'o', hex(0x2A4452), 'n', hex(0xC9D2DC), 'N', hex(0x5A6472), 'H', hex(0xE4EAF0), 'm', hex(0x8792A0),
                'G', hex(0xEAF6F8), 'W', hex(0xFFFFFF), 'a', hex(0xC6E2EC), 'b', hex(0x8FB6C6), 'P', hex(0x3A4048),
                '1', hex(0xB6FFD0), '2', hex(0x4EE89A), '3', hex(0x1FA868));
        serum.save("item/reroll_serum");
        // Chitin Plate: one shed plate, arched, with a ridge down its middle and its growth lines.
        Img plate = item();
        paint(plate, 0, 0, new String[] {
                "................",
                "....eeeeeeee....",
                "..eeWWLLLLccOO..",
                ".eWLLLLcWdCCCdO.",
                ".eLLLccLWdCCCdO.",
                ".eLccCcLWDCCddO.",
                ".eLCddCLWDCddDO.",
                ".ecCCCdcWDdCCDO.",
                "..eCCCCcWDCCdO..",
                "..eCddCCLDCdDO..",
                "...OCCdCLDCdO...",
                "...OdCCCLDdDO...",
                "....OdCCLDDO....",
                ".....OdCLDO.....",
                "......ODDO......",
                ".......OO......."},
                'O', CH_OUT, 'e', hex(0x5A3418), 'D', CH_DARK, 'd', mix(CH_DARK, CH_BASE, 0.5), 'C', CH_BASE,
                'c', mix(CH_BASE, CH_LIGHT, 0.5), 'L', CH_LIGHT, 'W', CH_SHINE);
        plate.save("item/chitin_plate");
        // Hardened Chitin: the plate baked grey and thick, its corners squared, a crack run through it.
        Img hardened = item();
        paint(hardened, 0, 0, new String[] {
                "................",
                "...eeeeeeeeee...",
                "..eWWLLLLLLLcCo.",
                ".eWLccccccccCCDo",
                ".eLcLLLLLLLcdCDo",
                ".eLcLccccckCdCDo",
                ".eLcLccCCkCCdCDo",
                ".eLcLcCCCCkCdCDo",
                ".eLcLCCCCCkkdCDo",
                ".eLcCCCCCCCCdCDo",
                "..eCdddddddddDo.",
                "..eCCCCCCCCCCDo.",
                "...oDCCCCCCDDo..",
                "....oDDDDDDDo...",
                ".....ooooooo....",
                "................"},
                'e', hex(0x4A3A30), 'o', rgb(42, 30, 24), 'k', rgb(58, 44, 36), 'D', rgb(74, 58, 48), 'd', rgb(92, 74, 61), 'C', rgb(110, 90, 74),
                'c', rgb(130, 109, 93), 'L', rgb(149, 128, 112), 'W', rgb(200, 180, 158));
        hardened.save("item/hardened_chitin");
        // Infernal Chitin: a plate fired in the Nether, its edge burnt to points, ember alight in its seams.
        Img infernal = item();
        paint(infernal, 0, 0, new String[] {
                "................",
                "..e....ee....e..",
                ".eWe..eWLo..eLo.",
                ".eLLeeLLCCooCCo.",
                ".eLLLLCCyCCCCDo.",
                ".eLCCCCyYCCCDDo.",
                ".eLCCCyYyCCCDDo.",
                "..eCCyYCCyCCDo..",
                "..eCCCyCCYyDDo..",
                "..eCCCCyCyYDDo..",
                "...oCCCyYCyDo...",
                "...oDCCCyCDDo...",
                "....oDCCCDDo....",
                ".....oDDDDo.....",
                "......oooo......",
                "................"},
                'e', rgb(110, 22, 10), 'o', rgb(70, 14, 8), 'D', rgb(130, 30, 14), 'C', rgb(186, 60, 20), 'L', rgb(236, 120, 40),
                'W', rgb(255, 210, 110), 'y', rgb(255, 168, 48), 'Y', rgb(255, 236, 160));
        infernal.save("item/infernal_chitin");
        // Void Chitin: a plate from the End, its far edge coming away into nothing, stars deep in it.
        Img voidPlate = item();
        paint(voidPlate, 0, 0, new String[] {
                "................",
                "....eeeeeeee....",
                "..eeWWLLLLCCoo..",
                ".eWLLLCCsCCCCDo.",
                ".eLLCCCCCCCsCDo.",
                ".eLCCsCCCCCCDDo.",
                ".eLCCCCCCsCCDo..",
                ".eCCCCCCCCCDo..t",
                "..eCCsCCCCDDo.tT",
                "..eCCCCCCCDo...t",
                "...oCCCCsDo.o...",
                "...oDCCCCDo.....",
                "....oDCCDo..oo..",
                ".....oDDo..oDo..",
                "......oo....o...",
                "................"},
                'e', rgb(58, 34, 96), 'o', rgb(16, 8, 26), 'D', rgb(40, 20, 66), 'C', rgb(70, 40, 110), 'L', rgb(120, 80, 170),
                'W', rgb(214, 170, 255), 's', rgb(236, 220, 255), 't', rgb(60, 150, 130), 'T', rgb(150, 240, 200));
        voidPlate.save("item/void_chitin");
        upgradeTablets();
        upgradeIcons();
        // Genetic Circuit: a green board, gold tracks to a chip that carries the helix's two colours.
        Img circuit = item();
        paint(circuit, 0, 0, new String[] {
                "................",
                "................",
                "..eeeeeeeeeee...",
                ".e12222222223o..",
                ".e2y3333y3334o..",
                ".e2y3KKKKy334o..",
                ".e23yKCkKyyy4o..",
                ".e2yyKkMK3334o..",
                ".e233KKKKyy34o..",
                ".e2y33y33y3y4o..",
                ".e3yy3y33y334o..",
                ".e34444444444o..",
                ".oYoYoYoYoYoYo..",
                "..d.d.d.d.d.d...",
                "................",
                "................"},
                'e', hex(0x1D6A38), 'o', hex(0x0B3018), '1', hex(0x7EDC8A), '2', hex(0x3FAE5E), '3', hex(0x2A8A48), '4', hex(0x1D6A38),
                'Y', hex(0xFFE27A), 'y', hex(0xE0A830), 'd', hex(0x9A6A14), 'K', hex(0x1E2028), 'k', hex(0x3A3E4A), 'C', HELIX_A, 'M', HELIX_B);
        circuit.save("item/genetic_circuit");
        // Crystal Core: a cut crystal held in a ring of dark metal by four amethyst claws.
        Img crystalCore = item();
        paint(crystalCore, 0, 0, new String[] {
                "................",
                ".....eeeeee.....",
                "...eeMmSSmMoo...",
                "..eMmSoooosmMo..",
                "..emSo4W33osmo..",
                ".eMSo4W3322osMo.",
                ".eSo4433222oSso.",
                ".eSo4332221osso.",
                ".eSo3322211osso.",
                ".eso3222111osso.",
                ".eMso22111ossMo.",
                "..emso2111ossmo.",
                "..oMmsooooosmMo.",
                "...ooMmssmmMoo..",
                ".....oooooo.....",
                "................"},
                'e', hex(0x4E4E5A), 'o', hex(0x1A1A22), 'S', hex(0x9090A0), 's', hex(0x4E4E5A), 'M', hex(0xC489F7), 'm', hex(0x7C4CC0),
                'W', hex(0xFFFFFF), '4', hex(0xC6FAF4), '3', hex(0x74E4E0), '2', hex(0x30BDC4), '1', hex(0x1A8793));
        crystalCore.save("item/crystal_core");
        // Ant Identification Book: a field guide bound in chitin-brown hide, a gold ant on its cover, a marker hanging out.
        Img book = item();
        paint(book, 0, 0, new String[] {
                "................",
                "..eeeeeeeeee....",
                ".eDLLcccccccPo..",
                ".eDLccCCCCCCPo..",
                ".eDcCCgCCgCCPo..",
                ".eDcCCCggCCCPo..",
                ".eDcCgCGGCgCPo..",
                ".eDcCCgGggCCPo..",
                ".eDCCgCGGCgCPo..",
                ".eDCCCgGGgCCPo..",
                ".eDCCgCGgCgCPo..",
                ".eDCCCCCCCCdPo..",
                ".eDddddddddDpo..",
                ".oPPPPPPPPPPpo..",
                "..oooooRroooo...",
                ".......Rr......."},
                'e', hex(0x4A2A14), 'o', hex(0x2A160A), 'D', hex(0x5E3418), 'd', hex(0x70401E), 'C', hex(0x804A24), 'c', hex(0xA06432),
                'L', hex(0xC08448), 'P', hex(0xF4ECD6), 'p', hex(0xC8BA98), 'G', hex(0xFFE27A), 'g', hex(0xE0A830),
                'R', hex(0xE0355F), 'r', hex(0xA01E46));
        book.save("item/ant_identification_book");
        // Colony Scanner: a handheld with an aerial; its screen sweeps for a colony and has found one.
        Img scanner = item();
        paint(scanner, 0, 0, new String[] {
                "............r...",
                "...........kR...",
                "..OOOOOOOOOk....",
                ".OWLLLLLLLSDo...",
                ".OLkkkkkkkkDo...",
                ".OLkgGggggkDo...",
                ".OLkggGgBgkDo...",
                ".OLkgggGggkDo...",
                ".OLkGgggGgkDo...",
                ".OSkkkkkkkkDo...",
                ".oSSSSSSSDDDo...",
                "..oSrSaSSDDo....",
                "...oSSSSDDo.....",
                "...oSSDDDDo.....",
                "....oooooo......",
                "................"},
                'O', hex(0x4C5462), 'o', hex(0x2A2E3A), 'W', hex(0xFFFFFF), 'L', hex(0xD6DCE4), 'S', hex(0xAEB6C2), 'D', hex(0x6E7786),
                'k', hex(0x0E2A1A), 'g', hex(0x16482A), 'G', hex(0x4EE07A), 'B', hex(0xD8FFE4), 'r', hex(0xE0352B), 'R', hex(0xFF8A7A),
                'a', hex(0xF4CC4E));
        scanner.save("item/colony_scanner");

        gemFragments();
        wildAntSpawnEgg();
        // Species Upgrade: the upgrades' tablet in a chitin frame, with a tinted gem in its field.
        tablet(new int[] {CH_SHINE, CH_LIGHT, CH_BASE, CH_DARK}, CH_OUT, 0).save("item/species_upgrade");
        Img speciesGem = item();
        paint(speciesGem, 3, 3, new String[] {
                "..........",
                "..oooooo..",
                ".oWAABBCo.",
                "oWAABBCCDo",
                ".oABBCCDo.",
                "..oBCCDo..",
                "...oCDo...",
                "....oo....",
                ".........."},
                'o', gray(84), 'W', gray(255), 'A', gray(236), 'B', gray(206), 'C', gray(170), 'D', gray(132));
        speciesGem.save("item/species_upgrade_overlay");
        // Rally Pheromone: the tube full of a burning orange scent, bright at its top.
        Img rally = tube();
        paint(rally, 0, 0, CORK_ROWS, CORK);
        paint(rally, 0, 6, new String[] {
                "........f.......",
                ".....FFFFFf.....",
                ".....F11222.....",
                ".....1W1223.....",
                ".....112233.....",
                ".....12233W.....",
                ".....122334.....",
                ".....223344.....",
                "......3344......"},
                'F', hex(0xFFE9A8), 'f', hex(0xFFC860), 'W', hex(0xFFF6D8),
                '1', hex(0xFFB648), '2', hex(0xF58A2A), '3', hex(0xE0601C), '4', hex(0xB83E12));
        rally.save("item/rally_pheromone");
        // A Guard Ant: a red seal, a soldier with its jaws open.
        Img guard = tube();
        paint(guard, 0, 0, new String[] {
                "................",
                ".....NNNNNn.....",
                "....NRRrrrdn....",
                "....NrrrrdDn...."},
                'N', hex(0x7A1A14), 'n', hex(0x3E0A0A), 'R', hex(0xF27A5C), 'r', hex(0xCC3A2A), 'd', hex(0x96201A), 'D', hex(0x6A1212));
        paint(guard, 0, 5, new String[] {
                ".....m....m.....",
                ".....mLLCDm.....",
                "......LCCD......",
                ".....k.CD.k.....",
                "......kCDk......",
                ".....k.CD.k.....",
                ".......LD.......",
                "......LCDD......",
                ".......CD.......",
                "................"},
                'm', hex(0x34140C), 'k', hex(0x34140C), 'L', hex(0xD06A34), 'C', hex(0x9E3C1C), 'D', hex(0x6A2414));
        guard.save("item/guard_ant");
    }

    // --- Upgrade tablets ---

    static final int[] TABLET_FIELD = ramp(0x1C110B, 0x24160F, 0x38241A, 0x432C1F, 0x4E3524);

    /**
     * An upgrade's tablet, seen a little from above: a sunk dark field in a raised frame with cut corners, lit from the
     * top left. The frame's four colours are glint, light, mid and dark; {@code rim} is the outline on the lit side.
     * The tier's pips are notches of light in the tablet's near edge.
     */
    static Img tablet(int[] frame, int rim, int pips) {
        Img img = item();
        paint(img, 0, 0, new String[] {
                "................",
                "...OOOOOOOOOO...",
                "..OWWAAAABAAAo..",
                ".OAAsssssssfBCo.",
                ".OWsfffffffffCo.",
                ".OAsffmmfffffCo.",
                ".OAsfmffffmffCo.",
                ".OAsffffffmmfCo.",
                ".OBsfffmfffffCo.",
                ".OAsffmmffffeCo.",
                ".OAsfffffffeeCo.",
                ".OABeeeeeeeeCCo.",
                "..oBBBBABBBBCo..",
                "..oCCCCCCCCCCo..",
                "...oooooooooo...",
                "................"},
                'O', rim, 'o', hex(0x140C08), 'W', frame[0], 'A', frame[1], 'B', frame[2], 'C', frame[3],
                's', TABLET_FIELD[1], 'f', TABLET_FIELD[2], 'm', TABLET_FIELD[3], 'e', TABLET_FIELD[4]);
        for (int pip = 0; pip < pips; pip++) {
            img.set(4 + pip * 2, 13, frame[0]);
        }
        return img;
    }

    /** item/upgrade_base (a blank tablet in a chitin frame, its socket empty) and item/upgrade_board_1..4 (iron, gold, diamond, amethyst frames). */
    static void upgradeTablets() {
        Img base = tablet(new int[] {CH_SHINE, CH_LIGHT, CH_BASE, CH_DARK}, CH_OUT, 0);
        paint(base, 3, 3, new String[] {
                "..........",
                "....ee....",
                "...esse...",
                "..es..se..",
                ".es....se.",
                "..e....e..",
                "...e..e...",
                "....ee....",
                ".........."},
                'e', hex(0x6E4C30), 's', TABLET_FIELD[0]);
        base.save("item/upgrade_base");
        int[][] frames = {
                ramp(0xF2F5F7, 0xC3C9D0, 0x8F97A3, 0x5D6571),
                ramp(0xFFF4B0, 0xF4CC4E, 0xC39028, 0x80570F),
                ramp(0xDFFFFA, 0x82E8E1, 0x3FB5B9, 0x1F7682),
                ramp(0xF3D8FF, 0xC489F7, 0x9054CE, 0x5A318F)};
        int[] rims = {hex(0x3A4048), hex(0x4E3408), hex(0x10464E), hex(0x341A56)};
        for (int tier = 1; tier <= 4; tier++) {
            tablet(frames[tier - 1], rims[tier - 1], tier).save("item/upgrade_board_" + tier);
        }
    }

    /** item/upgrade_icon_<type>: a pictogram per upgrade type for the tablet's field (10 x 9, from 3,3). */
    static void upgradeIcons() {
        upgradeIcon("speed", new String[] {
                "..........",
                ".WL..WL...",
                "..LL..LL..",
                "...LL..LL.",
                "....YY..YY",
                "...YY..YY.",
                "..YD..YD..",
                ".DD..DD...",
                ".........."},
                'W', hex(0xFFF8C0), 'L', hex(0xFFE25A), 'Y', hex(0xF0B429), 'D', hex(0xB87414));
        upgradeIcon("food_efficiency", new String[] {
                "...KKK..gG",
                "..KWLLKgG.",
                "..KLLYK...",
                "..KLYDK...",
                ".KKKKKKKK.",
                "KWLLKKWLLK",
                "KLLYKKLLYK",
                "KLYDKKLYDK",
                ".KKK..KKK."},
                'K', hex(0x4A3418), 'W', hex(0xF8EABC), 'L', hex(0xDDBB70), 'Y', hex(0xC29A52), 'D', hex(0x96703A),
                'g', hex(0x8CCB50), 'G', hex(0x5A9E36));
        upgradeIcon("simulation", new String[] {
                "...RRRR...",
                "..RWWWWr..",
                ".RWWHWWLr.",
                ".RWWHWWLr.",
                ".RWWHHHLr.",
                ".RWWWWLLr.",
                ".rLWWLLLr.",
                "..rLLLLr..",
                "...rrrr..."},
                'R', hex(0xE8C45A), 'r', hex(0x9A6E22), 'W', hex(0xF4F6F8), 'L', hex(0xC4CCD6), 'H', hex(0x2A2E3A));
        upgradeIcon("storage", new String[] {
                "..........",
                ".KKKKKKKK.",
                "KLLLLLLLLK",
                "KBiBBBBiBK",
                "KDiDIIDiDK",
                "KBiBIIBiBK",
                "KbibBBbibK",
                "KbibbbbibK",
                ".KKKKKKKK."},
                'K', hex(0x4A2E14), 'L', hex(0xD9A860), 'B', hex(0xB07E3E), 'b', hex(0x946630), 'D', hex(0x6E4820),
                'I', hex(0xDCE0E6), 'i', hex(0x8E96A2));
        upgradeIcon("breeding", new String[] {
                "..KKK.H.H.",
                ".KWPPHHHhh",
                "KWPPPPhhd.",
                "KPPPPPpd..",
                "KPPPPPppK.",
                "KPPPPpppK.",
                "KpPPpppqK.",
                ".KpppqqK..",
                "..KKKKK..."},
                'K', hex(0x6A5E48), 'W', hex(0xFFFFFF), 'P', hex(0xF4EFE2), 'p', hex(0xD9D0BC), 'q', hex(0xB3A78E),
                'H', hex(0xFF7A96), 'h', hex(0xE0355F), 'd', hex(0xA01E46));
        upgradeIcon("genetic", new String[] {
                "..CRRRRm..",
                "...CrrM...",
                "....CM....",
                "...MrrC...",
                "..MRRRRc..",
                "...Mrrc...",
                "....MC....",
                "...CrrM...",
                "..CRRRRm.."},
                'C', HELIX_A, 'c', hex(0x2A8FB0), 'M', HELIX_B, 'm', hex(0x9A2FB8), 'R', hex(0xE8E4F0), 'r', hex(0x9A94B0));
        upgradeIcon("hunting", new String[] {
                ".LL....rr.",
                "LR......Rr",
                "LRL....rRr",
                ".LR....Rr.",
                ".LRL..rRr.",
                "..LR..Rr..",
                "..LRLrRr..",
                "...RRRr...",
                "...rddd..."},
                'L', hex(0xFFD9B0), 'R', hex(0xE07A4A), 'r', hex(0xB24A28), 'd', hex(0x6E2412));
        upgradeIcon("automation", new String[] {
                "...LLS....",
                ".L.LSS.S..",
                "..LLSSs...",
                "LLLSKSSss.",
                "LSSKKKSss.",
                "SSSSKssss.",
                "..SSsss...",
                ".S.sss.s..",
                "...sss...."},
                'L', hex(0xE6EAF0), 'S', hex(0xAEB6C2), 's', hex(0x6E7786), 'K', hex(0x2A2E3A));
        upgradeIcon("population", new String[] {
                "..a....a..",
                "...a..a...",
                "....HH....",
                ".l..Hh..l.",
                "..l.TT.l..",
                ".ll.Tt.ll.",
                "...GGGg...",
                ".l.GGgg.l.",
                "....gg...."},
                'a', hex(0xC08A58), 'l', hex(0xC08A58), 'H', hex(0xFFC680), 'h', hex(0xE89A4C), 'T', hex(0xE89A4C), 't', hex(0xC87A34),
                'G', hex(0xF4B060), 'g', hex(0xC87A34));
        upgradeIcon("evolution", new String[] {
                "....L.....",
                "....L...L.",
                "...LWL....",
                "..LWWWY...",
                "LLWWWWWYY.",
                "..YWWWD...",
                "...YWD....",
                ".L..D.....",
                "....D....."},
                'W', hex(0xFFFFFF), 'L', hex(0xFFF2A8), 'Y', hex(0xF2C94A), 'D', hex(0xC08E26));
        // Two posts and the reach between them, arrowed at both ends.
        upgradeIcon("range", new String[] {
                "..........",
                ".W......W.",
                ".L......L.",
                ".L.h..h.L.",
                ".LhCCCChL.",
                ".S.c..c.S.",
                ".S......S.",
                ".D......D.",
                ".........."},
                'W', hex(0xFFFFFF), 'L', hex(0xD8F0FF), 'S', hex(0x9CC4D8), 'D', hex(0x5A8AA4),
                'h', hex(0xFFF2A8), 'C', hex(0xF2C94A), 'c', hex(0xC08E26));
    }

    static void upgradeIcon(String type, String[] rows, Object... colors) {
        Img img = item();
        paint(img, 3, 3, rows, colors);
        img.save("item/upgrade_icon_" + type);
    }

    // --- Small items ---

    /** item/royal_jelly: a squat glass jar of creamy jelly under a dome of sealing wax. */
    static void royalJelly() {
        Img img = item();
        paint(img, 0, 0, new String[] {
                "................",
                ".....OOOOOO.....",
                "....OHhhhhdo....",
                "....Ohhhhddo....",
                "....ooddddoo....",
                ".....oGggGo.....",
                "....oG1111go....",
                "...oG112222go...",
                "...oGW22332go...",
                "...oGw23333go...",
                "...oGw33344go...",
                "...oG233444go...",
                "...og334445go...",
                "....og4455go....",
                ".....oooooo.....",
                "................"},
                'O', hex(0x6E3A10), 'o', hex(0x3E2A1C), 'H', hex(0xF0C070), 'h', hex(0xC8882A), 'd', hex(0x96581A),
                'G', hex(0xD6ECF2), 'g', hex(0x8FB0BE), 'W', hex(0xFFFFFF), 'w', hex(0xEAF6F8),
                '1', hex(0xFFF8D8), '2', hex(0xFCEBA6), '3', hex(0xF4D478), '4', hex(0xE2B450), '5', hex(0xBC8A30));
        img.save("item/royal_jelly");
    }

    /** item/diamond_fragment and item/emerald_fragment: splinters of the gem, each its own break. */
    static void gemFragments() {
        Img diamond = item();
        paint(diamond, 0, 0, new String[] {
                "................",
                "................",
                ".........oo.....",
                "........oW3o....",
                ".......oW432o...",
                "......o44332o...",
                ".....o443321o...",
                "....o4433221o...",
                "....o433221o....",
                "....o33221o.oo..",
                ".....o221o.o43o.",
                "......o1o.o4321o",
                ".......o..o321o.",
                "...........ooo..",
                "................",
                "................"},
                'o', hex(0x0E4F5C), '1', hex(0x1A8793), '2', hex(0x30BDC4), '3', hex(0x74E4E0), '4', hex(0xC6FAF4), 'W', hex(0xFFFFFF));
        diamond.save("item/diamond_fragment");
        Img emerald = item();
        paint(emerald, 0, 0, new String[] {
                "................",
                "................",
                "................",
                "....oooooo......",
                "...o444333o.....",
                "..o4W333322o....",
                "..o43333221o....",
                "..o4333221o.....",
                "..o333221o..oo..",
                "...o3221o..o43o.",
                "....o21o...o321o",
                ".....oo.....o21o",
                ".............oo.",
                "................",
                "................",
                "................"},
                'o', hex(0x0B4A1E), '1', hex(0x12812F), '2', hex(0x21B84A), '3', hex(0x62E07E), '4', hex(0xBDF8C8), 'W', hex(0xFFFFFF));
        emerald.save("item/emerald_fragment");
    }

    /** item/wild_ant_spawn_egg: an egg in an ant's make: feelers, six legs, eyes, and the three parts of its body. */
    static void wildAntSpawnEgg() {
        Img img = item();
        paint(img, 0, 0, new String[] {
                "..k..........k..",
                "...k........k...",
                "...k..OOOO..k...",
                "....kOLLCCOk....",
                "....OLWLCCCO....",
                "...OLeELCeECO...",
                "..kOLEECCEEDOk..",
                ".k.ODDDDDDDDO.k.",
                "...OLLCCCCCDO...",
                ".kkOLCCCCCDDOkk.",
                "...ODDDDDDDDO...",
                "..kOLLCLCCDDOk..",
                ".k..OLLCCCDO..k.",
                "....OCCDDDDO....",
                ".....OOOOOO.....",
                "................"},
                'k', hex(0x6A3C1E), 'O', CH_OUT, 'D', CH_DARK, 'C', CH_BASE, 'L', CH_LIGHT, 'W', CH_SHINE, 'E', CH_EYE, 'e', CH_EYE_SHINE);
        img.save("item/wild_ant_spawn_egg");
    }

    // --- The Upgrade Station's bench ---

    static final int[] BENCH = ramp(0x5A3E24, 0x73512E, 0x8C663A, 0xA57C48, 0xBC9358, 0xD0AA6C);

    /** block/upgrade_station_top (two boards keyed together, a chitin plate, an awl, a dab of resin) and _side (its edge over a drawer). */
    static void upgradeStation() {
        Object[] colors = {'a', BENCH[0], 'b', BENCH[1], 'c', BENCH[2], 'd', BENCH[3], 'e', BENCH[4], 'f', BENCH[5],
                'O', CH_OUT, 'D', CH_DARK, 'C', CH_BASE, 'L', CH_LIGHT, 'W', CH_SHINE,
                'h', hex(0xF0E8D4), 'I', hex(0x8E98A4), 'i', hex(0xD0D6DC), 'r', hex(0xF0BE62), 'R', hex(0xCC7F20), 'q', hex(0x9A520F)};
        Img top = new Img(16, 16);
        paint(top, 0, 0, new String[] {
                "abbbbcbbbbbcbbba",
                "bdddeeedddddddcb",
                "bdeedddcccOOOddb",
                "bddddddddOWLCOdb",
                "bcccddeeeOLCCOdb",
                "bddddddddOCCDOeb",
                "bdaaadeedcOCOddb",
                "bcbabccccbcOcccb",
                "bdaaaddddddddddb",
                "bdddddeidddddfdb",
                "bdeeddidddcccddb",
                "bddddIdddddrRddb",
                "bccchbddeedRqddb",
                "bddhbdddddddddcb",
                "bddddeeedddcccdb",
                "abbbcbbbbbbcbbba"}, colors);
        top.save("block/upgrade_station_top");
        Img side = new Img(16, 16);
        paint(side, 0, 0, new String[] {
                "eeeedeeeeeedeeee",
                "dddcddddeedddcdd",
                "bbcbbbbbbbcbbbbb",
                "eeedeeeeeeeedeee",
                "ddeedddcdddddedd",
                "bcbbbbbbcbbbbbbb",
                "aaaaaaaaaaaaaaaa",
                "cbccccccccccccbc",
                "cbaaaaaaaaaaaabc",
                "cbaddddeeddddabc",
                "cbadeedLDdddcabc",
                "cbadddcDOdeedabc",
                "cbaddddddddddabc",
                "cbaaaaaaaaaaaabc",
                "cbccccccccccccbc",
                "bbabbbbbbbbbbabb"}, colors);
        side.save("block/upgrade_station_side");
    }

    // --- Brood piles ---

    /**
     * block/ant_egg_cluster and block/larva_cluster: sheets of small patches, one per face of the piles' boxes
     * (DataGen's cluster models pick them by UV). Three makes of egg at u 0, 4 and 8; grub beads at u 0 and 8, the head's at v 4.
     */
    static void broodClusters() {
        int[] pearl = ramp(0x9C927C, 0xB8AE96, 0xD2C9B2, 0xE6E0CF, 0xF4F1E8, 0xFFFFFF);
        int[][] makes = {pearl, ramp(0x9A8862, 0xB8A67C, 0xD2C298, 0xE6D9B4, 0xF3EACE, 0xFDF8E6),
                ramp(0x92805E, 0xB09C78, 0xCAB892, 0xDECFAC, 0xEEE2C6, 0xF9F2DE)};
        Img eggs = new Img(16, 16);
        eggs.fill(0, 0, 16, 16, pearl[3]);
        for (int make = 0; make < makes.length; make++) {
            int[] tones = makes[make];
            eggs.fill(make * 4, 0, make * 4 + 4, 9, tones[1]);
            // The sides (4 x 2: light above, the underside dark), the cap's side, the egg as it shows from above (4 x 4,
            // lit from the top left, its far rim in shadow), and a small egg's top (2 x 2).
            paint(eggs, make * 4, 0, new String[] {"4433", "2110", "54..", ".43.", "4542", "3431", ".21.", "54..", "42.."},
                    '0', tones[0], '1', tones[1], '2', tones[2], '3', tones[3], '4', tones[4], '5', tones[5]);
        }
        eggs.save("block/ant_egg_cluster");

        int[] cream = ramp(0x8E7A54, 0xA89268, 0xC4AE84, 0xDCC8A0, 0xEDDDBB, 0xF8EFD8);
        int[] head = ramp(0x6E4420, 0x8E5E30, 0xB07E48, 0xCFA066);
        Object[] creams = {'0', cream[0], '1', cream[1], '2', cream[2], '3', cream[3], '4', cream[4], '5', cream[5],
                'a', head[0], 'b', head[1], 'c', head[2], 'd', head[3]};
        Img larvae = new Img(16, 16);
        larvae.fill(0, 0, 16, 16, cream[3]);
        // A bead's side (2 x 3, the foot rows for a low bead) and its top (2 x 2); below them the head's.
        paint(larvae, 0, 0, new String[] {"54..54", "43..43", "21....", "......", "dc..dc", "cb..cb", "ba...."}, creams);
        paint(larvae, 8, 0, new String[] {"44..44", "33..43", "21....", "......", "dc..dc", "cb..ca", "ba...."}, creams);
        larvae.save("block/larva_cluster");
    }

    // --- The Liquid Chamber's pool ---

    /**
     * block/liquid_chamber_pool: the bowl's surface (7 x 5 at 0,0) with the bowl's wet rim, deep in the middle; the rest is
     * open liquid.
     */
    static void liquidPool() {
        int[] dew = ramp(0x2C4658, 0x3B5E70, 0x4E7B8C, 0x6B9AA8, 0x98BEC8, 0xD2E8EC);
        Img pool = new Img(16, 16);
        int[][] t = clusters(805, 3, 0.2, 0.05);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                pool.set(x, y, dew[1 + t[y][x]]);
            }
        }
        for (int[] dash : new int[][] {{10, 2}, {11, 2}, {13, 5}, {12, 12}, {13, 12}, {11, 14}}) {
            pool.set(dash[0], dash[1], dew[4]);
        }
        Object[] colors = {'T', hex(0xA66E52), 't', hex(0x7A4A36), 'k', hex(0x5C3526), '0', dew[0], '1', dew[1], '2', dew[2], '3', dew[3],
                '4', dew[4], '5', dew[5]};
        paint(pool, 0, 0, new String[] {
                "TTTTTTt",
                "T32234t",
                "T21503t",
                "T32123k",
                "ttttkkk"}, colors);
        pool.save("block/liquid_chamber_pool");
    }

    // --- The Generator's plasma ---

    /**
     * block/generator_plasma: the burning core, eight frames. The model shows the middle 8 x 8 on the core's ends and
     * rows 6-9 of it round the sides: a white-hot bar, two blue-white arcs circling it, and a flicker that moves along it.
     */
    static void plasma() {
        String[] heat = {
                "12233221",
                "23344332",
                "23444432",
                "34555543",
                "34555543",
                "23444432",
                "23344332",
                "12233221"};
        // The arcs' track: once round rows 6-9 of the window.
        List<int[]> track = new ArrayList<>();
        for (int x = 4; x <= 11; x++) {
            track.add(new int[] {x, 6});
        }
        track.add(new int[] {11, 7});
        track.add(new int[] {11, 8});
        for (int x = 11; x >= 4; x--) {
            track.add(new int[] {x, 9});
        }
        track.add(new int[] {4, 8});
        track.add(new int[] {4, 7});
        int frames = 8;
        Img img = new Img(16, 16 * frames);
        for (int f = 0; f < frames; f++) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean window = x >= 4 && x < 12 && y >= 4 && y < 12;
                    int tone = window ? heat[y - 4].charAt(x - 4) - '0' : hash(x, y, 7) % 5 == 0 ? 0 : 1;
                    img.set(x, f * 16 + y, FIRE[tone]);
                }
            }
            // The flicker: one white pixel that walks the bar and back, and a hot spot beside the bar.
            int[] walk = {5, 6, 7, 8, 9, 10, 9, 7};
            img.set(walk[f], f * 16 + 7 + f % 2, hex(0xFFFFFF));
            img.set(f % 2 == 0 ? 6 : 9, f * 16 + (f % 4 < 2 ? 6 : 9), FIRE[5]);
            for (int arc = 0; arc < 2; arc++) {
                int at = (f * track.size() / frames + arc * track.size() / 2) % track.size();
                int[] headAt = track.get(at);
                int[] tail = track.get((at + track.size() - 1) % track.size());
                img.set(tail[0], f * 16 + tail[1], TEAL[4]);
                img.set(headAt[0], f * 16 + headAt[1], TEAL[5]);
            }
        }
        img.save("block/generator_plasma");
        try {
            Files.writeString(TEX.resolve("block/generator_plasma.png.mcmeta"), "{\n  \"animation\": {\n    \"frametime\": 4\n  }\n}\n");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Wild nests ---

    /**
     * A wild nest's look: the soil of its mound and the ground round it (dark to light), the shape of its entrance,
     * the way the dug soil spills (radians, 0 = east, clockwise) and what else lies on it.
     */
    record WildNest(String id, int[] soil, int[] cover, int[][] hole, double spill, String trait) {}

    static final int[][] HOLE_ROUND = {{7, 7}, {8, 7}, {7, 8}, {8, 8}};
    static final int[][] HOLE_LOW = {{8, 8}, {9, 8}, {8, 9}, {9, 9}};
    static final int[][] HOLE_WEST = {{6, 7}, {7, 7}, {6, 8}, {7, 8}};
    static final int[][] HOLE_WIDE = {{6, 7}, {7, 7}, {8, 7}, {7, 8}, {8, 8}};
    static final int[][] HOLE_TALL = {{7, 6}, {7, 7}, {8, 7}, {8, 8}};
    static final int[][] HOLE_TALL_B = {{8, 6}, {8, 7}, {7, 7}, {7, 8}};
    static final int[][] HOLE_SLIT = {{6, 8}, {7, 7}, {8, 7}, {9, 6}};
    static final int[][] HOLE_SLIT_B = {{6, 6}, {7, 7}, {8, 7}, {9, 8}};
    static final int[][] HOLE_BEAN = {{7, 7}, {8, 7}, {8, 8}, {9, 8}};
    static final int[][] HOLE_BEAN_B = {{8, 7}, {9, 7}, {7, 8}, {8, 8}};
    static final int[][] HOLE_TWIN = {{6, 6}, {7, 6}, {8, 9}, {9, 9}};
    static final int[][] HOLE_TWIN_B = {{8, 6}, {9, 6}, {6, 9}, {6, 8}};
    static final int[][] HOLE_BIG = {{7, 7}, {8, 7}, {9, 7}, {7, 8}, {8, 8}, {9, 8}};
    static final int[][] HOLE_HOOK = {{7, 7}, {8, 7}, {7, 8}, {8, 8}, {8, 6}};

    static WildNest[] wildNestLooks() {
        return new WildNest[] {
            new WildNest("common", SOIL, ramp(0x4C7A30, 0x5E8E3A, 0x71A244, 0x88B854), HOLE_ROUND, 0.6, "grass"),
            new WildNest("wood", ramp(0x3E2A18, 0x533A20, 0x694B2A, 0x815E36, 0x9A7444, 0xB48C56),
                    ramp(0x4A3218, 0x5E421E, 0x77562A, 0x916C38), HOLE_TALL, 2.4, "thatch"),
            new WildNest("stone", ramp(0x38363A, 0x464448, 0x565357, 0x676468, 0x7A777A, 0x908D8F),
                    ramp(0x6C6E72, 0x7E8084, 0x909296, 0xA4A6AA), HOLE_SLIT, -0.8, "pebbles"),
            new WildNest("snow", SOIL_RAMPS[3], ramp(0xC4D4E0, 0xDAE5EE, 0xEDF3F7, 0xFFFFFF), HOLE_LOW, 3.6, "snow"),
            new WildNest("desert", ramp(0x9A7A46, 0xAE8C52, 0xC09E60, 0xD0B070, 0xDEC284, 0xEAD49A),
                    ramp(0xC9B37C, 0xD8C48E, 0xE4D3A0, 0xEFE2B6), HOLE_BEAN, 1.2, "ripples"),
            new WildNest("farmer", SOIL, ramp(0xA89878, 0xC4B696, 0xDCD0B4, 0xF0E8D2), HOLE_WIDE, -2.2, "fungus"),
            new WildNest("jungle", ramp(0x2A1C12, 0x3A281A, 0x4C3522, 0x5E432B, 0x705236, 0x846444),
                    ramp(0x2F6A1E, 0x3F8226, 0x529A2E, 0x6CB63E), HOLE_TWIN, 0.2, "vines"),
            new WildNest("swamp", ramp(0x2C2A2E, 0x39373A, 0x474347, 0x565155, 0x666064, 0x787174),
                    ramp(0x46522C, 0x566436, 0x677740, 0x7E8E50), HOLE_BEAN_B, 2.9, "puddle"),
            new WildNest("savanna", ramp(0x5E3A20, 0x74482A, 0x8A5834, 0xA06A40, 0xB47C4E, 0xC89260),
                    ramp(0x8A8440, 0xA09A4C, 0xB6B05A, 0xCCC670), HOLE_SLIT_B, -1.3, "tufts"),
            new WildNest("shore", ramp(0x7E7460, 0x92886F, 0xA69C80, 0xB8AE92, 0xC8BFA4, 0xD8D0B8),
                    ramp(0xD2C290, 0xDFD1A2, 0xEADDB4, 0xF4EACA), HOLE_WEST, 4.2, "shells"),
            new WildNest("blossom", SOIL, ramp(0x5A8E3C, 0x6CA246, 0x80B652, 0x98CC64), HOLE_WIDE, 1.9, "petals"),
            new WildNest("pale", ramp(0x3E403A, 0x4C4E48, 0x5D6058, 0x6F7369, 0x82867B, 0x969A8E),
                    ramp(0x7E857A, 0x939A8E, 0xA9AFA3, 0xC0C5BA), HOLE_TALL_B, -0.3, "moss"),
            new WildNest("badlands", SOIL_RAMPS[2], ramp(0xA9541F, 0xBC6526, 0xCC7830, 0xDA8E40), HOLE_SLIT, 2.2, "strata"),
            new WildNest("army", ramp(0x2E1C12, 0x40281A, 0x543624, 0x68452E, 0x7C563A, 0x926A4A),
                    ramp(0x4E4426, 0x62562E, 0x786A3A, 0x8E8048), HOLE_BIG, 0.9, "bones"),
            new WildNest("warped", SOIL_RAMPS[7], ramp(0x126A62, 0x187F74, 0x20968A, 0x34B09E), HOLE_TWIN_B, -2.7, "nylium"),
            new WildNest("chorus", ramp(0xB4B682, 0xC4C692, 0xD2D4A0, 0xDEDFAE, 0xE9EABE, 0xF2F3CF),
                    ramp(0x6E4E82, 0x86629A, 0x9E7AB2, 0xB896CA), HOLE_HOOK, 1.5, "lichen")};
    }

    /** block/<id>_ant_nest_top and _side for the sixteen wild nests. */
    static void wildNests() {
        for (WildNest nest : wildNestLooks()) {
            nestTop(nest).save("block/" + nest.id() + "_ant_nest_top");
            nestSide(nest).save("block/" + nest.id() + "_ant_nest_side");
        }
    }

    /**
     * A tone map with the grain of the base game's ground: small clumps and single pixels, each tone (dark to light)
     * given its share of the 256 pixels.
     */
    static int[][] speckle(long seed, double... share) {
        double[][] mid = valueNoise(seed, 4);
        double[][] fine = valueNoise(seed * 31 + 7, 2);
        Random random = new Random(seed ^ 0x5DEECE66DL);
        long[] ranked = new long[256];
        for (int i = 0; i < 256; i++) {
            double v = mid[i / 16][i % 16] * 0.3 + fine[i / 16][i % 16] * 0.35 + random.nextDouble() * 0.5;
            ranked[i] = (long) (v * 1_000_000) * 256 + i;
        }
        Arrays.sort(ranked);
        int[][] t = new int[16][16];
        int tone = 0;
        double upTo = share[0];
        for (int rank = 0; rank < 256; rank++) {
            while (tone < share.length - 1 && rank >= upTo * 256) {
                tone++;
                upTo += share[tone];
            }
            int i = (int) (ranked[rank] % 256);
            t[i / 16][i % 16] = tone;
        }
        return t;
    }

    /** A crumb of dug soil: lit at its top left, a shadow under its bottom right. */
    static void crumb(Img img, int x, int y, int[] soil) {
        img.set(x, y, soil[5]);
        img.set(x + 1, y, soil[4]);
        img.set(x, y + 1, soil[4]);
        img.set(x + 1, y + 1, soil[2]);
    }

    /** Scatters {@code count} marks over the pixels the test lets through, at places fixed by the seed. */
    static void scatter(long seed, int count, BiPredicate<Integer, Integer> where, BiConsumer<Integer, Integer> mark) {
        Random random = new Random(seed);
        int placed = 0;
        for (int i = 0; i < 400 && placed < count; i++) {
            int x = 1 + random.nextInt(14);
            int y = 1 + random.nextInt(14);
            if (where.test(x, y)) {
                mark.accept(x, y);
                placed++;
            }
        }
    }

    /**
     * From above: the ground of the biome round a mound of dug soil, the entrance in the crown (the model's middle
     * 6 x 6) with a lit lip, and the soil spilling one way over the lower steps.
     */
    static Img nestTop(WildNest nest) {
        long seed = nest.id().hashCode();
        int[] soil = nest.soil();
        int[] cover = nest.cover();
        Img img = new Img(16, 16);
        int[][] ground = speckle(seed, 0.14, 0.36, 0.36, 0.14);
        int[][] earth = speckle(seed * 7 + 1, 0.25, 0.5, 0.25);
        double[][] drift = valueNoise(seed * 13 + 5, 4);
        double cx = Arrays.stream(nest.hole()).mapToDouble(p -> p[0] + 0.5).average().orElse(8);
        double cy = Arrays.stream(nest.hole()).mapToDouble(p -> p[1] + 0.5).average().orElse(8);
        boolean[][] dug = new boolean[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x + 0.5 - cx;
                double dy = y + 0.5 - cy;
                double d = Math.sqrt(dx * dx + dy * dy);
                double toward = d == 0 ? 0 : (dx * Math.cos(nest.spill()) + dy * Math.sin(nest.spill())) / d;
                dug[y][x] = d < 3.3 + 1.9 * Math.max(0, toward) + (drift[y][x] - 0.5) * 2.4;
                img.set(x, y, dug[y][x] ? soil[2 + earth[y][x]] : cover[ground[y][x]]);
            }
        }
        BiPredicate<Integer, Integer> onCover = (x, y) -> !dug[y][x] && !dug[y][Math.min(15, x + 1)] && !dug[Math.min(15, y + 1)][x];
        BiPredicate<Integer, Integer> onSoil = (x, y) -> dug[y][x] && dug[y][Math.min(15, x + 1)]
                && Math.abs(x - cx) + Math.abs(y - cy) > 3;
        switch (nest.trait()) {
            // Fallen needles and twigs over the litter and the thatch.
            case "thatch" -> {
                scatter(seed + 1, 9, (x, y) -> true, (x, y) -> {
                    boolean flat = hash(x, y, 3) % 2 == 0;
                    int c = dug[y][x] ? soil[5] : hex(0xB07A3C);
                    img.set(x, y, c);
                    img.set(x + (flat ? 1 : 0), y + (flat ? 0 : 1), dug[y][x] ? soil[4] : hex(0x9A6830));
                });
            }
            case "pebbles" -> scatter(seed + 1, 4, onCover, (x, y) -> {
                img.set(x, y, hex(0xB4B6BA));
                img.set(x + 1, y, cover[3]);
                img.set(x, y + 1, cover[2]);
                img.set(x + 1, y + 1, hex(0x4A4C50));
            });
            // Snow lies in drifts on the dug soil too.
            case "snow" -> scatter(seed + 1, 5, onSoil, (x, y) -> {
                img.set(x, y, cover[3]);
                img.set(x + 1, y, cover[2]);
                img.set(x, y + 1, cover[1]);
            });
            // Wind ripples: short dark lines with a light one under each.
            case "ripples" -> scatter(seed + 1, 4, onCover, (x, y) -> {
                for (int k = 0; k < 3; k++) {
                    if (x + k < 16 && !dug[y][x + k] && y + 1 < 16) {
                        img.set(x + k, y, cover[0]);
                        img.set(x + k, y + 1, cover[3]);
                    }
                }
            });
            // The fungus garden's threads round the mound, and pieces of cut leaf on the way in.
            case "fungus" -> {
                scatter(seed + 1, 5, onCover, (x, y) -> {
                    img.set(x, y, hex(0xFAF4E2));
                    img.set(x + 1, y + 1, hex(0xFAF4E2));
                });
                scatter(seed + 2, 4, onSoil, (x, y) -> {
                    img.set(x, y, hex(0x8CCB50));
                    img.set(x + 1, y, hex(0x5A9E36));
                });
            }
            case "vines" -> scatter(seed + 1, 5, onCover, (x, y) -> {
                img.set(x, y, hex(0x8CD652));
                img.set(x + 1, y, cover[3]);
                img.set(x, y + 1, hex(0x245816));
            });
            // A pool of standing water in the mud beside the mound.
            case "puddle" -> scatter(seed + 1, 1, (x, y) -> onCover.test(x, y) && x < 12 && y < 13 && !dug[y + 1][x + 2], (x, y) -> {
                paint(img, x, y, new String[] {".ddd", "dwdd", ".dd."}, 'd', hex(0x2E3A34), 'w', hex(0x6E8478));
            });
            case "tufts" -> scatter(seed + 1, 6, onCover, (x, y) -> {
                img.set(x, y, hex(0xE0DA86));
                img.set(x, y + 1, cover[0]);
            });
            case "shells" -> {
                scatter(seed + 1, 3, onCover, (x, y) -> {
                    img.set(x, y, hex(0xFBF6EC));
                    img.set(x + 1, y, hex(0xE8B8A8));
                    img.set(x, y + 1, cover[0]);
                });
                // The tide's edge across one corner.
                for (int i = 0; i < 6; i++) {
                    int x = 10 + i;
                    int y = 15 - i + (i % 3 == 1 ? 1 : 0);
                    if (y < 16 && !dug[y][x]) {
                        img.set(x, y, hex(0xFFFFFF));
                        if (y + 1 < 16) {
                            img.set(x, y + 1, hex(0x9CD8D0));
                        }
                    }
                }
            }
            case "petals" -> scatter(seed + 1, 7, (x, y) -> !dug[y][x] || Math.abs(x - cx) + Math.abs(y - cy) > 4, (x, y) -> {
                img.set(x, y, hex(0xFFD0E0));
                img.set(x + 1, y, hex(0xF4A6C6));
                if (hash(x, y, 5) % 2 == 0) {
                    img.set(x, y + 1, hex(0xE080AC));
                }
            });
            case "moss" -> scatter(seed + 1, 5, onCover, (x, y) -> {
                img.set(x, y, hex(0xD8DCD2));
                img.set(x + 1, y + 1, cover[0]);
            });
            // Shards of the cliffs' coloured clay.
            case "strata" -> scatter(seed + 1, 4, onCover, (x, y) -> {
                int clay = hash(x, y, 9) % 2 == 0 ? hex(0xE8C49C) : hex(0x8A4A2E);
                img.set(x, y, clay);
                img.set(x + 1, y, clay);
            });
            // What the raids brought home.
            case "bones" -> scatter(seed + 1, 4, (x, y) -> Math.abs(x - cx) + Math.abs(y - cy) > 3, (x, y) -> {
                img.set(x, y, hex(0xECE4D0));
                img.set(x + 1, y + (hash(x, y, 2) % 2), hex(0xC8BEA4));
            });
            // Nylium: netherrack shows through, and a sprout or two.
            case "nylium" -> {
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        if (!dug[y][x] && ground[y][x] == 0 && hash(x, y, 4) % 2 == 0) {
                            img.set(x, y, soil[2]);
                        }
                    }
                }
                scatter(seed + 1, 3, onCover, (x, y) -> {
                    img.set(x, y, hex(0x7CE8D4));
                    img.set(x, y + 1, cover[0]);
                });
            }
            // End stone with patches of chorus-coloured lichen.
            case "lichen" -> {
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        if (!dug[y][x] && ground[y][x] < 2) {
                            img.set(x, y, soil[3 + (hash(x, y, 6) % 3 == 0 ? 1 : 0) + ground[y][x]]);
                        }
                    }
                }
            }
            default -> {
            }
        }
        // Crumbs of dug soil along the spill, and one behind it.
        for (double[] at : new double[][] {{2.6, 0.5}, {4.3, -0.45}, {5.8, 0.15}, {3.4, 2.6}}) {
            double angle = nest.spill() + at[1];
            crumb(img, (int) Math.round(cx + Math.cos(angle) * at[0] - 0.5), (int) Math.round(cy + Math.sin(angle) * at[0] - 0.5), soil);
        }
        // The entrance: dark under its near lip, the far wall catching a little light; the lip lit on the near side.
        boolean[][] open = new boolean[16][16];
        for (int[] p : nest.hole()) {
            open[p[1]][p[0]] = true;
        }
        int pit = mix(soil[0], hex(0x000000), 0.62);
        int wall = mix(soil[0], hex(0x000000), 0.3);
        for (int y = 1; y < 15; y++) {
            for (int x = 1; x < 15; x++) {
                if (open[y][x]) {
                    boolean far = (open[y - 1][x] || open[y][x - 1]) && !open[y + 1][x] && !open[y][x + 1];
                    img.set(x, y, far ? wall : pit);
                    continue;
                }
                int lit = 0;
                boolean near = false;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (open[y + dy][x + dx]) {
                            near = true;
                            lit += dx + dy;
                        }
                    }
                }
                if (near) {
                    img.set(x, y, soil[lit > 0 ? 5 : lit < 0 ? 1 : 3]);
                }
            }
        }
        return img;
    }

    /**
     * From the side: the mound's soil, and the ground's cover hanging over the top of each step (rows 12, 9 and 7 are
     * the tops of the model's three steps).
     */
    static Img nestSide(WildNest nest) {
        long seed = nest.id().hashCode() * 3L + 2;
        int[] soil = nest.soil();
        int[] cover = nest.cover();
        Img img = new Img(16, 16);
        int[][] earth = speckle(seed, 0.12, 0.34, 0.38, 0.16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.set(x, y, soil[1 + earth[y][x]]);
            }
        }
        Random random = new Random(seed);
        for (int i = 0; i < 4; i++) {
            crumb(img, random.nextInt(15), new int[] {1, 4, 10, 13}[i], soil);
        }
        switch (nest.trait()) {
            // Needles and twigs laid flat, row on row.
            case "thatch" -> {
                for (int i = 0; i < 26; i++) {
                    int x = random.nextInt(15);
                    int y = random.nextInt(16);
                    int tone = 4 + random.nextInt(2);
                    img.set(x, y, soil[tone]);
                    img.set(x + 1, y, soil[tone]);
                    if (random.nextBoolean()) {
                        img.set(x + 2, y, soil[tone - 1]);
                    }
                    img.set(x + 1, y + 1, soil[0]);
                }
            }
            // The cliffs' bands of clay.
            case "strata" -> {
                int[][] bands = {{2, 0xE8C49C, 0xD8AE84}, {6, 0x8A4A2E, 0x7A3E26}, {10, 0xD9A05A, 0xC88C48}, {14, 0x9E5A38, 0x8C4C2E}};
                for (int[] band : bands) {
                    for (int x = 0; x < 16; x++) {
                        int y = band[0] + (hash(x / 3, band[0], 1) % 3 == 0 ? 1 : 0);
                        img.set(x, y, hex(hash(x, y, 8) % 3 == 0 ? band[2] : band[1]));
                    }
                }
            }
            case "puddle" -> {
                for (int i = 0; i < 6; i++) {
                    int x = random.nextInt(13);
                    int y = random.nextInt(16);
                    img.set(x, y, soil[0]);
                    img.set(x + 1, y, soil[0]);
                    img.set(x + 2, y, soil[1]);
                    img.set(x + 1, y - 1, soil[5]);
                }
            }
            case "shells" -> {
                for (int i = 0; i < 4; i++) {
                    int x = random.nextInt(15);
                    int y = random.nextInt(16);
                    img.set(x, y, hex(0xFBF6EC));
                    img.set(x + 1, y, hex(0xE8B8A8));
                }
            }
            case "bones" -> {
                for (int i = 0; i < 4; i++) {
                    int x = random.nextInt(14);
                    int y = 8 + random.nextInt(8);
                    img.set(x, y, hex(0xECE4D0));
                    img.set(x + 1, y, hex(0xECE4D0));
                    img.set(x + 2, y, hex(0xC8BEA4));
                }
            }
            case "pebbles" -> {
                for (int i = 0; i < 6; i++) {
                    int x = random.nextInt(15);
                    int y = random.nextInt(15);
                    img.set(x, y, soil[5]);
                    img.set(x + 1, y, soil[4]);
                    img.set(x, y + 1, soil[3]);
                    img.set(x + 1, y + 1, soil[0]);
                }
            }
            default -> {
            }
        }
        // The cover over each step: thick on the lowest, thinner above; snow lies on all three alike.
        boolean snow = nest.trait().equals("snow");
        boolean bare = nest.trait().equals("ripples") || nest.trait().equals("shells") || nest.trait().equals("strata")
                || nest.trait().equals("pebbles") || nest.trait().equals("thatch");
        int[][] steps = {{12, 0, 16}, {9, 3, 13}, {7, 5, 11}};
        for (int s = 0; s < steps.length; s++) {
            for (int x = steps[s][1]; x < steps[s][2]; x++) {
                int depth = snow ? 1 + hash(x, s, 11) % 2 : bare ? (s == 0 && hash(x, s, 11) % 3 == 0 ? 1 : 0)
                        : s == 0 ? 1 + hash(x, s, 11) % 3 / 2 + (hash(x, s, 12) % 4 == 0 ? 1 : 0) : s == 1 ? hash(x, s, 11) % 2 : 0;
                for (int k = 0; k < depth; k++) {
                    img.set(x, steps[s][0] + k, cover[k == 0 ? 2 + hash(x, s, 13) % 2 : k == depth - 1 ? 0 : 1]);
                }
            }
        }
        // What hangs from the lowest step.
        String hanging = switch (nest.trait()) {
            case "vines" -> "8CD652,3F8226,245816";
            case "moss" -> "D8DCD2,A9AFA3,7E857A";
            case "nylium" -> "7CE8D4,20968A,126A62";
            case "fungus" -> "FAF4E2,DCD0B4,A89878";
            default -> null;
        };
        if (hanging != null) {
            String[] c = hanging.split(",");
            for (int x = 1; x < 15; x += 2 + hash(x, 5, 14) % 3) {
                int length = 1 + hash(x, 6, 15) % 3;
                for (int k = 0; k < length; k++) {
                    img.set(x, 13 + k, hex(Integer.parseInt(c[k == 0 ? 0 : k == length - 1 ? 2 : 1], 16)));
                }
            }
        }
        if (nest.trait().equals("petals")) {
            for (int i = 0; i < 5; i++) {
                int x = random.nextInt(15);
                img.set(x, 12 + random.nextInt(2), hex(0xFFD0E0));
                img.set(x + 1, 12 + random.nextInt(2), hex(0xF4A6C6));
            }
        }
        return img;
    }

    // --- Particles ---

    static void particles() {
        for (int i = 0; i < 4; i++) {
            Img soil = new Img(8, 8);
            disc(soil, 4, 4, 1.2 + i * 0.5, gray(200 - i * 10));
            soil.set(3, 3, gray(240));
            soil.save("particle/soil_" + i);
            // The sparkle shrinks as it ages: big, mid, small, a dot.
            Img sparkle = new Img(8, 8);
            int r = 3 - i;
            line(sparkle, 4, 4 - r, 4, 4 + r, gray(255));
            line(sparkle, 4 - r, 4, 4 + r, 4, gray(255));
            sparkle.set(4, 4, gray(255));
            sparkle.save("particle/sparkle_" + i);
            Img gene = new Img(8, 8);
            for (int y = 1; y < 7; y++) {
                gene.set(4 + (int) Math.round(Math.sin(y + i) * 2), y, gray(255));
                gene.set(4 - (int) Math.round(Math.sin(y + i) * 2), y, gray(200));
            }
            gene.save("particle/gene_" + i);
            Img evolution = new Img(8, 8);
            disc(evolution, 4, 4, 3.6 - i * 0.6, argb(200, 255, 255, 255));
            disc(evolution, 4, 4, 1.5, gray(255));
            evolution.save("particle/evolution_" + i);
        }
        for (int i = 0; i < 2; i++) {
            Img crumb = new Img(8, 8);
            crumb.fill(3, 3, 5 + i, 5, gray(235));
            crumb.set(3, 3, gray(255));
            crumb.save("particle/crumb_" + i);
        }
    }

    // --- GUI sprites (the Genetic Laboratory console) ---

    /** Writes a nine-slice .mcmeta next to a sprite. */
    static void nineSlice(String path, int w, int h, int border) {
        try {
            Path file = TEX.resolve(path + ".png.mcmeta");
            Files.writeString(file, "{\n  \"gui\": {\n    \"scaling\": {\n      \"type\": \"nine_slice\",\n      \"width\": " + w
                    + ",\n      \"height\": " + h + ",\n      \"border\": " + border + "\n    }\n  }\n}\n");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** A gunmetal console button: dark body, a light top edge, a colored rim. */
    static void button(String name, int top, int bottom, int rim, int glint) {
        Img img = new Img(24, 14);
        for (int y = 0; y < 14; y++) {
            double t = y / 13.0;
            int color = rgb((int) (((top >> 16) & 0xFF) * (1 - t) + ((bottom >> 16) & 0xFF) * t),
                    (int) (((top >> 8) & 0xFF) * (1 - t) + ((bottom >> 8) & 0xFF) * t), (int) ((top & 0xFF) * (1 - t) + (bottom & 0xFF) * t));
            img.fill(0, y, 24, y + 1, color);
        }
        border(img, 0, 0, 24, 14, rgb(6, 10, 14));
        // A thin rim (lit along the top, shaded along the bottom), so even a 9-pixel button keeps a body for its text.
        border(img, 1, 1, 23, 13, rim);
        img.fill(1, 1, 23, 2, glint);
        img.fill(1, 12, 23, 13, shade(rim, 0.55));
        img.save("gui/sprites/lab/" + name);
        nineSlice("gui/sprites/lab/" + name, 24, 14, 2);
    }

    static void guiSprites() {
        Random random = new Random(21);
        // The console's frame: blue-grey gunmetal, bevelled, riveted, with a thin cyan inlay.
        Img frame = new Img(32, 32);
        noise(frame, 0, 0, 32, 32, rgb(36, 44, 56), 4, random);
        border(frame, 0, 0, 32, 32, rgb(4, 6, 10));
        for (int i = 1; i < 31; i++) {
            frame.set(i, 1, rgb(92, 112, 134));
            frame.set(1, i, rgb(92, 112, 134));
            frame.set(i, 30, rgb(16, 20, 28));
            frame.set(30, i, rgb(16, 20, 28));
            frame.set(i, 2, rgb(60, 74, 92));
            frame.set(2, i, rgb(60, 74, 92));
        }
        for (int i = 5; i < 27; i++) {
            frame.set(i, 5, argb(255, 38, 118, 146));
            frame.set(5, i, argb(255, 38, 118, 146));
            frame.set(i, 26, argb(255, 30, 90, 112));
            frame.set(26, i, argb(255, 30, 90, 112));
        }
        for (int[] rivet : new int[][] {{3, 3}, {28, 3}, {3, 28}, {28, 28}}) {
            frame.set(rivet[0], rivet[1], rgb(170, 186, 204));
            frame.set(rivet[0] + 1, rivet[1] + 1, rgb(20, 24, 32));
        }
        frame.save("gui/sprites/lab/frame");
        nineSlice("gui/sprites/lab/frame", 32, 32, 6);
        // Dark glass panels with a cyan rim and a faint sheen.
        Img glass = new Img(16, 16);
        noise(glass, 0, 0, 16, 16, rgb(12, 24, 32), 3, random);
        border(glass, 0, 0, 16, 16, rgb(4, 8, 12));
        border(glass, 1, 1, 15, 15, rgb(34, 92, 112));
        glass.fill(2, 2, 14, 3, rgb(24, 46, 58));
        for (int i = 0; i < 5; i++) {
            glass.set(3 + i, 12 - i, shade(glass.get(3 + i, 12 - i), 1.25));
        }
        glass.save("gui/sprites/lab/glass");
        nineSlice("gui/sprites/lab/glass", 16, 16, 4);
        // Slots: sunken glass with a lit rim.
        Img slot = new Img(18, 18);
        slot.fill(0, 0, 18, 18, rgb(40, 100, 122));
        slot.fill(1, 1, 17, 17, rgb(8, 14, 20));
        slot.fill(1, 1, 17, 2, rgb(4, 8, 12));
        slot.fill(1, 1, 2, 17, rgb(4, 8, 12));
        slot.fill(2, 16, 17, 17, rgb(22, 48, 60));
        slot.fill(16, 2, 17, 17, rgb(22, 48, 60));
        slot.save("gui/sprites/lab/slot");
        // Buttons: plain, hovered, disabled, and the glowing primary action.
        button("button", rgb(42, 66, 82), rgb(24, 40, 52), rgb(58, 130, 158), rgb(86, 120, 140));
        button("button_hover", rgb(54, 96, 120), rgb(32, 60, 76), rgb(110, 220, 255), rgb(150, 220, 245));
        button("button_disabled", rgb(34, 38, 44), rgb(24, 28, 32), rgb(52, 58, 66), rgb(52, 58, 66));
        button("button_primary", rgb(26, 112, 118), rgb(14, 64, 72), rgb(120, 240, 255), rgb(170, 250, 255));
        button("button_primary_hover", rgb(40, 150, 156), rgb(20, 90, 98), rgb(200, 255, 255), rgb(220, 255, 255));
        // The specimen capsule round the Queen slot: a glass tube between two riveted caps, fluid glowing at its foot.
        Img capsule = new Img(28, 40);
        for (int y = 4; y < 36; y++) {
            for (int x = 2; x < 26; x++) {
                boolean edge = x == 2 || x == 25;
                capsule.set(x, y, edge ? argb(255, 70, 170, 200) : argb(255, 10, 26, 34));
            }
            capsule.set(4, y, argb(255, 30, 70, 86));
        }
        for (int y = 28; y < 36; y++) {
            for (int x = 3; x < 25; x++) {
                int glow = 40 + (y - 28) * 10;
                capsule.set(x, y, rgb(10, glow + 40, glow + 50));
            }
        }
        for (int[] bubble : new int[][] {{8, 31}, {17, 29}, {12, 33}, {20, 32}}) {
            capsule.set(bubble[0], bubble[1], rgb(170, 250, 255));
        }
        for (int[] cap : new int[][] {{0, 0}, {0, 36}}) {
            capsule.fill(cap[0], cap[1], 28, cap[1] + 4, rgb(70, 84, 100));
            capsule.fill(cap[0], cap[1], 28, cap[1] + 1, rgb(130, 150, 170));
            capsule.fill(cap[0], cap[1] + 3, 28, cap[1] + 4, rgb(26, 32, 40));
            capsule.set(3, cap[1] + 2, rgb(190, 200, 214));
            capsule.set(24, cap[1] + 2, rgb(190, 200, 214));
        }
        capsule.save("gui/sprites/lab/capsule");
    }

    // --- Side-view ant sprites (the ants in the tunnels) ---

    static final int SIDE_CELL_W = 24;
    static final int SIDE_CELL_H = 12;

    /**
     * entity/ant_side.png: side-view ants, four walking frames across; per caste a row each for body, gaster and
     * crystals. The white block at (88, 108) is the carried crumb; rows 10 to 15, see {@link #sideCrops}; from row 16,
     * {@link #sideCostumes}. The client's SideSprites has the same layout.
     */
    static void sideSprites() {
        Img img = new Img(96, SIDE_CELL_H * (16 + COSTUMES.length * 3));
        sideCrops(img);
        sideCostumes(img);
        String[] castes = {"worker", "soldier", "queen"};
        for (int c = 0; c < 3; c++) {
            for (int frame = 0; frame < 4; frame++) {
                int ox = frame * SIDE_CELL_W;
                int body = (c * 3) * SIDE_CELL_H;
                int gaster = (c * 3 + 1) * SIDE_CELL_H;
                int crystal = (c * 3 + 2) * SIDE_CELL_H;
                sideAnt(img, castes[c], frame, ox, body, gaster, crystal);
            }
        }
        img.fill(88, 108, 92, 112, gray(235));
        checkSideCells(img);
        img.save("entity/ant_side");
    }

    /**
     * Stops the run if a sprite touches its cell's top row or its first or last column: paint there was cut off or shows
     * in the next frame. The bottom row is the ground the feet stand on; row 9 holds only the carried crumb's patch.
     */
    static void checkSideCells(Img img) {
        List<String> spills = new ArrayList<>();
        for (int row = 0; row < img.h / SIDE_CELL_H; row++) {
            if (row == 9) {
                continue;
            }
            for (int frame = 0; frame < img.w / SIDE_CELL_W; frame++) {
                int ox = frame * SIDE_CELL_W;
                int oy = row * SIDE_CELL_H;
                for (int y = 0; y < SIDE_CELL_H; y++) {
                    for (int x = 0; x < SIDE_CELL_W; x++) {
                        boolean edge = y == 0 || x == 0 || x == SIDE_CELL_W - 1;
                        if (edge && (img.get(ox + x, oy + y) >>> 24) != 0) {
                            spills.add("row " + row + " frame " + frame + " (" + x + ", " + y + ")");
                        }
                    }
                }
            }
        }
        if (!spills.isEmpty()) {
            throw new IllegalStateException("ant_side.png: paint on a cell's edge at " + spills);
        }
    }

    static void ellipse(Img img, double cx, double cy, double rx, double ry, int color) {
        for (int y = (int) Math.floor(cy - ry); y <= Math.ceil(cy + ry); y++) {
            for (int x = (int) Math.floor(cx - rx); x <= Math.ceil(cx + rx); x++) {
                double dx = (x + 0.5 - cx) / rx;
                double dy = (y + 0.5 - cy) / ry;
                if (dx * dx + dy * dy <= 1) {
                    img.set(x, y, color);
                }
            }
        }
    }

    static void sideAnt(Img img, String caste, int frame, int ox, int body, int gasterRow, int crystalRow) {
        boolean queen = caste.equals("queen");
        boolean soldier = caste.equals("soldier");
        int base = gray(224);
        int shadow = gray(176);
        int far = gray(118);
        int dark = gray(60);
        // Gaster (its own layer): an oval with the bands of its segments, darker underneath, a highlight on top.
        double gcx = queen ? 5.8 : 6.0;
        double grx = queen ? 5.3 : soldier ? 3.9 : 4.2;
        double gry = queen ? 3.1 : 2.3;
        double gcy = queen ? 6.6 : 7.2;
        ellipse(img, ox + gcx, gasterRow + gcy, grx, gry, base);
        for (int y = 0; y < SIDE_CELL_H; y++) {
            for (int x = 0; x < SIDE_CELL_W; x++) {
                int p = img.get(ox + x, gasterRow + y);
                if (p == 0) {
                    continue;
                }
                if ((x + 1) % 3 == 0) {
                    p = shadow;
                }
                if (y > gcy) {
                    p = shade(p, 0.86);
                }
                img.set(ox + x, gasterRow + y, p);
            }
        }
        img.set(ox + (int) gcx, gasterRow + (int) Math.ceil(gcy - gry), gray(255));
        img.set(ox + (int) gcx + 1, gasterRow + (int) Math.ceil(gcy - gry), gray(255));
        int top = queen ? 5 : 6;
        int x0 = queen ? 11 : 11;
        int x1 = queen ? 17 : 16;
        int[] hips = queen ? new int[] {12, 14, 16} : new int[] {12, 14, 15};
        for (int pass = 0; pass < 2; pass++) {
            boolean near = pass == 1;
            // Legs: thin, the front pair reaching forward, the hind pair back; the far side in the opposite phase.
            for (int i = 0; i < 3; i++) {
                boolean groupA = (i % 2 == 0) == near;
                double phase = frame * Math.PI / 2 + (groupA ? 0 : Math.PI);
                double swing = Math.sin(phase) * 1.3;
                boolean lifted = Math.cos(phase) > 0.4;
                int hx = hips[i];
                double reach = (i - 1) * 3.2;
                int kneeX = (int) Math.round(hx + reach * 0.55 + swing * 0.5);
                int footX = (int) Math.round(hx + reach + swing);
                int footY = lifted ? 10 : 11;
                int color = near ? shadow : far;
                line(img, ox + hx, body + 8, ox + kneeX, body + 9, color);
                line(img, ox + kneeX, body + 9, ox + footX, body + footY, color);
            }
            if (pass == 0) {
                // The waist (petiole node) and the slim, arched thorax.
                img.set(ox + 10, body + 7, shadow);
                img.set(ox + 10, body + 6, base);
                for (int x = x0; x <= x1; x++) {
                    int t = x >= x1 - 1 ? top - 1 : x <= x0 + 1 ? top + 1 : top;
                    for (int y = t; y <= 8; y++) {
                        img.set(ox + x, body + y, y == 8 ? shadow : base);
                    }
                }
                if (queen) {
                    // Wing scars.
                    img.set(ox + 14, body + top - 1, shadow);
                    img.set(ox + 15, body + top - 1, shadow);
                }
            }
        }
        // Head: bigger for soldiers, with an eye, mandibles and an elbowed antenna that twitches between frames.
        double hcx = queen ? 19.8 : soldier ? 19.6 : 18.9;
        double hrx = soldier ? 3.0 : 2.2;
        double hry = soldier ? 2.4 : 1.7;
        double hcy = soldier ? 6.0 : 6.3;
        ellipse(img, ox + hcx, body + hcy, hrx, hry, base);
        img.set(ox + (int) Math.round(hcx + 0.6), body + (int) Math.round(hcy - 0.8), dark);
        // Nothing on a cell's outer column (checkSideCells): the jaws stop one short of the edge.
        int mx = Math.min((int) Math.round(hcx + hrx), SIDE_CELL_W - 2);
        img.set(ox + mx, body + (int) hcy + 1, dark);
        img.set(ox + mx - 1, body + (int) hcy + 2, dark);
        if (soldier) {
            // The big mandibles' tip.
            int tip = Math.min(mx + 1, SIDE_CELL_W - 2);
            img.set(ox + tip, body + (int) hcy + 1, dark);
            img.set(ox + tip, body + (int) hcy + 2, dark);
        }
        int twitch = frame % 2;
        int ax = (int) Math.round(hcx);
        int ay = body + (int) Math.round(hcy - hry);
        // Its tip stays off the cell's last column: a pixel further would show in the next frame, behind the gaster.
        int reach = Math.min(3, SIDE_CELL_W - 3 - ax);
        line(img, ox + ax, ay, ox + ax - 1, ay - 3, shadow);
        line(img, ox + ax - 1, ay - 3, ox + ax + reach, ay - 3 + twitch, shadow);
        img.set(ox + ax + reach + 1, ay - 2 + twitch, shadow);
        // Crystals: spikes rising from the gaster and the thorax.
        int[][] spikes = {{4, 3}, {7, 4}, {9, 2}, {13, 2}};
        for (int[] spike : spikes) {
            int sx = ox + spike[0];
            int base0 = spike[0] >= 12 ? crystalRow + top : crystalRow + (int) Math.ceil(gcy - gry) + 1;
            for (int y = 0; y < spike[1]; y++) {
                img.set(sx, base0 - spike[1] + y, gray(y == 0 ? 255 : 210));
                if (y > 0 && spike[1] > 2) {
                    img.set(sx + 1, base0 - spike[1] + y, gray(178));
                }
            }
        }
    }

    // --- Chitin gear, Guard Ants ---

    static final int CH_OUT = rgb(52, 30, 16);
    static final int CH_DARK = rgb(104, 58, 30);
    static final int CH_BASE = rgb(152, 92, 48);
    static final int CH_LIGHT = rgb(198, 134, 78);
    static final int CH_SHINE = rgb(238, 192, 130);
    static final int STICK = rgb(112, 82, 48);
    static final int STICK_DARK = rgb(74, 52, 28);

    static final int CH_EYE = rgb(26, 16, 12);
    static final int CH_EYE_SHINE = rgb(150, 112, 88);

    /** A copy of a chitin sprite in other colours: outline, dark, base, light and shine take the five given. */
    static Img recolor(Img source, int out, int dark, int base, int light, int shine) {
        Img copy = new Img(source.w, source.h);
        int[] from = {CH_OUT, CH_DARK, CH_BASE, CH_LIGHT, CH_SHINE};
        int[] to = {out, dark, base, light, shine};
        for (int y = 0; y < source.h; y++) {
            for (int x = 0; x < source.w; x++) {
                int color = source.get(x, y);
                for (int i = 0; i < from.length; i++) {
                    if (color == from[i]) {
                        color = to[i];
                        break;
                    }
                }
                copy.set(x, y, color);
            }
        }
        return copy;
    }

    /** A sprite from rows of letters, each a colour of the chitin palette; anything else is clear. */
    static Img sprite(String... rows) {
        Img img = item();
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                int color = switch (rows[y].charAt(x)) {
                    case 'O' -> CH_OUT;
                    case 'D' -> CH_DARK;
                    case 'C' -> CH_BASE;
                    case 'L' -> CH_LIGHT;
                    case 'W' -> CH_SHINE;
                    case 'S' -> STICK;
                    case 's' -> STICK_DARK;
                    case 'E' -> CH_EYE;
                    case 'e' -> CH_EYE_SHINE;
                    default -> 0;
                };
                if (color != 0) {
                    img.set(x, y, color);
                }
            }
        }
        return img;
    }

    /** A colour for each letter of a gear drawing. */
    static Map<Character, Integer> gearLook(String letters, int... rgb) {
        Map<Character, Integer> look = new HashMap<>();
        for (int i = 0; i < letters.length(); i++) {
            look.put(letters.charAt(i), hex(rgb[i]));
        }
        return look;
    }

    /**
     * The gear icons' colours, a set for each tier. Letters: O o outline (shade side, lit side), 1-5 the shell from dark to light,
     * W its glint, K j h the handle, E e an eye, a feelers and legs, b B straps and studs, g G Y a glow, * + sparks.
     */
    static final Map<Character, Integer> GEAR_CHITIN = gearLook("Oo12345WKjhEeabB",
            0x341E10, 0x4E2C16, 0x683A1E, 0x824C28, 0x985C30, 0xC6864E, 0xEEC082, 0xFFF0CC, 0x2A1E0C, 0x947232, 0x4E3A18,
            0x1A100C, 0x96705A, 0x5A3219, 0x5E4630, 0xCDB085);
    static final Map<Character, Integer> GEAR_HARDENED = gearLook("Oo12345WKjhEeabB",
            0x241A16, 0x3A2C26, 0x4A3C34, 0x5E4E44, 0x76665A, 0x9C8C7C, 0xC4B6A2, 0xECE2CE, 0x2A1E0C, 0x947232, 0x4E3A18,
            0x16100E, 0xB0A896, 0x3A2C26, 0x33261F, 0xEDE4D2);
    static final Map<Character, Integer> GEAR_INFERNAL = gearLook("Oo12345WKjhabBgGY",
            0x2E0604, 0x4A0E08, 0x5A1008, 0x7E1A0C, 0xA42A10, 0xC84418, 0xEC7828, 0xFFC25A, 0x7A3E08, 0xFFD24A, 0xD8881C,
            0x4A0E08, 0x4A0E08, 0xFFB040, 0xFF8A1E, 0xFFC83C, 0xFFF4B0);
    static final Map<Character, Integer> GEAR_VOID = gearLook("Oo12345WKjhabBgGY*+",
            0x0C0616, 0x1E1034, 0x281442, 0x3A2060, 0x4E2E7E, 0x7850AA, 0xA982DC, 0xE4CCFF, 0x5A4868, 0xF4ECF0, 0xB8A4C0,
            0x3A2060, 0x1E1034, 0xA982DC, 0x2E8E84, 0x5FD8C0, 0xD6FFF0, 0xE4CCFF, 0x5FD8C0);

    /** Whether a gear drawing has shell at a pixel: anything but clear, outline, handle, feelers and sparks. */
    static boolean gearShell(String[] rows, int x, int y) {
        return x >= 0 && y >= 0 && x < 16 && y < 16 && ".OoKjha*+".indexOf(rows[y].charAt(x)) < 0;
    }

    /** item/<name>: a gear drawing in a tier's colours, its shell closed in a 1 px outline that is lighter towards the light. */
    static void gear(String name, Map<Character, Integer> look, String... rows) {
        Img img = item();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char c = rows[y].charAt(x);
                if (c != '.') {
                    img.set(x, y, look.get(c));
                    continue;
                }
                boolean shade = gearShell(rows, x, y - 1) || gearShell(rows, x - 1, y);
                boolean lit = gearShell(rows, x, y + 1) || gearShell(rows, x + 1, y);
                if (shade || lit) {
                    img.set(x, y, look.get(shade ? 'O' : 'o'));
                }
            }
        }
        img.save("item/" + name);
    }

    /** The Chitin gear's icons, the worn armor and the shield. Rounded shell; every piece has an ant's part in it. */
    static void chitinGear() {
        // The helmet: an ant's head from the front: long feelers, slanted eyes, the jaws closing below.
        gear("chitin_helmet", GEAR_CHITIN,
                "aaO..........aaO",
                "..aO........aO..",
                "..aO........aO..",
                "...aO......aO...",
                "...aO......aO...",
                "....aO....aO....",
                "....a555444a....",
                "...55W5544443...",
                "..5eE554443eE2..",
                "..5EEE4433EEE2..",
                "..44EE4332EE21..",
                "...4443322221...",
                "...54......32...",
                "....54....32....",
                ".....54..32.....",
                "................");
        // Chestplate, leggings and boots: lames like an ant's segments, a keel down the chest.
        gear("chitin_chestplate", GEAR_CHITIN,
                "................",
                "..544......443..",
                ".5W443....44332.",
                ".544433..443332.",
                ".44433355443322.",
                ".22114445332111.",
                "...4444533322...",
                "...3444533221...",
                "...1111111111...",
                "....44453322....",
                "....34453221....",
                "....11111111....",
                ".....445322.....",
                "......3421......",
                "................",
                "................");
        gear("chitin_leggings", GEAR_CHITIN,
                "................",
                "................",
                "...5W55444433...",
                "...5544433322...",
                "...1111111111...",
                "...5544..4332...",
                "...443....322...",
                "...111....111...",
                "..5544....4432..",
                "..4433....3321..",
                "...111....111...",
                "...544....432...",
                "...433....321...",
                "...322....211...",
                "................",
                "................");
        gear("chitin_boots", GEAR_CHITIN,
                "................",
                "................",
                "................",
                "...5W44..5443...",
                "...5443..4432...",
                "...1111..1111...",
                "...5443..4432...",
                "...4432..3322...",
                "...1111..1111...",
                "..55443..44332..",
                ".5W4432..443322.",
                ".4433221.3322211",
                "................",
                "................",
                "................",
                "................");

        // Tools, drawn like vanilla's: a straight stick from the bottom left and a grooved chitin head.
        sprite(".............OOO",
               "............OWLO",
               "...........OWLCO",
               "..........OWLCO.",
               ".........OWDCO..",
               "........OWLCO...",
               ".......OWLCO....",
               "..OO..OWDCO.....",
               "..OCO.OLCO......",
               "...OCOLCO.......",
               "...OCCDO........",
               "...sSOCCO.......",
               "..sSs.OOCO......",
               "OOSs....OO......",
               "OCO.............",
               "OOO.............").save("item/chitin_sword");
        sprite("................",
               "................",
               "......OOOOO.....",
               ".....OWWLDCOsS..",
               "......OOOOLCSs..",
               "..........sLCO..",
               ".........sSsCDO.",
               "........sSs.OCO.",
               ".......sSs..ODO.",
               "......sSs...OLO.",
               ".....sSs....OCO.",
               "....sSs......O..",
               "...sSs..........",
               "..sSs...........",
               "..ss............",
               "................").save("item/chitin_pickaxe");
        sprite("................",
               ".........OO.....",
               "........OWLO....",
               ".......OWLCO....",
               "......OWLCDOsS..",
               ".....OWLCDCDSs..",
               ".....OLCDCCDDO..",
               "......OOsSsDDO..",
               ".......sSs.OO...",
               "......sSs.......",
               ".....sSs........",
               "....sSs.........",
               "...sSs..........",
               "..sSs...........",
               "..ss............",
               "................").save("item/chitin_axe");
        sprite("................",
               "................",
               "...........OOO..",
               "..........OWLCO.",
               ".........OWLCDO.",
               "........OWLCDDO.",
               ".........OLCDO..",
               "........sOCDO...",
               ".......sSsOO....",
               "......sSs.......",
               ".....sSs........",
               "....sSs.........",
               "...sSs..........",
               "..sSs...........",
               "..ss............",
               "................").save("item/chitin_shovel");
        sprite("................",
               "......OOOO......",
               ".....OWLCDO.....",
               "......OOOLCOsS..",
               ".........OCDSs..",
               "..........sOO...",
               ".........sSs....",
               "........sSs.....",
               ".......sSs......",
               "......sSs.......",
               ".....sSs........",
               "....sSs.........",
               "...sSs..........",
               "..sSs...........",
               "..ss............",
               "................").save("item/chitin_hoe");
        chitinArmorLayers();
        chitinShield();
    }

    /**
     * The worn armor: layer "humanoid" holds the helmet, chestplate and boots, "humanoid_leggings" the leggings,
     * "humanoid_baby" everything for baby mobs.
     */
    static void chitinArmorLayers() {
        Img outer = new Img(64, 32);
        Random random = new Random(41);
        plates(outer, 0, 0, 8, 8, 8, 0, 8, random);      // head
        antFace(outer, 8, 8, 8);
        antennaSkins(outer);
        // Chestplate: an ant's thorax, a groove, a narrow waist (the sides and the corners cut away), the abdomen.
        plates(outer, 16, 16, 8, 12, 4, 0, 12, random);
        band(outer, 16, 16, 8, 4, 6, CH_OUT);
        for (int row = 7; row <= 8; row++) {
            for (int x = 0; x < 24; x++) {
                int faceX = x < 4 ? -1 : x < 12 ? x - 4 : x < 16 ? -1 : x - 16;
                if (faceX < 1 || faceX > 6) {
                    outer.set(16 + x, 20 + row, 0);
                } else if (faceX == 1 || faceX == 6) {
                    outer.set(16 + x, 20 + row, CH_OUT);
                }
            }
        }
        band(outer, 16, 16, 8, 4, 9, CH_LIGHT);
        // Arms: a lit shoulder plate, scales, a studded cuff at the elbow and bare forearms.
        plates(outer, 40, 16, 4, 12, 4, 0, 9, random);
        band(outer, 40, 16, 4, 4, 0, CH_SHINE);
        band(outer, 40, 16, 4, 4, 1, CH_LIGHT);
        band(outer, 40, 16, 4, 4, 2, CH_OUT);
        studded(outer, 40, 16, 4, 4, 8);
        // Boots: a cuff, scales, a dark sole.
        plates(outer, 0, 16, 4, 12, 4, 8, 12, random);
        studded(outer, 0, 16, 4, 4, 8);
        band(outer, 0, 16, 4, 4, 11, CH_OUT);
        outer.save("entity/equipment/humanoid/chitin");

        Img inner = new Img(64, 32);
        // Leggings: a studded belt over the hips, scaled legs with a lit knee cap and a dark joint below it.
        plates(inner, 16, 16, 8, 12, 4, 7, 12, random);
        studded(inner, 16, 16, 8, 4, 7);
        plates(inner, 0, 16, 4, 12, 4, 0, 10, random);
        band(inner, 0, 16, 4, 4, 6, CH_OUT);
        for (int x = 5; x <= 6; x++) {
            inner.set(x, 23, CH_SHINE);
            inner.set(x, 24, CH_LIGHT);
        }
        inner.set(4, 24, CH_LIGHT);
        inner.set(7, 24, CH_BASE);
        inner.set(4, 25, CH_DARK);
        inner.set(7, 25, CH_DARK);
        inner.save("entity/equipment/humanoid_leggings/chitin");

        // Babies: their own smaller boxes in one 64x64 texture (see HumanoidModel.createBabyArmorMesh).
        Img baby = new Img(64, 64);
        plates(baby, 0, 0, 9, 8, 8, 0, 8, random);       // head, 9 wide
        antFace(baby, 8, 8, 9);
        plates(baby, 0, 17, 6, 5, 3, 0, 5, random);      // body
        band(baby, 0, 17, 6, 3, 3, CH_OUT);
        plates(baby, 30, 17, 2, 5, 3, 0, 5, random);     // left arm
        plates(baby, 30, 25, 2, 5, 3, 0, 5, random);     // right arm
        band(baby, 30, 17, 2, 3, 4, CH_OUT);
        band(baby, 30, 25, 2, 3, 4, CH_OUT);
        plates(baby, 0, 36, 6, 2, 3, 0, 2, random);      // waist (leggings)
        studded(baby, 0, 36, 6, 3, 0);
        plates(baby, 18, 17, 3, 4, 3, 0, 4, random);     // legs
        plates(baby, 18, 24, 3, 4, 3, 0, 4, random);
        plates(baby, 0, 25, 3, 1, 3, 0, 1, random);      // feet
        plates(baby, 0, 29, 3, 1, 3, 0, 1, random);
        baby.save("entity/equipment/humanoid_baby/chitin");
    }

    /**
     * The Chitin Shield's skin, one pixel per model pixel: the front at (2,2), the back at (16,2), the rim's edges at
     * (30,2), (32,2), (2,26) and (16,26), the handle at (40,2).
     */
    static void chitinShield() {
        Img img = new Img(64, 64);
        Random random = new Random(7);
        for (int y = 0; y < 22; y++) {
            for (int x = 0; x < 12; x++) {
                boolean rim = x == 0 || x == 11 || y == 0 || y == 21;
                boolean corner = (x == 0 || x == 11) && (y == 0 || y == 21);
                int front = rim ? CH_OUT : x == 5 || x == 6 ? (x == 5 ? CH_DARK : shade(CH_DARK, 0.85)) : scaleColor(x - 1, y + 1, random);
                img.set(2 + x, 2 + y, corner ? 0 : front);
                int back = rim ? CH_OUT : y >= 9 && y <= 12 ? (y == 9 || y == 12 ? STICK_DARK : STICK)
                        : shade(CH_DARK, 0.85 + random.nextDouble() * 0.15);
                img.set(16 + x, 2 + y, corner ? 0 : back);
            }
        }
        // The boss: a lit oval over the ridge, with two eyes.
        int[][] boss = {{4, 8}, {5, 7}, {6, 7}, {7, 8}, {4, 9}, {5, 9}, {6, 9}, {7, 9}, {4, 10}, {5, 10}, {6, 10}, {7, 10}, {5, 11}, {6, 11}};
        for (int[] p : boss) {
            img.set(2 + p[0], 2 + p[1], p[1] <= 8 ? CH_SHINE : CH_LIGHT);
        }
        img.set(2 + 4, 2 + 9, CH_EYE);
        img.set(2 + 7, 2 + 9, CH_EYE);
        for (int y = 0; y < 22; y++) {
            img.set(30, 2 + y, CH_DARK);
            img.set(32, 2 + y, CH_DARK);
        }
        for (int x = 0; x < 12; x++) {
            img.set(2 + x, 26, CH_LIGHT);
            img.set(16 + x, 26, CH_DARK);
        }
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 6; x++) {
                img.set(40 + x, 2 + y, y == 0 || y == 5 ? STICK_DARK : STICK);
            }
        }
        img.save("item/chitin_shield");
    }

    /** The helmet's face as an ant's head, on the front face at (fx, fy), {@code w} wide: compound eyes, a ridge, jaws. */
    static void antFace(Img img, int fx, int fy, int w) {
        for (int y = fy + 2; y <= fy + 4; y++) {
            for (int x = 0; x < 2; x++) {
                img.set(fx + x, y, CH_EYE);
                img.set(fx + w - 1 - x, y, CH_EYE);
                img.set(fx - 2 + x, y, CH_EYE);
                img.set(fx + w + x, y, CH_EYE);
            }
        }
        for (int x : new int[] {fx - 1, fx + 1, fx + w - 2, fx + w}) {
            img.set(x, fy + 2, CH_EYE_SHINE);
        }
        double middle = (w - 1) / 2.0;
        for (int x = 0; x < w; x++) {
            if (Math.abs(x - middle) <= 0.5) {
                for (int y = fy + 2; y <= fy + 5; y++) {
                    img.set(fx + x, y, CH_DARK);
                }
            }
        }
        // Jaws: the bottom two rows, light on top, dark tips pointing in, nothing between them.
        for (int x = 0; x < w; x++) {
            int fromEdge = Math.min(x, w - 1 - x);
            img.set(fx + x, fy + 6, fromEdge < 2 ? (x < w / 2 ? CH_LIGHT : CH_BASE) : fromEdge == 2 ? CH_DARK : 0);
            img.set(fx + x, fy + 7, fromEdge == 1 ? CH_DARK : fromEdge == 2 ? CH_OUT : 0);
        }
    }

    /** The antennae's skins, in the place of the hat layer (the helmet has no hat); see {@code ChitinHelmetModel} for the boxes. */
    static void antennaSkins(Img img) {
        for (int y = 0; y < 7; y++) {
            for (int x = 32; x < 50; x++) {
                img.set(x, y, (x + y) % 2 == 0 ? CH_OUT : CH_DARK);
            }
        }
        for (int y = 0; y < 4; y++) {
            for (int x = 50; x < 58; x++) {
                img.set(x, y, y == 0 ? CH_LIGHT : CH_BASE);
            }
        }
        // The jaws (a 1x1x4 box at 32,8), darker than the face so they stand out, and a pale tooth (a 1x1x1 box at 54,8).
        int[] ridge = {CH_DARK, CH_BASE, CH_LIGHT, CH_LIGHT};
        for (int z = 0; z < 4; z++) {
            img.set(36, 8 + z, ridge[z]);
            img.set(37, 8 + z, CH_OUT);
            img.set(32 + z, 12, z % 2 == 0 ? CH_DARK : CH_OUT);
            img.set(37 + z, 12, z % 2 == 0 ? CH_DARK : CH_OUT);
        }
        img.set(36, 12, CH_LIGHT);
        img.set(41, 12, CH_OUT);
        img.set(55, 8, CH_SHINE);
        img.set(56, 8, CH_LIGHT);
        for (int x = 54; x < 58; x++) {
            img.set(x, 9, x == 55 ? CH_SHINE : CH_LIGHT);
        }
        // The spines (a 1x1x4 box at 44,8): dark at the root, lighter to a bright point at the back face (53,12).
        int[] thorn = {CH_DARK, CH_BASE, CH_LIGHT, CH_SHINE};
        for (int z = 0; z < 4; z++) {
            img.set(48, 8 + z, thorn[z]);
            img.set(49, 8 + z, CH_OUT);
            img.set(44 + z, 12, thorn[3 - z] == CH_SHINE ? CH_LIGHT : thorn[3 - z]);
            img.set(49 + z, 12, thorn[z] == CH_SHINE ? CH_LIGHT : thorn[z]);
        }
        img.set(48, 12, CH_OUT);
        img.set(53, 12, CH_SHINE);
        // The wings (4 x 13 planes at 56,16, front and back side by side): a pale membrane, a dark leading edge, veins.
        for (int face = 0; face < 2; face++) {
            int u = 56 + face * 4;
            for (int y = 0; y < 13; y++) {
                for (int x = 0; x < 4; x++) {
                    int outer = face == 0 ? 0 : 3;   // the wings' outer edges, as each face is seen
                    int inner = 3 - outer;
                    int along = face == 0 ? 2 : 1;   // the long vein, nearer the outer edge
                    int color;
                    if (x == outer) {
                        color = y < 9 ? CH_DARK : CH_BASE;
                    } else if (y == 0) {
                        color = CH_DARK;
                    } else if (x == along && y < 10 || y == 4 && x != inner || y == 8 && x == along) {
                        color = CH_BASE;
                    } else {
                        color = y < 2 ? CH_LIGHT : CH_SHINE;
                    }
                    if (y == 12 && x != along || y == 11 && x == outer) {
                        color = 0;
                    }
                    img.set(u + x, 16 + y, color);
                }
            }
        }
    }

    /**
     * Paints chitin scales on a model box (corner u, v; size w, h, d), side rows {@code from} to {@code to}; its top
     * too if they start at 0, its bottom if they reach h.
     */
    static void plates(Img img, int u, int v, int w, int h, int d, int from, int to, Random random) {
        int sideY = v + d;
        int[][] faces = {{u, d}, {u + d, w}, {u + d + w, d}, {u + d + d + w, w}};
        for (int[] face : faces) {
            for (int y = from; y < to; y++) {
                for (int x = 0; x < face[1]; x++) {
                    int color = scaleColor(face[0] - u + x, y, random);
                    img.set(face[0] + x, sideY + y, x == 0 || x == face[1] - 1 ? shade(color, 0.88) : color);
                }
            }
        }
        if (from == 0) {
            for (int y = 0; y < d; y++) {
                for (int x = 0; x < w; x++) {
                    img.set(u + d + x, v + y, scaleColor(x, y + 1, random));
                }
            }
        }
        if (to == h) {
            for (int y = 0; y < d; y++) {
                for (int x = 0; x < w; x++) {
                    img.set(u + d + w + x, v + y, shade(CH_DARK, 0.9));
                }
            }
        }
    }

    /** A scale's rows: from which to which pixel it covers, top to bottom (rounded at the bottom). */
    static final int[][] SCALE = {{0, 5}, {0, 5}, {0, 5}, {1, 4}, {2, 3}};
    static final int SCALE_WIDTH = 6;
    static final int SCALE_STEP = 3;

    /** One pixel of chitin scales: rows of rounded scales, each row shifted by half a scale and lying over the next. */
    static int scaleColor(int x, int y, Random random) {
        int row = Math.floorDiv(y, SCALE_STEP);
        int color = CH_DARK;
        for (int r = row - SCALE.length / SCALE_STEP - 1; r <= row; r++) {
            int dy = y - r * SCALE_STEP;
            if (dy < 0 || dy >= SCALE.length) {
                continue;
            }
            int dx = Math.floorMod(x - Math.floorMod(r, 2) * (SCALE_WIDTH / 2), SCALE_WIDTH);
            if (dx < SCALE[dy][0] || dx > SCALE[dy][1]) {
                continue;
            }
            boolean bottom = dy + 1 >= SCALE.length || dx < SCALE[dy + 1][0] || dx > SCALE[dy + 1][1];
            boolean side = dx == SCALE[dy][0] || dx == SCALE[dy][1];
            // Low contrast on purpose: at the size armor is seen, black tips and bright glints read as spots, not scales.
            if (bottom) {
                color = dy == SCALE.length - 1 ? shade(CH_DARK, 0.85) : CH_DARK;
            } else if (side && dy > 0) {
                color = shade(CH_BASE, 0.88);
            } else if (dy == 0) {
                color = CH_LIGHT;
            } else if (dy == 1 && dx <= SCALE_WIDTH / 2) {
                color = shade(CH_BASE, 1.12);
            } else {
                color = CH_BASE;
            }
            break;
        }
        return shade(color, 0.97 + random.nextDouble() * 0.06);
    }

    /** One side row of a box (all four side faces) in a colour, or cleared with 0. */
    static void band(Img img, int u, int v, int w, int d, int row, int color) {
        for (int x = 0; x < 2 * (w + d); x++) {
            img.set(u + x, v + d + row, color);
        }
    }

    /** A belt or cuff: a dark band with a lit stud every third pixel. */
    static void studded(Img img, int u, int v, int w, int d, int row) {
        for (int x = 0; x < 2 * (w + d); x++) {
            img.set(u + x, v + d + row, x % 3 == 1 ? CH_LIGHT : CH_OUT);
        }
    }

    // --- The nest-building palette and the new chambers ---
    //
    // Painted on a tone map: each pixel is an index into the material's ramp (dark to light), so shading is +-1 tone.

    static int[] ramp(int... rgb) {
        int[] out = new int[rgb.length];
        for (int i = 0; i < rgb.length; i++) {
            out[i] = 0xFF000000 | rgb[i];
        }
        return out;
    }

    /** Tileable value noise, 0..1, lattice every {@code cell} px (a divisor of 16), smoothstep between lattice points. */
    static double[][] valueNoise(long seed, int cell) {
        Random random = new Random(seed);
        int n = 16 / cell;
        double[][] lattice = new double[n][n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                lattice[y][x] = random.nextDouble();
            }
        }
        double[][] out = new double[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double gx = x / (double) cell;
                double gy = y / (double) cell;
                int x0 = (int) Math.floor(gx);
                int y0 = (int) Math.floor(gy);
                double tx = gx - x0;
                double ty = gy - y0;
                tx = tx * tx * (3 - 2 * tx);
                ty = ty * ty * (3 - 2 * ty);
                double a = lattice[y0 % n][x0 % n];
                double b = lattice[y0 % n][(x0 + 1) % n];
                double c = lattice[(y0 + 1) % n][x0 % n];
                double d = lattice[(y0 + 1) % n][(x0 + 1) % n];
                out[y][x] = (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
            }
        }
        return out;
    }

    /** A tone map from two octaves of noise and a little per-pixel jitter, spread over {@code tones} tones. */
    static int[][] clusters(long seed, int tones, double jitter, double bias) {
        double[][] big = valueNoise(seed, 8);
        double[][] small = valueNoise(seed * 31 + 7, 4);
        double[][] fine = valueNoise(seed * 17 + 3, 2);
        Random random = new Random(seed ^ 0x5DEECE66DL);
        int[][] t = new int[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double v = big[y][x] * 0.45 + small[y][x] * 0.35 + fine[y][x] * 0.2 + (random.nextDouble() - 0.5) * jitter + bias;
                // Stretch the middle so all tones get used.
                v = Math.clamp((v - 0.5) * 1.9 + 0.5, 0, 0.9999);
                t[y][x] = (int) (v * tones);
            }
        }
        return t;
    }

    static void render(Img img, int[][] t, int[] ramp) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.set(x, y, ramp[Math.clamp(t[y][x], 0, ramp.length - 1)]);
            }
        }
    }

    static void tone(int[][] t, int x, int y, int delta, int max) {
        int wx = Math.floorMod(x, 16);
        int wy = Math.floorMod(y, 16);
        t[wy][wx] = Math.clamp(t[wy][wx] + delta, 0, max);
    }

    /** Soil pellets: 2x2 crumbs lit at the top left, with a shadow; they wrap across the edges so the block tiles. */
    static void pellets(int[][] t, int max, long seed, int count) {
        Random random = new Random(seed);
        for (int i = 0; i < count; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            int base = max - 1 - random.nextInt(2);
            t[y][x] = Math.min(max, base + 1);
            t[y][(x + 1) % 16] = base;
            t[(y + 1) % 16][x] = base;
            t[(y + 1) % 16][(x + 1) % 16] = base - 1;
            tone(t, x + 1, y + 2, -2, max);
            tone(t, x + 2, y + 1, -1, max);
        }
    }

    /** Brick courses as a tone map; sets {@code mortar} to 1 on the seams and 2 on the corners that {@code rounded} knocks off. */
    static int[][] bricks(long seed, int tones, int[] rows, int[] widths, int[] offsets, boolean rounded, int[][] mortar) {
        int[][] t = new int[16][16];
        Random random = new Random(seed);
        int y0 = 0;
        for (int row = 0; row < rows.length; row++) {
            int h = rows[row];
            int w = widths[row];
            for (int bx = offsets[row]; bx < offsets[row] + 16; bx += w) {
                double bias = (random.nextDouble() - 0.5) * 0.22;
                int[][] field = clusters(random.nextLong(), tones, 0.18, bias);
                for (int dy = 0; dy < h; dy++) {
                    for (int dx = 0; dx < w; dx++) {
                        int x = Math.floorMod(bx + dx, 16);
                        int y = y0 + dy;
                        boolean seamRow = dy == h - 1;
                        boolean seamCol = dx == w - 1;
                        boolean corner = rounded && (dx == 0 || dx == w - 2) && (dy == 0 || dy == h - 2);
                        if (seamRow || seamCol) {
                            mortar[y][x] = 1;
                            t[y][x] = 0;
                        } else if (corner) {
                            mortar[y][x] = 2;
                            t[y][x] = 1;
                        } else {
                            int v = field[y][x];
                            if (dy == 0) {
                                v += 1;
                            } else if (dy == h - 2) {
                                v -= 1;
                            }
                            if (dx == w - 2 && dy > 0) {
                                v -= 1;
                            }
                            t[y][x] = Math.clamp(v, 1, tones - 1);
                        }
                    }
                }
            }
            y0 += h;
        }
        return t;
    }

    static int[][] grid(int value) {
        int[][] g = new int[16][16];
        for (int[] row : g) {
            Arrays.fill(row, value);
        }
        return g;
    }

    /** A brick texture: bricks in the ramp, mortar (1) and rounded corners (2) in their own colours. */
    static Img brickImg(int[][] t, int[][] mortar, int[] ramp, int mortarColor, int cornerColor) {
        Img img = new Img(16, 16);
        render(img, t, ramp);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (mortar[y][x] == 1) {
                    img.set(x, y, mortarColor);
                } else if (mortar[y][x] == 2) {
                    img.set(x, y, cornerColor);
                }
            }
        }
        return img;
    }

    static final int[] SOIL = ramp(0x3B2416, 0x553520, 0x6E462A, 0x875834, 0x9F6B40, 0xB7814F);
    /**
     * Anthill soil in the tone of the ground round it (SoilTone in the mod): the same pellets and laminae, in the colours
     * of earth, sand, red sand, frozen ground, bare rock, a pale garden, dark rock and the Nether.
     */
    static final String[] SOIL_TONES = {"earth", "sand", "red", "frost", "stone", "pale", "dark", "nether"};
    static final int[][] SOIL_RAMPS = {
            SOIL,
            ramp(0x93805A, 0xA59366, 0xB7A777, 0xC8BA89, 0xD6C99A, 0xE2D7AC),
            ramp(0x6A3014, 0x86401A, 0xA2511F, 0xBA6326, 0xCB7533, 0xD98A47),
            ramp(0x6C6A69, 0x82807F, 0x999897, 0xB1B1B1, 0xCACCCD, 0xE3E7E8),
            ramp(0x4C4A47, 0x5F5D59, 0x73706C, 0x87847F, 0x9B9893, 0xAFACA6),
            ramp(0x4C4E48, 0x5D6058, 0x6F7369, 0x82867B, 0x969A8E, 0xAAAFA2),
            ramp(0x252329, 0x333139, 0x424049, 0x52505A, 0x63616C, 0x76747F),
            ramp(0x3C191B, 0x502123, 0x652B2D, 0x7A3638, 0x8D4345, 0x9F5154)};
    static final int[][] PACKED_RAMPS = {
            ramp(0x3A2417, 0x4F321F, 0x654129, 0x7B5034, 0x91623F),
            ramp(0x8B7A54, 0x9D8C61, 0xAF9F70, 0xC0B180, 0xCFC191),
            ramp(0x662E14, 0x7E3E19, 0x964E1E, 0xAC5E25, 0xBE6F31),
            ramp(0x666463, 0x7A7877, 0x8F8E8D, 0xA5A5A5, 0xBCBDBE),
            ramp(0x484643, 0x595754, 0x6B6965, 0x7D7B77, 0x908D89),
            ramp(0x484A45, 0x585B54, 0x696C64, 0x7B7F75, 0x8D9186),
            ramp(0x222026, 0x2F2D35, 0x3D3B44, 0x4C4A54, 0x5C5A65),
            ramp(0x38181A, 0x4A1F21, 0x5D282A, 0x703133, 0x823C3E)};
    static final int[] ADOBE = ramp(0x5A3923, 0x70482C, 0x865936, 0x9C6A41, 0xB27D50);
    static final int[] CHITIN = ramp(0x341E10, 0x4E2C17, 0x683A1E, 0x804A26, 0x985C30, 0xB0713E, 0xC6864E, 0xDDA466, 0xEEC082);
    static final int[] GOLD = ramp(0x5E420F, 0x8E6A1A, 0xBF962B, 0xE2BF4A, 0xF8E28A);
    static final int[] AMBER = ramp(0x3E1C05, 0x5A2A08, 0x7A3D0B, 0x9A520F, 0xB66816, 0xCC7F20, 0xE09A34, 0xF0BE62);
    static final int[] FUNGUS = ramp(0x6E604C, 0x8C7D64, 0xAA9B7E, 0xC5B797, 0xDCCFB0, 0xEEE4CA, 0xFAF4E2);
    static final int[] GLOW = ramp(0x16221E, 0x1F322C, 0x2A453B, 0x34604F, 0x3F8A6F, 0x5DBE97, 0x97EBC6, 0xDBFFEE);

    /** The chitin blocks' cuticle (a red-brown, calmer than the items' caramel) and the royal blocks' wine and old gold. */
    static final int[] CUTICLE = ramp(0x3F2219, 0x4F2B1E, 0x603524, 0x72402B, 0x844C33, 0x96593C, 0xA86947, 0xBA7C56);
    static final int[] WINE = ramp(0x2C1519, 0x3A1C21, 0x48242A, 0x572C33, 0x66353D, 0x774048, 0x894C55);
    static final int[] OLD_GOLD = ramp(0x6B5220, 0x8F7030, 0xB39246, 0xD1B463);

    /** A distance along a tile's side, the short way round its edge. */
    static double around(double d) {
        return d - 16 * Math.round(d / 16);
    }

    static void nestBlocks() {
        // --- Anthill: soil and packed soil in the tone of each ground, adobe bricks, polished bricks, a pillar ---
        for (int tone = 0; tone < SOIL_TONES.length; tone++) {
            String suffix = tone == 0 ? "" : "_" + SOIL_TONES[tone];
            {
                // Calm earth in the middle tones, so the pellets on it read: lit crumbs with a shadow under them.
                int[][] t = clusters(101, 3, 0.25, 0);
                for (int[] row : t) {
                    for (int x = 0; x < 16; x++) {
                        row[x] += 1;
                    }
                }
                pellets(t, SOIL.length - 1, 102, 9);
                Img img = new Img(16, 16);
                render(img, t, SOIL_RAMPS[tone]);
                img.save("block/anthill_soil" + suffix);
            }
            {
                // Pellets pressed flat: thin horizontal laminae, every few rows a darker seam.
                int[][] t = clusters(111, 5, 0.2, 0);
                double[][] wave = valueNoise(112, 8);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        int band = (y + (int) Math.round(wave[0][x] * 2)) % 4;
                        if (band == 0) {
                            t[y][x] = Math.max(0, t[y][x] - 2);
                        } else if (band == 1) {
                            t[y][x] = Math.min(4, t[y][x] + 1);
                        }
                    }
                }
                Img img = new Img(16, 16);
                render(img, t, PACKED_RAMPS[tone]);
                img.save("block/packed_anthill_soil" + suffix);
            }
        }
        {
            int[][] mortar = new int[16][16];
            int[][] t = bricks(121, ADOBE.length, new int[] {4, 4, 4, 4}, new int[] {8, 8, 8, 8}, new int[] {0, 4, 0, 4}, true, mortar);
            pellets(t, ADOBE.length - 1, 122, 2);
            brickImg(t, mortar, ADOBE, hex(0x3B2416), hex(0x4A2F1C)).save("block/anthill_bricks");
        }
        {
            // Two big pressed slabs per row, their faces smoothed by the ants' mandibles: calm clusters, a lit rim.
            int[][] mortar = new int[16][16];
            int[][] t = bricks(131, ADOBE.length, new int[] {8, 8}, new int[] {16, 16}, new int[] {0, 8}, false, mortar);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (mortar[y][x] == 0 && (y % 8 == 1 || y % 8 == 6)) {
                        t[y][x] = Math.clamp(t[y][x] + (y % 8 == 1 ? 1 : -1), 1, ADOBE.length - 1);
                    }
                }
            }
            brickImg(t, mortar, ramp(0x6A4429, 0x7F5333, 0x94633E, 0xA9744B, 0xBC875B), hex(0x452B19), hex(0x452B19))
                    .save("block/polished_anthill_bricks");
        }
        {
            // Nest pillar: a column the ants built up in rings of pellets, ring seams every 4 rows, lit left.
            int[][] t = clusters(141, ADOBE.length, 0.15, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int v = t[y][x];
                    v += x < 3 ? 1 : x > 12 ? -1 : 0;
                    if (y % 4 == 3) {
                        v = 0;
                    } else if (y % 4 == 0) {
                        v += 1;
                    }
                    t[y][x] = Math.clamp(v, 0, ADOBE.length - 1);
                }
            }
            Img side = new Img(16, 16);
            render(side, t, ADOBE);
            for (int y = 0; y < 16; y++) {
                side.set(0, y, hex(0x452B19));
                side.set(15, y, hex(0x452B19));
            }
            side.save("block/nest_pillar");
            Img top = new Img(16, 16);
            int[][] rings = clusters(142, ADOBE.length, 0.15, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double r = Math.hypot(x - 7.5, y - 7.5);
                    int v = rings[y][x];
                    if ((int) r % 3 == 2) {
                        v -= 2;
                    }
                    rings[y][x] = Math.clamp(v, 0, ADOBE.length - 1);
                }
            }
            render(top, rings, ADOBE);
            border(top, 0, 0, 16, 16, hex(0x452B19));
            top.save("block/nest_pillar_top");
        }

        // --- Chitin: a mosaic of scutes, polished, plates in courses, tiles ---
        {
            // Raw chitin: scutes fitted edge to edge, each a low dome: lit along its upper left edge, shaded along its
            // lower right, mottled in between. Their middles are placed by hand.
            double[][] middles = {{2.5, 2.5}, {9.0, 1.5}, {14.0, 6.0}, {6.5, 7.0}, {11.0, 11.5}, {2.0, 11.0}, {6.5, 14.0}};
            int[] body = {4, 3, 4, 5, 3, 4, 3};
            int[][] grain = clusters(201, 3, 0.45, 0);
            int[][] owner = new int[16][16];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int nearest = 0;
                    double first = 99;
                    double second = 99;
                    for (int i = 0; i < middles.length; i++) {
                        double d = Math.hypot(around(x - middles[i][0]), around(y - middles[i][1]));
                        if (d < first) {
                            second = first;
                            first = d;
                            nearest = i;
                        } else if (d < second) {
                            second = d;
                        }
                    }
                    owner[y][x] = second - first < 0.9 ? -1 : nearest;   // -1: the seam between two scutes
                }
            }
            Img img = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int own = owner[y][x];
                    int v;
                    if (own < 0) {
                        v = grain[y][x] == 2 ? 1 : 0;
                    } else if (owner[(y + 15) % 16][x] < 0 || owner[y][(x + 15) % 16] < 0) {
                        v = body[own] + 2;                       // the edge that faces the light
                    } else if (owner[(y + 1) % 16][x] < 0 || owner[y][(x + 1) % 16] < 0) {
                        v = body[own] - 1;                       // the edge that turns away
                    } else {
                        v = body[own] + grain[y][x] - 1;
                    }
                    img.set(x, y, CUTICLE[Math.clamp(v, 0, 7)]);
                }
            }
            img.save("block/chitin_block");
        }
        {
            // Polished: one mottled plate per face, a sheen in two strokes, a rim lit above and left, dark below and right.
            int[][] grain = clusters(211, 3, 0.4, 0);
            Img img = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int v = 3 + grain[y][x];
                    int diagonal = x + y;
                    if (diagonal == 8 && x >= 2 && x <= 6 || diagonal == 11 && x >= 4 && x <= 6) {
                        v = 6;                                   // the sheen
                    }
                    if (y == 15 || x == 15) {
                        v = 1;
                    } else if (y == 0 || x == 0) {
                        v = 6;
                    } else if (y == 14 || x == 14) {
                        v = 2 + grain[y][x] / 2;
                    }
                    img.set(x, y, CUTICLE[v]);
                }
            }
            img.set(15, 0, CUTICLE[3]);
            img.set(0, 15, CUTICLE[3]);
            img.set(3, 0, CUTICLE[7]);
            img.set(0, 5, CUTICLE[7]);
            img.save("block/polished_chitin");
        }
        {
            // Chitin bricks: carapace plates in staggered courses, each lit along its top over a dark joint. No two plates
            // of one tone side by side.
            Img img = new Img(16, 16);
            int[][] grain = clusters(221, 3, 0.45, 0);
            int[][] courses = {{0, 5, 0, 9}, {5, 5, 4, 13}, {10, 6, 2, 11}}; // top row, height, the two sutures' x
            for (int ci = 0; ci < courses.length; ci++) {
                int[] course = courses[ci];
                int h = course[1];
                for (int b = 0; b < 2; b++) {
                    int joint = course[2 + b];
                    int start = joint + 1;
                    int end = course[2 + (1 - b)] + (b == 1 ? 16 : 0); // the next suture, wrapping round the tile
                    int w = end - start;
                    int base = 3 + (ci + b) % 2;
                    for (int r = 0; r < h; r++) {
                        int y = course[0] + r;
                        img.set(joint, y, CUTICLE[r == 0 ? 1 : 0]);
                        for (int c = 0; c < w; c++) {
                            int x = Math.floorMod(start + c, 16);
                            int v;
                            if (r == h - 1) {
                                v = grain[y][x] == 2 ? 1 : 0;          // the joint, in the shadow of this plate
                            } else if (r == 0) {
                                v = c == w - 1 ? base : base + 2;      // the plate's upper edge, lit
                            } else if (c == 0) {
                                v = base + 1;                          // its left edge, lit a little
                            } else if (r == h - 2 || c == w - 1) {
                                v = base - 1;                          // turning under
                            } else {
                                v = base + grain[y][x] - 1;            // the dome, mottled
                            }
                            img.set(x, y, CUTICLE[Math.clamp(v, 0, 7)]);
                        }
                    }
                    // A chip out of one corner of each plate, never the same corner twice running.
                    int chipX = Math.floorMod((ci + b) % 2 == 0 ? start : start + w - 1, 16);
                    img.set(chipX, course[0], CUTICLE[1]);
                }
            }
            img.save("block/chitin_bricks");
        }
        {
            // Tiles: four mottled plates with clipped corners, every other one a tone deeper, a stud where the corners meet.
            Img img = new Img(16, 16);
            int[][] grain = clusters(231, 3, 0.4, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int dx = x % 8;
                    int dy = y % 8;
                    int cx = Math.min(dx, 7 - dx);
                    int cy = Math.min(dy, 7 - dy);
                    int deep = (x / 8 + y / 8) % 2;
                    int v;
                    if (cx + cy == 0) {
                        v = 1;                                   // the stud between four tiles
                    } else if (dx == 7 || dy == 7 || cx + cy == 1 && (dx > 3 || dy > 3)) {
                        v = grain[y][x] == 2 ? 1 : 0;
                    } else if (dx == 0 || dy == 0 || cx + cy == 1) {
                        v = 6 - deep;
                    } else if (dx == 6 || dy == 6) {
                        v = 3 - deep;
                    } else {
                        v = 3 - deep + grain[y][x];
                    }
                    img.set(x, y, CUTICLE[v]);
                }
            }
            for (int[] p : new int[][] {{0, 0}, {8, 8}, {8, 0}, {0, 8}}) {
                img.set(p[0], p[1], CUTICLE[7]);
                img.set(Math.floorMod(p[0] - 1, 16), Math.floorMod(p[1] - 1, 16), CUTICLE[0]);
            }
            img.save("block/chitin_tiles");
        }

        // --- Amber: a block with an ant caught in it, bricks, glass, reinforced ---
        {
            int[][] t = clusters(301, AMBER.length, 0.15, 0.05);
            // Light comes through: brighter towards the middle, deeper at the rim.
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double r = Math.hypot(x - 7.5, y - 7.5);
                    t[y][x] = Math.clamp(t[y][x] + (r < 4 ? 1 : r > 8 ? -1 : 0), 1, AMBER.length - 2);
                }
            }
            Img img = new Img(16, 16);
            render(img, t, AMBER);
            // The ant inside: a tiny side-on silhouette, dark and slightly blurred into the amber.
            int ant = hex(0x2A1204);
            int haze = hex(0x5E2D08);
            int[][] body = {{5, 8}, {6, 8}, {7, 7}, {8, 7}, {9, 8}, {10, 8}, {10, 7}, {11, 8}, {6, 9}};
            for (int[] p : body) {
                img.set(p[0], p[1], ant);
            }
            for (int[] p : new int[][] {{4, 7}, {4, 6}, {6, 10}, {8, 9}, {9, 10}, {11, 9}, {12, 10}}) {
                img.set(p[0], p[1], haze);
            }
            // Bubbles caught with it.
            img.set(3, 3, AMBER[7]);
            img.set(12, 4, AMBER[7]);
            img.set(13, 12, AMBER[6]);
            img.set(2, 12, AMBER[6]);
            img.save("block/amber_block");
        }
        {
            int[][] mortar = new int[16][16];
            int[][] t = bricks(313, 6, new int[] {5, 5, 6}, new int[] {16, 8, 16}, new int[] {5, 2, 11}, false, mortar);
            Img img = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    img.set(x, y, mortar[y][x] != 0 ? CHITIN[1] : AMBER[Math.min(7, 2 + t[y][x])]);
                }
            }
            // A glossy streak on each brick's upper left.
            for (int[] brick : new int[][] {{5, 0}, {2, 5}, {10, 5}, {11, 10}}) {
                img.set(Math.floorMod(brick[0] + 1, 16), brick[1], AMBER[7]);
                img.set(Math.floorMod(brick[0] + 2, 16), brick[1], AMBER[6]);
                img.set(Math.floorMod(brick[0] + 3, 16), brick[1], AMBER[6]);
                img.set(Math.floorMod(brick[0] + 1, 16), brick[1] + 1, AMBER[6]);
            }
            img.save("block/amber_bricks");
        }
        {
            // Amber glass: semi-transparent, with a deeper rim and a few streaks. 26.x picks the render type from the alpha.
            Img img = new Img(16, 16);
            int[][] t = clusters(321, 3, 0.1, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean rim = x == 0 || y == 0 || x == 15 || y == 15;
                    int c = rim ? AMBER[3] : AMBER[5 + Math.min(1, t[y][x])];
                    img.set(x, y, (rim ? 220 : 110 + t[y][x] * 10) << 24 | (c & 0xFFFFFF));
                }
            }
            for (int i = 0; i < 4; i++) {
                img.set(3 + i, 5 - i, 0xD0000000 | (AMBER[7] & 0xFFFFFF));
                img.set(9 + i, 13 - i, 0xC0000000 | (AMBER[7] & 0xFFFFFF));
            }
            img.save("block/amber_glass");
        }
        {
            // Reinforced: four amber panes in a lattice of Hardened Chitin, studded where the bars cross.
            Img img = new Img(16, 16);
            int[][] t = clusters(331, 4, 0.15, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean bar = x <= 1 || y <= 1 || x == 8 || x == 7 || y == 7 || y == 8;
                    if (bar) {
                        boolean lit = x == 0 || y == 0 || x == 7 && y > 1 || y == 7 && x > 1;
                        img.set(x, y, lit ? CHITIN[3] : CHITIN[1]);
                    } else {
                        int v = 3 + t[y][x];
                        int px = x % 8;
                        int py = y % 8;
                        if (px == 2 || py == 2) {
                            v -= 2; // pane shadow under the bars
                        } else if (px == 3 && py == 3) {
                            v = 7;
                        }
                        img.set(x, y, AMBER[Math.clamp(v, 0, AMBER.length - 1)]);
                    }
                }
            }
            for (int[] p : new int[][] {{0, 0}, {7, 0}, {0, 7}, {7, 7}}) {
                img.set(p[0], p[1], CHITIN[6]);
                img.set(p[0] + 1, p[1] + 1, CHITIN[0]);
            }
            img.save("block/reinforced_amber");
        }

        // --- Fungal: a fungus garden, its bricks, and the glowing kind ---
        {
            int[][] t = clusters(401, FUNGUS.length - 1, 0.25, 0.05);
            Img img = new Img(16, 16);
            render(img, t, FUNGUS);
            // Gongylidia: the swollen hyphae tips the ants eat, little yellow-cream knobs in clumps.
            Random random = new Random(402);
            for (int i = 0; i < 6; i++) {
                int x = random.nextInt(16);
                int y = random.nextInt(16);
                img.set(x, y, hex(0xF2DC96));
                img.set((x + 1) % 16, y, hex(0xE2C273));
                img.set(x, (y + 1) % 16, hex(0xC9A85A));
            }
            // Fine hyphae threads in the hollows.
            for (int i = 0; i < 5; i++) {
                int x = random.nextInt(16);
                int y = random.nextInt(16);
                img.set(x, y, FUNGUS[0]);
                img.set((x + 1) % 16, (y + 1) % 16, FUNGUS[1]);
            }
            img.save("block/fungal_block");
        }
        {
            int[][] mortar = new int[16][16];
            int[][] t = bricks(411, 5, new int[] {5, 5, 6}, new int[] {8, 8, 8}, new int[] {0, 4, 0}, true, mortar);
            Img img = brickImg(t, mortar, ramp(0x9B8B70, 0xB9A98A, 0xD3C5A5, 0xE7DCC0, 0xF6EFDC), hex(0x5E5040), hex(0x7A6B55));
            // Hyphae creeping over the mortar.
            img.set(3, 4, hex(0xC5B797));
            img.set(12, 9, hex(0xC5B797));
            img.set(7, 15, hex(0xC5B797));
            img.save("block/fungal_bricks");
        }
        {
            // Glowing fungus: bioluminescent clumps on a dark substrate.
            int[][] t = clusters(421, GLOW.length - 1, 0.3, -0.1);
            Img img = new Img(16, 16);
            render(img, t, GLOW);
            Random random = new Random(422);
            for (int i = 0; i < 3; i++) {
                int x = random.nextInt(16);
                int y = random.nextInt(16);
                img.set(x, y, GLOW[7]);
                img.set((x + 1) % 16, y, GLOW[6]);
                img.set(x, (y + 1) % 16, GLOW[6]);
                img.set(Math.floorMod(x - 1, 16), y, GLOW[5]);
            }
            img.save("block/glowing_fungal_block");
        }

        // --- Royal: wine-dark chitin for a Queen's chamber; gold only as studs on the worked blocks ---
        {
            // The Queen's own cuticle: rounded scales four rows to a block, each row half a scale along and lying over
            // the next. A scale's lower edge catches the light and shades the scale under it; its face is mottled. No gold.
            Img img = new Img(16, 16);
            int[][] grain = clusters(501, 3, 0.45, 0);
            int[][] owner = new int[16][16];
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    // The tip of a scale of the row above, where it reaches this far down; else the scale of this row.
                    int above = Math.floorDiv(y, 4) - 1;
                    double down = (y - above * 4 + 0.5) / 8.0;
                    double halfWidth = 4 * Math.sqrt(1 - down * down);
                    double fromMiddle = Math.abs(Math.floorMod(x - Math.floorMod(above, 2) * 4, 8) + 0.5 - 4);
                    int row = fromMiddle <= halfWidth ? above : above + 1;
                    int column = Math.floorDiv(x - Math.floorMod(row, 2) * 4, 8);
                    owner[y][x] = Math.floorMod(row, 4) * 4 + Math.floorMod(column, 2);
                }
            }
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int row = owner[y][x] / 4;
                    int inScale = Math.floorMod(x - row % 2 * 4, 8);
                    // Every other scale a tone deeper, so the rows do not read as stripes.
                    int base = 3 + (owner[y][x] % 4 + row / 2) % 2;
                    int v;
                    if (owner[(y + 1) % 16][x] != owner[y][x]) {
                        v = inScale <= 4 ? 6 : 5;                // the lower edge, lit on its left
                    } else if (owner[(y + 15) % 16][x] != owner[y][x]) {
                        v = grain[y][x] == 2 ? 1 : 0;            // in the shadow of the scale above
                    } else {
                        v = base + grain[y][x] - 1;
                    }
                    img.set(x, y, WINE[Math.clamp(v, 0, 6)]);
                }
            }
            img.save("block/royal_chitin_block");
        }
        {
            // Bricks: four mottled courses in dark joints, a small gold stud in the middle of two of them.
            int[][] mortar = new int[16][16];
            int[][] t = bricks(511, 4, new int[] {4, 4, 4, 4}, new int[] {8, 8, 8, 8}, new int[] {0, 4, 0, 4}, false, mortar);
            int[][] grain = clusters(512, 3, 0.45, 0);
            Img img = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    // A brick's top row is lit, the row over the joint turns under.
                    int v = y % 4 == 0 ? 5 : y % 4 == 2 ? 2 + grain[y][x] / 2 : 2 + t[y][x];
                    img.set(x, y, mortar[y][x] != 0 ? WINE[grain[y][x] == 2 ? 1 : 0] : WINE[Math.clamp(v, 1, 6)]);
                }
            }
            for (int[] p : new int[][] {{3, 1}, {11, 9}}) {
                img.set(p[0], p[1], OLD_GOLD[3]);
                img.set(p[0] + 1, p[1], OLD_GOLD[2]);
                img.set(p[0], p[1] + 1, OLD_GOLD[1]);
                img.set(p[0] + 1, p[1] + 1, OLD_GOLD[0]);
            }
            img.save("block/royal_chitin_bricks");
        }
        {
            // Pillar: flutes, each lit on its left and deep on its right, between a gold fillet at each end; the top a
            // ring with four gold studs.
            Img side = new Img(16, 16);
            int[][] grain = clusters(521, 3, 0.4, 0);
            int[] flute = {0, 5, 4, 2};
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int c;
                    if (y == 1 || y == 14) {
                        c = OLD_GOLD[x % 4 == 1 ? 3 : x % 4 == 0 ? 0 : 1 + grain[y][x] / 2];
                    } else if (y == 0 || y == 15) {
                        c = WINE[y == 0 ? 5 : 1];
                    } else if (y == 2 || y == 13) {
                        c = WINE[y == 2 ? 0 : 2];
                    } else {
                        c = WINE[Math.clamp(flute[x % 4] + (x % 4 == 0 ? 0 : grain[y][x] - 1), 0, 6)];
                    }
                    side.set(x, y, c);
                }
            }
            side.save("block/royal_chitin_pillar");
            Img top = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double r = Math.hypot(x - 7.5, y - 7.5);
                    int v = r > 7.2 ? grain[y][x] / 2 : r > 6.2 ? 2 : r > 5.0 ? (x + y < 15 ? 6 : 4) : r > 4.0 ? 1 : 2 + grain[y][x] + (r < 2.2 ? 1 : 0);
                    top.set(x, y, WINE[Math.clamp(v, 0, 6)]);
                }
            }
            for (int[] p : new int[][] {{7, 2}, {8, 13}, {2, 8}, {13, 7}}) {
                top.set(p[0], p[1], OLD_GOLD[3]);
            }
            top.save("block/royal_chitin_pillar_top");
        }
        {
            // Chiseled: a framed, mottled panel with the Queen's crown cut in relief; only its three points and its
            // jewel are gold.
            Img img = new Img(16, 16);
            int[][] grain = clusters(531, 3, 0.4, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int v;
                    if (x == 0 || y == 0) {
                        v = 6;
                    } else if (x == 15 || y == 15) {
                        v = 0;
                    } else if (x == 1 || y == 1 || x == 14 || y == 14) {
                        v = 3 + grain[y][x] / 2;
                    } else if (x == 2 || y == 2) {
                        v = 0;                                   // the panel is sunk: its upper and left walls in shadow
                    } else if (x == 13 || y == 13) {
                        v = 4;                                   // and its lower and right walls in the light
                    } else {
                        v = 1 + grain[y][x];
                    }
                    img.set(x, y, WINE[v]);
                }
            }
            img.set(15, 0, WINE[3]);
            img.set(0, 15, WINE[3]);
            String[] crown = {
                    "g...g...g",
                    "H...H...L",
                    "HL.LHL.LL",
                    "HLLLLLLLd",
                    "HLLLJLLLd",
                    "sssssssss",
                    "HLLLLLLLd"};
            for (int y = 0; y < crown.length; y++) {
                for (int x = 0; x < crown[y].length(); x++) {
                    int c = switch (crown[y].charAt(x)) {
                        case 'g' -> OLD_GOLD[3];
                        case 'H' -> WINE[6];
                        case 'L' -> WINE[5];
                        case 'd' -> WINE[4];
                        case 's' -> WINE[2];
                        case 'J' -> OLD_GOLD[3];
                        default -> 0;
                    };
                    if (c != 0) {
                        img.set(4 + x, 4 + y, c);
                    }
                }
            }
            img.save("block/chiseled_royal_chitin");
        }

        // --- Fittings ---
        doorAndTrapdoor();
        {
            // Pheromone Lamp: four glowing gland sacs held in a chitin cage.
            Img img = new Img(16, 16);
            int[] glow = ramp(0x9A520C, 0xD07A14, 0xF2A42A, 0xFFCF52, 0xFFEC98, 0xFFFBE2);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    img.set(x, y, (x == 0 || y == 0) ? CHITIN[3] : (x == 15 || y == 15) ? CHITIN[0] : CHITIN[1]);
                }
            }
            for (int[] c : new int[][] {{4, 4}, {11, 4}, {4, 11}, {11, 11}}) {
                for (int y = -3; y <= 3; y++) {
                    for (int x = -3; x <= 3; x++) {
                        double r = Math.hypot(x + 0.5, y + 0.5);
                        if (r <= 3.3) {
                            int v = r > 2.6 ? 1 : r > 1.8 ? 2 : r > 1.0 ? 3 : 4;
                            if (x <= -1 && y <= -1 && r < 2.0) {
                                v = 5;
                            }
                            img.set(c[0] + x, c[1] + y, glow[v]);
                        }
                    }
                }
            }
            // Bars of the cage between the sacs.
            for (int i = 1; i < 15; i++) {
                img.set(i, 8, CHITIN[2]);
                img.set(8, i, CHITIN[2]);
                img.set(i, 7, CHITIN[4]);
                img.set(7, i, CHITIN[4]);
            }
            img.save("block/pheromone_lamp");
        }
        broodClusters();
        {
            // Formicarium Glass: the colony case's glass with its wooden corner posts (faintly tinted, see-through).
            Img img = new Img(16, 16);
            int frame = hex(0x7A5634);
            int frameDark = hex(0x553B22);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean edge = x == 0 || y == 0 || x == 15 || y == 15;
                    img.set(x, y, edge ? ((x == 15 || y == 15) ? frameDark : frame) : 0x30D8F0F0);
                }
            }
            for (int i = 0; i < 4; i++) {
                img.set(3 + i, 7 - i, 0x80FFFFFF);
                img.set(4 + i, 7 - i, 0x50FFFFFF);
                img.set(10 + i, 12 - i, 0x60FFFFFF);
            }
            img.save("block/terrarium_glass_block");
        }
    }

    /** The Nest Door (two halves and its item) and Trapdoor: chitin frames around packed-soil panels, round tunnel windows. */
    /**
     * The Nest Door and Nest Trapdoor: packed soil panels in a chitin frame, held by chitin bands with a stud at each
     * end. The door's upper half has a round window with a raised rim (see-through: cutout), its lower half a latch.
     */
    static void doorAndTrapdoor() {
        int[] soil = PACKED_RAMPS[0];
        int[][] earth = clusters(601, 4, 0.3, 0);
        int[][] grain = clusters(602, 3, 0.45, 0);
        for (int half = 0; half < 2; half++) {
            Img img = new Img(16, 16);
            // The rows of chitin across this half: a band's lit edge, its face, its underside, the shadow it casts.
            int[] lit = half == 0 ? new int[] {0, 13} : new int[] {6, 13};
            int[] face = half == 0 ? new int[] {1, 14, 15} : new int[] {0, 7, 14};
            int[] under = half == 0 ? new int[] {} : new int[] {8};
            int[] shadow = half == 0 ? new int[] {2} : new int[] {1, 9, 15};
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int c;
                    if (x == 0) {
                        c = CUTICLE[6];
                    } else if (x == 15) {
                        c = CUTICLE[0];
                    } else if (has(shadow, y) && (x >= 2 && x <= 13 || y == 15)) {
                        c = CUTICLE[grain[y][x] == 2 ? 1 : 0];
                    } else if (has(lit, y)) {
                        c = CUTICLE[x == 14 ? 4 : 6];
                    } else if (has(face, y)) {
                        c = CUTICLE[4 + grain[y][x]];
                    } else if (has(under, y)) {
                        c = CUTICLE[2 + grain[y][x] / 2];
                    } else if (x == 1) {
                        c = CUTICLE[4 + grain[y][x]];
                    } else if (x == 14) {
                        c = CUTICLE[3 + grain[y][x]];
                    } else {
                        // The panel: packed soil, darker where the frame on its left shades it.
                        c = soil[x == 2 ? 0 : Math.min(3, earth[y][x] + (y % 5 == 3 ? 1 : 0))];
                    }
                    img.set(x, y, c);
                }
            }
            // A stud at each end of a band.
            for (int row : half == 0 ? new int[] {14} : new int[] {7}) {
                for (int x : new int[] {3, 12}) {
                    img.set(x, row, CUTICLE[7]);
                    img.set(x + 1, row + 1, CUTICLE[0]);
                }
            }
            if (half == 0) {
                // The round window: clear inside, its rim lit above and on the left, dark below and on the right.
                for (int y = 3; y < 13; y++) {
                    for (int x = 3; x < 13; x++) {
                        double r = Math.hypot(x - 7.5, y - 7.5);
                        if (r < 2.6) {
                            img.set(x, y, 0);
                        } else if (r < 3.7) {
                            img.set(x, y, CUTICLE[x + y < 15 ? 7 : x + y == 15 ? 5 : 3]);
                        } else if (r < 4.6 && x + y > 16) {
                            img.set(x, y, soil[0]);              // the rim's shadow on the soil
                        }
                    }
                }
            } else {
                // The latch: a small hooked knob on the side away from the hinge.
                img.set(11, 3, CUTICLE[7]);
                img.set(12, 3, CUTICLE[5]);
                img.set(11, 4, CUTICLE[5]);
                img.set(12, 4, CUTICLE[2]);
                img.set(12, 5, soil[0]);
                img.set(13, 5, soil[0]);
            }
            img.save(half == 0 ? "block/nest_door_top" : "block/nest_door_bottom");
        }
        // The item: the whole door, shrunk into an icon.
        Img item = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 4; x < 12; x++) {
                int c;
                if (x == 4 || y == 0) {
                    c = CUTICLE[6];
                } else if (x == 11 || y == 15) {
                    c = CUTICLE[0];
                } else if (y == 8 || y == 12) {
                    c = CUTICLE[5];
                } else if (y == 9 || y == 13) {
                    c = CUTICLE[1];
                } else {
                    c = soil[earth[y][x]];
                }
                item.set(x, y, c);
            }
        }
        disc(item, 8, 4.5, 1.6, 0);
        item.set(6, 3, CUTICLE[6]);
        item.set(7, 2, CUTICLE[6]);
        item.set(9, 6, CUTICLE[2]);
        item.set(10, 5, CUTICLE[2]);
        item.set(10, 10, CUTICLE[7]);
        item.save("item/nest_door");
        // The trapdoor: the same frame, two bands crossing with a stud where they meet, a breathing hole in each panel.
        Img trap = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c;
                if (x == 0 || y == 0) {
                    c = CUTICLE[6];
                } else if (x == 15 || y == 15) {
                    c = CUTICLE[0];
                } else if (x == 1 || y == 1) {
                    c = CUTICLE[4 + grain[y][x]];
                } else if (x == 14 || y == 14) {
                    c = CUTICLE[3 + grain[y][x]];
                } else if (x == 7 || y == 7) {
                    c = CUTICLE[6];
                } else if (x == 8 || y == 8) {
                    c = CUTICLE[4 + grain[y][x] / 2];
                } else if (x == 9 || y == 9 || x == 2 || y == 2) {
                    c = soil[0];                             // the shadow of a band or of the frame
                } else {
                    c = soil[Math.min(3, earth[y][x])];
                }
                trap.set(x, y, c);
            }
        }
        trap.set(15, 0, CUTICLE[3]);
        trap.set(0, 15, CUTICLE[3]);
        trap.set(7, 7, CUTICLE[7]);
        trap.set(8, 8, CUTICLE[1]);
        for (int[] c : new int[][] {{4, 4}, {11, 4}, {4, 11}, {11, 11}}) {
            trap.set(c[0], c[1], 0);
            trap.set(c[0] + 1, c[1], 0);
            trap.set(c[0], c[1] + 1, 0);
            trap.set(c[0] + 1, c[1] + 1, 0);
            // Lit below and on the right, where the hole's far edge faces the light.
            trap.set(c[0] + 2, c[1], soil[3]);
            trap.set(c[0] + 2, c[1] + 1, soil[3]);
            trap.set(c[0], c[1] + 2, soil[3]);
            trap.set(c[0] + 1, c[1] + 2, soil[3]);
        }
        trap.save("block/nest_trapdoor");
    }

    static boolean has(int[] rows, int row) {
        for (int one : rows) {
            if (one == row) {
                return true;
            }
        }
        return false;
    }

    /** The floors of the new chambers and the End portal's animation. */
    static void newChambers() {
        {
            // Nether Foraging Site: netherrack-red earth with soul-soil patches, embers in the cracks.
            int[][] t = clusters(701, 5, 0.25, 0);
            Img img = new Img(16, 16);
            render(img, t, ramp(0x2C0D0C, 0x461714, 0x5E211C, 0x772D24, 0x8F3C2D));
            Random random = new Random(702);
            for (int i = 0; i < 5; i++) {
                int x = random.nextInt(15);
                int y = random.nextInt(15);
                img.set(x, y, hex(0x4C3A2E));
                img.set(x + 1, y, hex(0x3A2B22));
                img.set(x, y + 1, hex(0x5E4838));
            }
            img.set(4, 11, hex(0xF2A33A));
            img.set(12, 6, hex(0xE07A22));
            img.save("block/nether_foraging_site_top");
        }
        {
            // End Foraging Site: pale end-stone grit, with violet chorus crumbs.
            int[][] t = clusters(711, 5, 0.25, 0.05);
            Img img = new Img(16, 16);
            render(img, t, ramp(0x8D895E, 0xA8A472, 0xC2BE88, 0xD8D49C, 0xEAE7B4));
            Random random = new Random(712);
            for (int i = 0; i < 4; i++) {
                int x = random.nextInt(15);
                int y = random.nextInt(15);
                img.set(x, y, hex(0x8E5E92));
                img.set(x + 1, y + 1, hex(0x6A4270));
            }
            img.save("block/end_foraging_site_top");
        }
        {
            // Colony Connector: the floor around a tunnel mouth going down, a pheromone trail of dots leading to it.
            int[][] t = clusters(721, SOIL.length - 1, 0.25, 0.05);
            pellets(t, SOIL.length - 1, 722, 3);
            Img img = new Img(16, 16);
            render(img, t, SOIL);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double r = Math.hypot(x - 7.5, y - 7.5);
                    if (r < 2.6) {
                        img.set(x, y, hex(0x140C07));
                    } else if (r < 3.4) {
                        img.set(x, y, y < 8 ? hex(0x2B190D) : SOIL[4]);
                    }
                }
            }
            for (int[] p : new int[][] {{1, 2}, {3, 3}, {13, 12}, {14, 14}, {12, 2}, {2, 13}}) {
                img.set(p[0], p[1], hex(0xE6C36A));
            }
            img.save("block/colony_connector_top");
        }
        {
            // The End rift in the little End portal: a starfield drifting through deep teal-black. In 32 frames every layer
            // moves a whole number of tiles (haze and far stars 16 px, the others 32 and 48), so the loop has no seam.
            int frames = 32;
            Img strip = new Img(16, 16 * frames);
            Random random = new Random(731);
            int[][] stars = new int[18][3];
            for (int[] s : stars) {
                s[0] = random.nextInt(16);
                s[1] = random.nextInt(16);
                s[2] = random.nextInt(3);
            }
            int[] starColors = {hex(0x2E6E6A), hex(0x5FB7A4), hex(0xC9F5E6)};
            double[][] haze = valueNoise(732, 8);
            for (int frame = 0; frame < frames; frame++) {
                int drift = frame / 2;
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        double h = haze[Math.floorMod(y - drift, 16)][Math.floorMod(x + drift, 16)];
                        strip.set(x, frame * 16 + y, h > 0.62 ? hex(0x0E2026) : h > 0.4 ? hex(0x081419) : hex(0x040A0E));
                    }
                }
                for (int[] s : stars) {
                    // Near stars move faster than far ones: half a pixel, one and one and a half a frame.
                    int sx = Math.floorMod(s[0] + frame * (s[2] + 1) / 2, 16);
                    int sy = Math.floorMod(s[1] - frame * (s[2] + 1) / 2, 16);
                    strip.set(sx, frame * 16 + sy, starColors[s[2]]);
                }
            }
            strip.save("block/end_rift");
            try {
                Files.writeString(TEX.resolve("block/end_rift.png.mcmeta"), "{\n  \"animation\": {\n    \"frametime\": 4\n  }\n}\n");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    /** Ant Resin and the two trail pheromones. */
    static void nestItems() {
        // Ant Resin: a lump of set resin, glassy, the light it lets through gathered low in it.
        Img resin = item();
        paint(resin, 0, 0, new String[] {
                "................",
                "................",
                ".....eeeee......",
                "...ee77766eo....",
                "..e7WW766554o...",
                "..e7W76655443o..",
                ".e7776655544333o",
                ".e7766555G44332o",
                ".e766555GGG4332o",
                ".e66555GGYG4322o",
                "..e5554GGG43221o",
                "..o54443G433211o",
                "...o4433332211o.",
                "....oo332221oo..",
                "......oooooo....",
                "................"},
                'e', AMBER[2], 'o', AMBER[0], 'W', hex(0xFFF6DC), '7', AMBER[7], '6', AMBER[6], '5', AMBER[5], '4', AMBER[4],
                '3', AMBER[3], '2', AMBER[2], '1', AMBER[1], 'G', hex(0xF6B040), 'Y', hex(0xFFDC7A));
        resin.save("item/ant_resin");
        trailPheromone("item/nether_trail_pheromone", TRAIL_AMPOULE, ramp(0x5A0E08, 0x8E1E0E, 0xC23E16, 0xEC6E22, 0xFFB04A), hex(0xFFE08A));
        trailPheromone("item/end_trail_pheromone", TRAIL_PHIAL, ramp(0x1E0F38, 0x3A1E66, 0x5B3896, 0x3FA79A, 0x8FE8D2), hex(0xF4F0FF));
    }

    /** The Nether trail's vessel: a sealed ampoule, drawn to a tip. */
    static final String[] TRAIL_AMPOULE = {
            ".......EO.......",
            "......EHbO......",
            "......EHbO......",
            ".....EHaabO.....",
            ".....EWabcO.....",
            "......EbcO......",
            ".....EHabcO.....",
            "....EHaaabcO....",
            "....Q111112Q....",
            "....QW222t3Q....",
            "....Q12t233Q....",
            "....Q222333Q....",
            "....Q2t233tQ....",
            "....Q233t44Q....",
            ".....Q3444Q.....",
            "......QQQQ......"};

    /** The End trail's vessel: a stoppered phial cut like a crystal, down to a point. */
    static final String[] TRAIL_PHIAL = {
            "................",
            ".....EEEEO......",
            ".....EHabO......",
            "......EbO.......",
            "......EbO.......",
            ".....EHabO......",
            "....EHaabcO.....",
            "...EH111112Q....",
            "..EW12222t33Q...",
            "..Q122t22333Q...",
            "...Q2222t33Q....",
            "...Q2t23334Q....",
            "....Q233t4Q.....",
            ".....Q334Q......",
            "......Q4Q.......",
            ".......Q........"};

    /** A trail pheromone: its glass vessel, a dotted trail winding down through the scent in it. */
    static void trailPheromone(String path, String[] vessel, int[] liquid, int trail) {
        Img img = item();
        paint(img, 0, 0, vessel, and(GLASS, 'Q', liquid[0], '1', liquid[4], '2', liquid[3], '3', liquid[2], '4', liquid[1], 't', trail));
        img.save(path);
    }

    // --- Chitin gear tiers ---

    /** One tier of chitin gear: its colour ramp (outline to shine), its handle, its eye glint and its surface detail. */
    record GearTier(String name, int[] ramp, int handle, int handleDark, int eyeShine, char detail) {}

    /** Hardened, Infernal and Void: the chitin gear's shapes in each tier's colours, with its own surface detail on top. */
    static final GearTier[] GEAR_TIERS = {
            new GearTier("hardened", new int[] {rgb(42, 30, 24), rgb(74, 58, 48), rgb(110, 90, 74), rgb(149, 128, 112), rgb(200, 180, 158)},
                    STICK, STICK_DARK, rgb(176, 168, 150), 'c'),
            new GearTier("infernal", new int[] {rgb(70, 14, 8), rgb(130, 30, 14), rgb(186, 60, 20), rgb(236, 120, 40), rgb(255, 210, 110)},
                    rgb(250, 196, 60), rgb(196, 112, 22), rgb(255, 150, 40), 'e'),
            new GearTier("void", new int[] {rgb(16, 8, 26), rgb(40, 20, 66), rgb(70, 40, 110), rgb(120, 80, 170), rgb(214, 170, 255)},
                    rgb(236, 228, 214), rgb(150, 120, 156), rgb(150, 240, 200), 's')};

    static Img load(String path) {
        try {
            BufferedImage image = ImageIO.read(TEX.resolve(path + ".png").toFile());
            Img img = new Img(image.getWidth(), image.getHeight());
            for (int y = 0; y < img.h; y++) {
                for (int x = 0; x < img.w; x++) {
                    img.set(x, y, image.getRGB(x, y));
                }
            }
            return img;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static double luma(int c) {
        return 0.299 * ((c >> 16) & 0xFF) + 0.587 * ((c >> 8) & 0xFF) + 0.114 * (c & 0xFF);
    }

    static int lerp(int a, int b, double t) {
        return rgb((int) Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t),
                (int) Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t),
                (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t));
    }

    /** A chitin pixel in a tier's colours: where its brightness falls on the chitin ramp, on the tier's ramp. */
    static int tierColor(int color, GearTier tier) {
        int alpha = color >>> 24;
        if (alpha == 0) {
            return 0;
        }
        int opaque = color | 0xFF000000;
        if (opaque == STICK) {
            return tier.handle;
        }
        if (opaque == STICK_DARK) {
            return tier.handleDark;
        }
        if (opaque == CH_EYE_SHINE) {
            return tier.eyeShine;
        }
        int[] from = {CH_EYE, CH_OUT, CH_DARK, CH_BASE, CH_LIGHT, CH_SHINE};
        int[] to = {shade(tier.ramp[0], 0.7), tier.ramp[0], tier.ramp[1], tier.ramp[2], tier.ramp[3], tier.ramp[4]};
        double l = luma(opaque);
        int result = to[to.length - 1];
        if (l <= luma(from[0])) {
            result = to[0];
        } else {
            for (int i = 0; i < from.length - 1; i++) {
                double a = luma(from[i]);
                double b = luma(from[i + 1]);
                if (l <= b) {
                    result = lerp(to[i], to[i + 1], (l - a) / (b - a));
                    break;
                }
            }
        }
        return (result & 0x00FFFFFF) | alpha << 24;
    }

    /** A stable pseudo-random number for a pixel, so a tier's detail lands in the same places every run. */
    static int hash(int x, int y, int salt) {
        int h = x * 73856093 ^ y * 19349663 ^ salt * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ h >>> 15) & 0x7FFFFFFF;
    }

    static boolean solid(Img img, int x, int y) {
        return img.get(x, y) >>> 24 != 0;
    }

    /** The chitin sprite or armor skin at a path in a tier's colours, with the tier's detail. */
    static Img tiered(String path, GearTier tier, int salt) {
        Img source = load(path);
        Img img = new Img(source.w, source.h);
        for (int y = 0; y < source.h; y++) {
            for (int x = 0; x < source.w; x++) {
                img.set(x, y, tierColor(source.get(x, y), tier));
            }
        }
        for (int y = 0; y < source.h; y++) {
            for (int x = 0; x < source.w; x++) {
                if (!solid(source, x, y)) {
                    continue;
                }
                int c = source.get(x, y) | 0xFF000000;
                int h = hash(x, y, salt);
                boolean inside = solid(source, x, y - 1) && solid(source, x, y + 1) && solid(source, x - 1, y) && solid(source, x + 1, y);
                switch (tier.detail) {
                    // Hardened: short hairline cracks across its plain plates.
                    case 'c' -> {
                        if (inside && (c == CH_BASE || c == CH_LIGHT) && h % 9 == 0) {
                            img.set(x, y, tier.ramp[1]);
                            if ((source.get(x + 1, y + 1) | 0xFF000000) == CH_BASE) {
                                img.set(x + 1, y + 1, lerp(tier.ramp[1], tier.ramp[2], 0.5));
                            }
                        }
                    }
                    // Infernal: embers glowing in the dark joints between plates.
                    case 'e' -> {
                        if (c == CH_DARK && h % 3 == 0) {
                            img.set(x, y, h % 2 == 0 ? rgb(255, 168, 48) : rgb(232, 100, 24));
                        }
                    }
                    // Void: pale stars, one here and there, in the plates.
                    case 's' -> {
                        if (inside && (c == CH_BASE || c == CH_DARK) && h % 13 == 0) {
                            img.set(x, y, h % 2 == 0 ? rgb(236, 220, 255) : tier.ramp[4]);
                        }
                    }
                    default -> { }
                }
            }
        }
        return img;
    }

    /** The worn armor of the three upper tiers (the chitin skins in their colours) and their icons, each tier its own shapes. */
    static void chitinTiers() {
        for (int t = 0; t < GEAR_TIERS.length; t++) {
            GearTier tier = GEAR_TIERS[t];
            for (String layer : new String[] {"humanoid", "humanoid_leggings", "humanoid_baby"}) {
                tiered("entity/equipment/" + layer + "/chitin", tier, t * 31 + 17).save("entity/equipment/" + layer + "/" + tier.name + "_chitin");
            }
            // The tools keep the chitin tools' shapes, in the tier's colours.
            String[] tools = {"sword", "pickaxe", "axe", "shovel", "hoe"};
            for (int i = 0; i < tools.length; i++) {
                tiered("item/chitin_" + tools[i], tier, t * 31 + 4 + i).save("item/" + tier.name + "_chitin_" + tools[i]);
            }
        }
        hardenedGear();
        infernalGear();
        voidGear();
        reinforcements();
    }

    /** Hardened: baked grey, heavy and square, pale studs; the helmet a flat-browed ant's head with a ridge and blunt jaws. */
    static void hardenedGear() {
        gear("hardened_chitin_helmet", GEAR_HARDENED,
                ".aaO........aaO.",
                "..aO........aO..",
                "..aO........aO..",
                "...aO......aO...",
                "...aO......aO...",
                "...5555444443...",
                "..5B5W452443B2..",
                "..5eE545233eE2..",
                "..4EE445233EE2..",
                "..4EE433322EE1..",
                "...4433322221...",
                "....B332221B....",
                "...544....322...",
                "...543....321...",
                "....432..221....",
                "................");
        gear("hardened_chitin_chestplate", GEAR_HARDENED,
                "................",
                ".5555......4443.",
                ".5W443....44332.",
                ".5B4433..4433B2.",
                ".44433355443322.",
                ".22114445332111.",
                "...4444533322...",
                "...3444533221...",
                "...1111111111...",
                "...B44453322B...",
                "...3444532221...",
                "...1111111111...",
                "....44453322....",
                "....33342211....",
                "................",
                "................");
        gear("hardened_chitin_leggings", GEAR_HARDENED,
                "................",
                "..555544444433..",
                "..5B54444333B2..",
                "..111111111111..",
                "...5544433322...",
                "...5544..4332...",
                "...1111..1111...",
                "..55543..44432..",
                "..5B432..43B21..",
                "..11111..11111..",
                "...5443..4332...",
                "...4432..3322...",
                "...4332..3221...",
                "..33221..22111..",
                "................",
                "................");
        gear("hardened_chitin_boots", GEAR_HARDENED,
                "................",
                "................",
                "..55544..55443..",
                "..5B443..44B32..",
                "..11111..11111..",
                "...5443..4432...",
                "...4432..3322...",
                "...1111..1111...",
                "...5443..4432...",
                "..55443..44332..",
                ".5WO432..443O22.",
                ".54O3221.332O211",
                ".1111111.1111111",
                "................",
                "................",
                "................");
    }

    /** Infernal: dark red with embers in the seams, horns and thorns; the helmet an ant's head with burning eyes and feeler tips. */
    static void infernalGear() {
        gear("infernal_chitin_helmet", GEAR_INFERNAL,
                "jhO..........hjO",
                "..aO........aO..",
                "..aO........aO..",
                "...aO......aO...",
                "...aO......aO...",
                "....aO....aO....",
                "....a555444a....",
                "...55W5544443...",
                ".55gG554443Gg22.",
                "..5YGG4433YGG2..",
                "..44Gg4332Gg21..",
                "...4443322221...",
                "..554......322..",
                "..54g......g32..",
                "...543g..g432...",
                "................");
        gear("infernal_chitin_chestplate", GEAR_INFERNAL,
                ".5............3.",
                ".5544......4432.",
                ".5W443....44332.",
                ".544433..443332.",
                ".444333Gg443322.",
                ".221144Gg332111.",
                "...4444Gg3322...",
                "...3444Gg3221...",
                "...1g11YG11g1...",
                "....444Gg322....",
                "....344Gg221....",
                "....1g1YG1g1....",
                ".....44Gg22.....",
                "......3Gg1......",
                "................",
                "................");
        gear("infernal_chitin_leggings", GEAR_INFERNAL,
                "................",
                "................",
                "...5W55444433...",
                "..555444333222..",
                "...1gG1111Gg1...",
                "..55544..43322..",
                "..5443....3322..",
                ".5.gG1....1Gg.3.",
                ".45544....44322.",
                "..4433....3321..",
                "...gG1....1Gg...",
                "...544....432...",
                "...433....321...",
                "...3.2....2.1...",
                "................",
                "................");
        gear("infernal_chitin_boots", GEAR_INFERNAL,
                "................",
                "................",
                "...5.4....4.3...",
                "...5W44..5443...",
                "...5443..4432...",
                "...gG11..11Gg...",
                "...5443..4432...",
                ".5.4432..3322.3.",
                ".5.gG11..11Gg.3.",
                ".455443..443322.",
                ".5W4432..443322.",
                ".4433221.3322211",
                "................",
                "................",
                "................",
                "................");
    }

    /** Void: violet and slim, teal cores and loose sparks, fins and slanted seams; the helmet a pointed ant's head with teal eyes. */
    static void voidGear() {
        gear("void_chitin_helmet", GEAR_VOID,
                "+..............+",
                ".aO..........aO.",
                "..aO........aO..",
                "..aO........aO..",
                "...aO..54..aO...",
                "....aO5W44aO....",
                "....a55W444a....",
                "...5YG5443YG3...",
                "..55GGg43GGg32..",
                "..444Gg33Gg221..",
                "...4433322221...",
                "...5........3...",
                "...54......32...",
                "....54....32....",
                ".....5G..G3.....",
                "................");
        gear("void_chitin_chestplate", GEAR_VOID,
                "5..............3",
                "54............32",
                ".5W44......4433.",
                ".544433..443332.",
                ".44433355443322.",
                ".22114445332111.",
                "...4444GY3322...",
                "...3444gG3221...",
                "...1111111111...",
                "....44453322....",
                "....34453221....",
                "....11111111....",
                ".....445322.....",
                "......3421......",
                "................",
                "................");
        gear("void_chitin_leggings", GEAR_VOID,
                "................",
                ".5............3.",
                ".545W5544443332.",
                "...5544GY3322...",
                "...1111111111...",
                "...5544..4432...",
                "...541....143...",
                "...413....313...",
                "...143....321...",
                "...541....132...",
                "...413....312...",
                "...142....221...",
                "...432....322...",
                "....32....21....",
                "................",
                "................");
        gear("void_chitin_boots", GEAR_VOID,
                "................",
                "................",
                "..5..........3..",
                "..55W44..54433..",
                "...5443..4432...",
                "...5g41..14g2...",
                "...4413..3132...",
                "...4143..3312...",
                "...1443..3321...",
                "..55443..44332..",
                "5W44432..4433222",
                "..433221.332221.",
                "................",
                "................",
                "................",
                "................");
    }

    /** The two Reinforcements: a plate of the tier's chitin with a rod tied across it by a glowing knot. */
    static void reinforcements() {
        gear("infernal_reinforcement", GEAR_INFERNAL,
                "................",
                "...54........Kj.",
                "....55554444Kjh.",
                "...5W554443Kjh..",
                "..55554443Kjh2..",
                "..55544OOOjh32..",
                "..5544OYYGO322..",
                "..5444OYGgO321..",
                "..4444OGggO221..",
                "...44KjOOO222...",
                "...4Kjh333221...",
                "...Kjh332221....",
                "..Kjh322211.....",
                ".Kjh..2211......",
                ".Kh....11.......",
                "................");
        gear("void_reinforcement", GEAR_VOID,
                "................",
                ".............Kj.",
                "....55554444Kjh.",
                "...5W554443Kjh..",
                "..55554443Kjh2..",
                ".+5554443Kjh32..",
                "..55444gGg3322*.",
                "..5444GYWYG321..",
                "..4444KgGg3W21..",
                "...44Kjh33222...",
                "...4Kjh3W3221...",
                "...Kjh332221....",
                "..Kjh32..21.....",
                ".Kjh.21...1.....",
                ".Kh.............",
                "................");
    }

    // --- Working Sites icons ---

    /** One site icon: 16x16 rows of palette letters ('.' clear). */
    record SiteIcon(String name, String[] rows, Map<Character, Integer> palette) {}

    static Map<Character, Integer> iconPalette(Object... kv) {
        Map<Character, Integer> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((Character) kv[i], (Integer) kv[i + 1]);
        }
        return m;
    }

    /** gui/sprites/lab/site_<kind>: the Formicarium screen's icon for each kind of site, showing the chamber, not what it makes. */
    static void siteIcons() {
        SiteIcon[] icons = {
            // Foraging Site: a cut leaf, carried home (leaf, midrib, a bite out of its edge).
            new SiteIcon("foraging_site", new String[] {
                "................",
                "...........ooo..",
                ".........oohlo..",
                "........ohllmo..",
                ".......ohlmmmo..",
                "......ohlmmrmo..",
                ".....ohlmmrmdo..",
                ".....olmmrmmdo..",
                "....olmmrmmdo...",
                "....olmrmmddo...",
                "...olmrmmddo....",
                "...omrmddoo.....",
                "...orddoo.......",
                "..oroo..........",
                ".oo.............",
                "................"},
                iconPalette('o', 0xFF1E3A14, 'h', 0xFFC8EE84, 'l', 0xFF8FCF4E, 'm', 0xFF5FA232, 'd', 0xFF3D7424, 'r', 0xFFB8D86A)),
            // Harvesting Site: a fungus garden: two pale caps on stalks over a mound of tended soil.
            new SiteIcon("harvesting_site", new String[] {
                "................",
                "................",
                "....oooo........",
                "...ohhlmo...ooo.",
                "..ohllmmmo.ohlmo",
                "..ommmmddo.ommdo",
                "...oosoo....oso.",
                ".....so.....os..",
                ".....so....oso..",
                "...ooosoooooso..",
                "..oEeeeeeeeeeEo.",
                ".oEeEeeEeeEeeEEo",
                ".oEEEEEEEEEEEEEo",
                "..oooooooooooo..",
                "................",
                "................"},
                iconPalette('o', 0xFF2A1E16, 'h', 0xFFF6EEDC, 'l', 0xFFE2D2B4, 'm', 0xFFC4AE8A, 'd', 0xFF9C8466, 's', 0xFFD8CCB4,
                        'e', 0xFF8A6240, 'E', 0xFF6A4630)),
            // Hunting Ground: an ant's open mandibles, toothed, ready to close.
            new SiteIcon("hunting_ground", new String[] {
                "................",
                "..oo........oo..",
                ".ohlo......olmo.",
                ".olmo......omdo.",
                "..olmo....omdo..",
                "..olmto..otmdo..",
                "...olmo..omdo...",
                "...olmto.tmdo...",
                "....olmooomdo...",
                "....ollmmmmdo...",
                "...ohllmmmmddo..",
                "...olmmmmmmmdo..",
                "....olmmmmmdo...",
                ".....oommddo....",
                ".......oooo.....",
                "................"},
                iconPalette('o', 0xFF241008, 'h', 0xFFE8A07A, 'l', 0xFFC0603A, 'm', 0xFF96402A, 'd', 0xFF6A2818, 't', 0xFFEDE2CC)),
            // Liquid Chamber: the mod's droplet shape in a neutral silver, so it names no fluid.
            new SiteIcon("liquid_chamber", DROPLET, iconPalette('o', 0xFF2E343C, 'h', 0xFFFFFFFF, 'l', 0xFFDCE3EA, 'm', 0xFFB4BEC9, 'd', 0xFF8792A0)),
            // Nest Chamber: a heap of eggs, the brood.
            new SiteIcon("nest_chamber", new String[] {
                "................",
                "................",
                "......ooo.......",
                ".....ohlmo......",
                ".....olmmo.ooo..",
                "..ooo.ommoohlmo.",
                ".ohlmoooo.olmmo.",
                ".olmmoohlmoommo.",
                ".olmmoolmmo.oo..",
                "..ommoolmmooo...",
                "...ooohommohlo..",
                "....ohlmooolmmo.",
                "....olmmo.olmmo.",
                ".....ommo..ooo..",
                "......oo........",
                "................"},
                iconPalette('o', 0xFF4A4034, 'h', 0xFFFFFFFA, 'l', 0xFFF2ECDC, 'm', 0xFFD8CCB2)),
            // Queen Chamber: a crown.
            new SiteIcon("queen_chamber", new String[] {
                "................",
                "................",
                "................",
                ".o.....o.....o..",
                "oho...oho...oho.",
                ".olo..olo..olo..",
                ".olmo.olo.omlo..",
                ".ollmoolmomllo..",
                ".olllmmrmmllmo..",
                ".olmlllmllmlmo..",
                ".olrmlmrmlmrdo..",
                ".odddddddddddo..",
                ".olllllllllldo..",
                ".odddddddddddo..",
                "..ooooooooooo...",
                "................"},
                iconPalette('o', 0xFF3A2606, 'h', 0xFFFFF4B0, 'l', 0xFFF2C840, 'm', 0xFFD69E22, 'd', 0xFFA87418, 'r', 0xFFD8364A)),
            // Storage: a crate with iron bands.
            new SiteIcon("storage", new String[] {
                "................",
                "................",
                "..oooooooooooo..",
                "..ohhhhhhhhhlo..",
                "..ogggggggggdo..",
                "..ohlllollllmo..",
                "..ollllollllmo..",
                "..ogggggggggdo..",
                "..ohlllollllmo..",
                "..ollllollllmo..",
                "..ollllollllmo..",
                "..ogggggggggdo..",
                "..ommmmommmmdo..",
                "..oooooooooooo..",
                "................",
                "................"},
                iconPalette('o', 0xFF2A1A0E, 'h', 0xFFD8A866, 'l', 0xFFB88A4E, 'm', 0xFF8E6436, 'd', 0xFF6A4628, 'g', 0xFF8A8E96)),
            // Nether Foraging Site: a little portal of dark stone, its pane purple.
            new SiteIcon("nether_foraging_site", new String[] {
                "................",
                "....oooooooo....",
                "...ossssssssd...",
                "...osppqpppsd...",
                "...ospqppqpsd...",
                "...osppqqppsd...",
                "...osqppqppsd...",
                "...ospqppppsd...",
                "...osppqpqpsd...",
                "...ospqppqpsd...",
                "...osqppqppsd...",
                "...osppqpppsd...",
                "..ossssssssssd..",
                "..odddddddddddo.",
                "...oooooooooooo.",
                "................"},
                iconPalette('o', 0xFF0C0814, 's', 0xFF3A2E52, 'd', 0xFF1E1830, 'p', 0xFF8A3ADA, 'q', 0xFFC88AF6)),
            // End Foraging Site: a little gate of end stone, its pane the dark of the void with a star.
            new SiteIcon("end_foraging_site", new String[] {
                "................",
                "....oooooooo....",
                "...ossssssssd...",
                "...oseeeeeeesd..",
                "...osevveeeesd..",
                "...oseeeeeeesd..",
                "...oseeeeveesd..",
                "...oseeeeeeesd..",
                "...osevveeeesd..",
                "...oseeeeeeesd..",
                "...oseeeevvesd..",
                "...oseeeeeeesd..",
                "..ossssssssssd..",
                "..odddddddddddo.",
                "...oooooooooooo.",
                "................"},
                iconPalette('o', 0xFF2A2A1A, 's', 0xFFE6E2A6, 'd', 0xFFB4B07A, 'e', 0xFF0E1E1C, 'v', 0xFF6FE0C8)),
            // Colony Connector: a scent trail between two marks, the way another colony follows.
            new SiteIcon("colony_connector", new String[] {
                "................",
                "..ooo...........",
                ".ohlmo..........",
                ".olmmo..........",
                ".ommdo..........",
                "..ooo.t.........",
                ".......t........",
                "........t.t.....",
                "...........t....",
                "............t...",
                "...........ooo..",
                "..........ohlmo.",
                "..........olmmo.",
                "..........ommdo.",
                "...........ooo..",
                "................"},
                iconPalette('o', 0xFF141A10, 'h', 0xFFE6FFB0, 'l', 0xFFB4E05C, 'm', 0xFF84B83A, 'd', 0xFF5A8A26, 't', 0xFFB4E05C)),
        };
        for (SiteIcon icon : icons) {
            Img img = new Img(16, 16);
            for (int y = 0; y < 16; y++) {
                String row = icon.rows()[y];
                if (row.length() != 16) {
                    throw new IllegalStateException(icon.name() + " row " + y + " is " + row.length() + " wide");
                }
                for (int x = 0; x < 16; x++) {
                    char c = row.charAt(x);
                    if (c != '.') {
                        img.set(x, y, icon.palette().get(c));
                    }
                }
            }
            img.save("gui/sprites/lab/site_" + icon.name());
        }
    }

    // --- Liquid Ants, droplets and the Droplet Centrifuge ---

    /**
     * One fluid's droplet: its colour and its finish (clear, glass, gas, thick, oil, tar, slime or molten). The same rows are in
     * tools/DataGen.java (LIQUIDS) and the mod's code (LiquidKinds and compat/liquid).
     */
    record LiquidArt(String id, int color, String style) {}

    static final LiquidArt[] LIQUIDS = {
            // vanilla water_still is tinted 3F76E4; lava_still averages D8681A with C73405 shades and FAEB72 lights.
            new LiquidArt("water", 0x3F76E4, "clear"), new LiquidArt("lava", 0xE05A16, "molten"),
            // Milk (the Cow Ant's): a warm cream, thick, where latex is a cold white with bubbles.
            new LiquidArt("milk", 0xF4EEDD, "thick"),
            // MachinaOpus: crude oil tint 1E1A16 (lifted), liquid blaze FFA020 over the glowing molten texture.
            new LiquidArt("crude_oil", 0x24201C, "oil"), new LiquidArt("liquid_blaze", 0xFFA020, "molten"),
            // Mekanism: brine tint FEEF9C; heavy water is vanilla water tinted 0D1455 (a deep navy, lifted).
            new LiquidArt("brine", 0xFEEF9C, "clear"), new LiquidArt("heavy_water", 0x1C2A78, "clear"),
            // Create: honey E7A026, chocolate 9D483B, builder's tea CE7559.
            new LiquidArt("honey", 0xE7A026, "thick"), new LiquidArt("chocolate", 0x9D483B, "thick"), new LiquidArt("tea", 0xCE7559, "clear"),
            // Industrial Foregoing: pink slime CF9DCD, latex E3E3E3 (milky, opaque).
            new LiquidArt("pink_slime", 0xCF9DCD, "slime"), new LiquidArt("latex", 0xE3E3E3, "slime"),
            // Ender IO: nutrient distillation 535C00 (lifted); hootch is white and see-through: clear, cool, nearly colourless.
            new LiquidArt("nutrient_distillation", 0x5A6406, "thick"), new LiquidArt("hootch", 0xD4DEE2, "glass"),
            // Thermal: resin 9A6600 (dark amber), sap C04400 (deep red-brown, no glow).
            new LiquidArt("resin", 0x9E6806, "thick"), new LiquidArt("sap", 0xA03A08, "thick"),
            // Immersive Engineering: creosote 361300 (lifted), plant oil 918F4A.
            new LiquidArt("creosote", 0x3E1A04, "thick"), new LiquidArt("plant_oil", 0x918F4A, "thick"),
            // Liquid experience is 8CFE16 in every mod that has one: bubbly, to keep it apart from the acids.
            new LiquidArt("experience", 0x8CFE16, "slime"),
            // Ender IO's Vat fluids: fire water 8A490F (lifted, burning), liquid sunshine D1C357 (glowing), dew of the void 129238,
            // cloud seed 248589.
            new LiquidArt("fire_water", 0x9A4F10, "molten"), new LiquidArt("liquid_sunshine", 0xE6D64A, "molten"),
            new LiquidArt("dew_of_the_void", 0x129238, "clear"), new LiquidArt("cloud_seed", 0x248589, "clear"),
            // EvilCraft blood 8D0A0A; Allthemodium soul lava 5B80B2 (a blue lava).
            new LiquidArt("blood", 0x8D0A0A, "thick"), new LiquidArt("soul_lava", 0x5B80B2, "molten"),
            // Integrated Dynamics: menril resin 7ECDE1; liquid chorus is CE9ECE, pink slime's colour to a shade, so it is
            // turned toward the chorus fruit's violet.
            new LiquidArt("menril_resin", 0x7ECDE1, "thick"), new LiquidArt("liquid_chorus", 0xB58CD6, "thick"),
            // Theurgy's liquid sal ammoniac is water tinted FF00FF; Forcecraft's liquid force A99E00; Ars Magica's etherium B7DAFF.
            new LiquidArt("sal_ammoniac_solution", 0xD020D0, "clear"), new LiquidArt("liquid_force", 0xA99E00, "thick"),
            new LiquidArt("liquid_etherium", 0xB7DAFF, "clear"),
            // The Undergarden's virulent mix 300737 (lifted).
            new LiquidArt("virulent_mix", 0x5A1466, "thick"),
            // Just Dire Things: polymorphic fluid is water tinted FF0000 (a little off pure here).
            new LiquidArt("polymorphic_fluid", 0xE02020, "clear"),
            // Sulfuric acid in Oritech's green (its pale texture tinted 65FF4C); other mods colour theirs olive or orange.
            new LiquidArt("sulfuric_acid", 0x4ACE40, "clear"),
            // Actually Additions canola oil F4CF2F; Oritech biofuel 2E4011 (lifted and greener); Mekanism bioethanol CEEB3D.
            new LiquidArt("canola_oil", 0xF4CF2F, "thick"), new LiquidArt("biofuel", 0x2E6A2A, "clear"), new LiquidArt("bioethanol", 0xCEEB3D, "clear"),
            // Eternal Starlight ether DFFFF2 and Astral Sorcery liquid starlight DDE1EE are both near white: each is turned a
            // little toward its own hue, and starlight glows.
            new LiquidArt("ether", 0xBFF5E1, "clear"), new LiquidArt("liquid_starlight", 0xC8D2F0, "molten"),
            // Oritech's refinery: heavy oil 160A04 (a warm tar where crude oil is cold black), diesel 899732 (greener, away from
            // plant oil), light naphtha A14A19 in the fluid but a pale straw liquid by its tint F1ECBD, turbofuel 20303C (lifted).
            new LiquidArt("heavy_oil", 0x4A3A26, "tar"), new LiquidArt("diesel", 0x8FA02A, "clear"), new LiquidArt("naphtha", 0xD4C070, "glass"),
            new LiquidArt("turbofuel", 0x34566C, "thick"),
            // Stellaris: fuel 9A8B54 (browner: it sat on plant oil), hydrogen 2EC0DE and oxygen 95D5E3, both gases.
            new LiquidArt("fuel", 0xA8862E, "thick"), new LiquidArt("hydrogen", 0x22B8E8, "gas"), new LiquidArt("oxygen", 0xB8ECF8, "gas"),
            // Ender IO rocket fuel 707044 (greyer, away from nutrient distillation and plant oil).
            new LiquidArt("rocket_fuel", 0x6E6E58, "clear"),
            // Just Dire Things: its fuels burn (tints 8B0000, 40C7C7, 1B2027), so they glow where blood, cloud seed and crude oil
            // of the same colours do not. Time Fluid 00FF00 glows a pale mint, away from the acids; Portal Fluid 00DD00 is turned to emerald and bubbles.
            new LiquidArt("blaze_ember_fuel", 0xB83210, "molten"), new LiquidArt("voidflame_fuel", 0x38C4C0, "molten"),
            new LiquidArt("eclipse_ember_fuel", 0x2C2226, "molten"), new LiquidArt("time_fluid", 0x5CFF9A, "molten"),
            new LiquidArt("portal_fluid", 0x00B48C, "slime"),
    };

    /** The droplet of the Liquid Chamber's site icon: o outline, h highlight, l light, m body, d shade. Lit from the top left. */
    static final String[] DROPLET = {
            "................",
            ".......oo.......",
            "......olho......",
            "......ollo......",
            ".....olllmo.....",
            ".....ohlmmo.....",
            "....ohhlmmmo....",
            "....ohllmmmo....",
            "...olhllmmmdo...",
            "...olllmmmmdo...",
            "...ollmmmmddo...",
            "...olmmmmmddo...",
            "...ommmmmdddo...",
            "....ommmddddo...",
            ".....odddddo....",
            "......ooooo.....",
    };

    /**
     * The one droplet shape every fluid's item shares: e lit outline, o outline, W glint, h highlight, l light,
     * n between light and body, m body, d shade, D deep shade, r the far rim. Lit from the top left.
     */
    static final String[] DROPLET_ITEM = {
            "................",
            ".......ee.......",
            "......ehlo......",
            "......ehno......",
            ".....ehlnmo.....",
            ".....eWhnmo.....",
            "....ehWlnmmo....",
            "....ehhlnmmo....",
            "...ehhllnmmdo...",
            "...ehllnnmmdo...",
            "...ellnnmmddo...",
            "...elnnmmmdro...",
            "...ennmmmddro...",
            "....omdddrro....",
            ".....oDDDDo.....",
            "......oooo......",
    };

    /** A colour moved in brightness and saturation (factors) and turned in hue (degrees): shades run cooler, lights warmer. */
    static int tone(int rgb, double brightness, double saturation, double hueShift) {
        float[] hsb = Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
        float h = (float) ((hsb[0] + hueShift / 360.0 + 1) % 1.0);
        float s = (float) Math.clamp(hsb[1] * saturation, 0, 1);
        float b = (float) Math.clamp(hsb[2] * brightness, 0, 1);
        return 0xFF000000 | (Color.HSBtoRGB(h, s, b) & 0xFFFFFF);
    }

    static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** item/<id>_droplet for every fluid: the shared shape in the fluid's own ramp, finished in its style. */
    static void droplets() {
        for (LiquidArt art : LIQUIDS) {
            int base = hex(art.color());
            float value = Color.RGBtoHSB((base >> 16) & 0xFF, (base >> 8) & 0xFF, base & 0xFF, null)[2];
            boolean dark = value < 0.35;
            boolean molten = art.style().equals("molten");
            // The ramp: lights lean warm and pale, shades lean cool and deep. Very dark fluids get lights they can show.
            boolean oil = art.style().equals("oil");
            // Tar is a brown-black oil: where crude oil shines cold and blue, it shines warm.
            boolean tar = art.style().equals("tar");
            // Molten ramps come from the fluid's own hue, so lava stays red-orange and liquid blaze stays gold.
            // A blue or green fire (soul lava) burns pale cyan at its core, not yellow.
            float hue = Color.RGBtoHSB((base >> 16) & 0xFF, (base >> 8) & 0xFF, base & 0xFF, null)[0];
            boolean cool = molten && hue > 0.4 && hue < 0.75;
            int highlight = molten ? mix(base, hex(cool ? 0xE8FBFF : 0xFFFBE0), 0.78) : oil ? hex(0x9AA8C8) : tar ? hex(0xE0B070)
                    : mix(base, hex(0xFFFFFF), dark ? 0.62 : 0.78);
            int light = molten ? mix(base, hex(cool ? 0x9AE8FF : 0xFFF07A), 0.48) : oil ? hex(0x4A4E62) : tar ? hex(0x8A6A3E)
                    : dark ? tone(mix(base, hex(0xFFFFFF), 0.24), 1.05, 1.1, 8) : tone(mix(base, hex(0xFFFFFF), 0.32), 1, 0.9, 6);
            int body = base;
            int shadeTone = molten ? tone(base, 0.74, 1.12, -12) : tone(base, dark ? 0.62 : 0.74, 1.12, -8);
            int outlineTone = molten ? tone(base, 0.4, 1.2, -16) : oil ? hex(0x0C0A0A) : tar ? hex(0x1A100A) : tone(base, dark ? 0.36 : 0.42, 1.15, -12);
            int deep = tone(shadeTone, 0.8, 1.06, -4);
            // The lit side's outline a touch lighter than the far side's, so the drop sits in the light.
            int litOutline = mix(outlineTone, body, 0.3);
            String style = art.style();
            boolean see = style.equals("clear") || style.equals("glass") || style.equals("gas");
            // A liquid light passes through throws it out again low on its far side; a thick or burning one is dark there.
            int glint = see || style.equals("slime") ? hex(0xFFFFFF) : mix(highlight, hex(0xFFFFFF), molten ? 0 : 0.35);
            int rim = see ? mix(light, highlight, 0.45) : style.equals("slime") ? light : oil ? hex(0x3C3450) : tar ? hex(0x7A4A22) : shadeTone;
            Img img = item();
            paint(img, 0, 0, DROPLET_ITEM, 'e', litOutline, 'o', outlineTone, 'W', glint, 'h', highlight, 'l', light, 'n', mix(light, body, 0.55),
                    'm', body, 'd', shadeTone, 'D', deep, 'r', rim);
            switch (style) {
                case "clear", "glass", "gas" -> {
                    // The light let through gathers into a crescent.
                    img.set(10, 12, light);
                    img.set(8, 13, mix(shadeTone, light, 0.5));
                    if (style.equals("gas")) {
                        // A gas kept as a drop: bubbles rising through it, one at the top about to leave.
                        img.set(8, 10, highlight);
                        img.set(7, 12, highlight);
                        img.set(9, 8, highlight);
                        img.set(8, 5, mix(light, highlight, 0.5));
                    }
                    if (!style.equals("clear")) {
                        // A colourless liquid (hootch) or a gas: the body and its shade are see-through, the rim and gloss stay solid.
                        for (int y = 0; y < 16; y++) {
                            for (int x = 0; x < 16; x++) {
                                int c = img.get(x, y);
                                int rgb = c & 0xFFFFFF;
                                if ((c >>> 24) != 0 && (rgb == (body & 0xFFFFFF) || rgb == (shadeTone & 0xFFFFFF) || rgb == (deep & 0xFFFFFF))) {
                                    img.set(x, y, (rgb == (body & 0xFFFFFF) ? 0x70 : 0xA0) << 24 | rgb);
                                }
                            }
                        }
                    }
                }
                case "oil", "tar" -> {
                    // A sheen on black: a gloss down the lit side and a glint low on the far side. Cold on oil
                    // (blue-grey, violet), warm on tar (amber, rust), which also drags a thick foot.
                    img.set(5, 6, light);
                    img.set(6, 6, highlight);
                    img.set(4, 9, highlight);
                    img.set(4, 10, light);
                    img.set(5, 9, light);
                    img.set(10, 12, tar ? hex(0x5A3418) : hex(0x2E2A3E));
                    if (tar) {
                        img.set(5, 12, hex(0x8A6A3E));
                        img.set(6, 13, hex(0x5A3418));
                    } else {
                        img.set(9, 10, hex(0x2E2A3E));
                    }
                }
                case "thick" -> {
                    // A long soft gloss down the lit side, and a heavy underside with no light in it.
                    img.set(4, 9, highlight);
                    img.set(4, 10, highlight);
                    img.set(5, 9, light);
                    img.set(4, 12, light);
                    img.set(9, 13, deep);
                    img.set(10, 13, deep);
                    img.set(11, 12, deep);
                }
                case "slime" -> {
                    // Bubbles held in it: each a bright top and a shadow under it.
                    img.set(7, 9, hex(0xFFFFFF));
                    img.set(8, 9, highlight);
                    img.set(7, 10, highlight);
                    img.set(9, 10, shadeTone);
                    img.set(8, 11, shadeTone);
                    img.set(6, 12, highlight);
                    img.set(7, 13, deep);
                    img.set(9, 6, light);
                }
                default -> {
                    // Molten: a bright core low in the drop, the skin cooling to a dark crust on the far side.
                    img.set(6, 9, light);
                    img.set(7, 9, light);
                    img.set(5, 10, light);
                    img.set(6, 10, highlight);
                    img.set(7, 10, highlight);
                    img.set(8, 10, light);
                    img.set(6, 11, highlight);
                    img.set(7, 11, mix(highlight, hex(cool ? 0xFFFFFF : 0xFFFFF0), 0.5));
                    img.set(8, 11, light);
                    img.set(7, 12, light);
                    img.set(9, 6, shadeTone);
                    img.set(10, 8, deep);
                    img.set(11, 10, outlineTone);
                    img.set(10, 13, outlineTone);
                }
            }
            img.save("item/" + art.id() + "_droplet");
        }
    }

    /** The same numbers as AntModel.cropWidth, cropHeight and cropLength. */
    static double[] cropSize(String caste) {
        Shape s = shape(caste);
        boolean queen = caste.equals("queen");
        return new double[] {s.gasterW() * (queen ? 1.2 : 1.5), s.gasterH() * (queen ? 1.2 : 1.5), s.gasterL() * (queen ? 1.1 : 1.25)};
    }

    /** The crop's chamfer (AntModel.CROP_CHAMFER). */
    static final double CROP_CHAMFER = 1.5;

    /**
     * entity/ant/crop_<caste> (the liquid) and crop_skin_<caste> (the skin round it): a Liquid Ant's crop, tinted in game.
     * Laid out for the four boxes of AntModel.cropBoxes, each in its own quarter of the texture.
     */
    static void cropSkins() {
        double c = CROP_CHAMFER;
        for (String caste : new String[] {"worker", "soldier", "queen"}) {
            double[] size = cropSize(caste);
            double w = size[0], h = size[1], l = size[2];
            // The four boxes (as AntModel.cropBoxes), and how far below the crop's top each one starts.
            Box[] boxes = {new Box("crop", 0, 0, w, h - 2 * c, l - 2 * c), new Box("crop", 64, 0, w - 2 * c, h, l - 2 * c),
                    new Box("crop", 0, 32, w - 2 * c, h - 2 * c, l), new Box("crop", 64, 32, w - c, h - c, l - c)};
            double[] drop = {c, 0, c, c / 2};
            Img liquid = new Img(128, 64);
            Img skin = new Img(128, 64);
            Random random = new Random(caste.hashCode() * 31L + 5);
            for (int b = 0; b < boxes.length; b++) {
                int[][] faces = faces(boxes[b]);
                for (int f = 0; f < 6; f++) {
                    int[] r = faces[f];
                    for (int y = r[1]; y < r[3]; y++) {
                        for (int x = r[0]; x < r[2]; x++) {
                            // How far down the whole crop: 0 at its top, 1 at its bottom.
                            double down = f == 0 ? drop[b] / h : f == 1 ? 1 - drop[b] / h : (drop[b] + (y - r[1]) + 0.5) / h;
                            down = Math.clamp(down, 0, 1);
                            int v = (int) Math.round(252 - 96 * Math.pow(down, 1.3)) + random.nextInt(5) - 2;
                            liquid.set(x, y, gray(Math.clamp(v, 0, 255)));
                            boolean edge = x == r[0] || x == r[2] - 1 || y == r[1] || y == r[3] - 1;
                            skin.set(x, y, argb(edge ? 104 : 58, 255, 255, 255));
                        }
                    }
                    int width = r[2] - r[0];
                    int height = r[3] - r[1];
                    if (f >= 2 && b != 2 && height >= 4) {
                        // The gloss on the liquid: a short bright run high on each side, off centre.
                        int gx = r[0] + Math.max(1, width / 5);
                        for (int x = gx; x < gx + Math.max(2, width / 3); x++) {
                            liquid.set(x, r[1] + 1, gray(255));
                        }
                        liquid.set(gx, r[1] + 2, gray(255));
                        // Bubbles.
                        for (int i = 0; i < 2; i++) {
                            int bx = r[0] + 1 + random.nextInt(Math.max(1, width - 2));
                            int by = r[1] + 2 + random.nextInt(Math.max(1, height - 3));
                            liquid.set(bx, by, gray(Math.min(255, (liquid.get(bx, by) & 0xFF) + 28)));
                        }
                    }
                    if (f == 0 && b == 1) {
                        // The skin's gloss, where the light falls on top of the crop.
                        int gx = r[0] + Math.max(1, width / 4);
                        int gy = r[1] + Math.max(1, height / 4);
                        skin.fill(gx, gy, gx + 2, gy + Math.max(3, height / 3), argb(214, 255, 255, 255));
                        skin.set(gx + 2, gy, argb(170, 255, 255, 255));
                    }
                }
            }
            liquid.save("entity/ant/crop_" + caste);
            skin.save("entity/ant/crop_skin_" + caste);
        }
    }

    /** The Liquid Ants' rows of entity/ant_side.png: rows 10 to 12 the full crop per caste, rows 13 to 15 the gaster's plates. */
    static void sideCrops(Img img) {
        String[] castes = {"worker", "soldier", "queen"};
        for (int c = 0; c < 3; c++) {
            boolean queen = castes[c].equals("queen");
            // The rear end stops a pixel short of the cell's edge (checkSideCells); the front stays where it was.
            double cx = queen ? 6.15 : 5.85;
            double cy = queen ? 6.1 : 6.3;
            double rx = queen ? 5.55 : 5.05;
            double ry = queen ? 4.7 : 4.4;
            for (int frame = 0; frame < 4; frame++) {
                int ox = frame * SIDE_CELL_W;
                int row = (10 + c) * SIDE_CELL_H;
                int plates = (13 + c) * SIDE_CELL_H;
                ellipse(img, ox + cx, row + cy, rx, ry, gray(236));
                for (int y = 0; y < SIDE_CELL_H; y++) {
                    for (int x = 0; x < SIDE_CELL_W; x++) {
                        if (img.get(ox + x, row + y) == 0) {
                            continue;
                        }
                        boolean edge = img.get(ox + x - 1, row + y) == 0 || img.get(ox + x + 1, row + y) == 0 || y == 0
                                || img.get(ox + x, row + y - 1) == 0 || img.get(ox + x, row + y + 1) == 0;
                        int v = edge ? 150 : y > cy + ry * 0.35 ? 196 : 236;
                        img.set(ox + x, row + y, gray(v));
                    }
                }
                // The gloss, up on the side the light comes from.
                int gx = (int) Math.round(cx - rx * 0.45);
                int gy = (int) Math.round(cy - ry * 0.5);
                img.set(ox + gx, row + gy, gray(255));
                img.set(ox + gx + 1, row + gy, gray(255));
                img.set(ox + gx, row + gy + 1, gray(250));
                // The plates: short dark bars riding the top of the bag.
                for (int k = 0; k < 4; k++) {
                    int px = (int) Math.round(cx - rx * 0.62 + k * rx * 0.42);
                    for (int dx = 0; dx < 2; dx++) {
                        for (int y = 0; y < SIDE_CELL_H; y++) {
                            if (img.get(ox + px + dx, row + y) != 0) {
                                img.set(ox + px + dx, plates + y, gray(214));
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    /** The Liquid Chamber: its floor of damp clay, the wax pots on its rack and the pale pool in its bowl. */
    static void liquidChamber() {
        int[] clay = ramp(0x51473E, 0x65594D, 0x7A6D5F, 0x8F8171, 0xA39584);
        Img top = new Img(16, 16);
        render(top, clusters(801, clay.length - 1, 0.25, 0.05), clay);
        for (int[] ring : new int[][] {{4, 4}, {11, 6}, {6, 12}}) {
            top.set(ring[0], ring[1], clay[0]);
            top.set(ring[0] + 1, ring[1], clay[1]);
            top.set(ring[0], ring[1] + 1, clay[1]);
            top.set(ring[0] + 1, ring[1] + 1, clay[4]);
        }
        top.save("block/liquid_chamber_top");

        int[] wax = ramp(0x7A4A12, 0xA2661A, 0xC8882A, 0xE6B052, 0xF8DC98);
        // Wax: soft blotches of the amber ramp (no grain or bands: it is not wood), with a few glints.
        Img gourd = new Img(16, 16);
        render(gourd, clusters(803, wax.length - 2, 0.3, 0.1), wax);
        for (int[] glint : new int[][] {{5, 5}, {8, 5}, {11, 6}, {6, 8}, {2, 12}, {13, 2}}) {
            gourd.set(glint[0], glint[1], wax[4]);
        }
        gourd.save("block/liquid_chamber_gourd");

        liquidPool();
    }

    /**
     * The Droplet Centrifuge, built on {@link #labBody}. Each side texture is the block's whole side: the lid's edge
     * (rows 0-1), the glass section (rows 2-7) and the casing (rows 8-15).
     */
    static void centrifuge() {
        for (int variant = 0; variant < 3; variant++) {
            boolean front = variant > 0;
            boolean on = variant == 2;
            Img img = labBody(91 + variant);
            if (front) {
                // The panel: a dark display with the tank as a teal bar and two speed marks, the status light under it.
                img.fill(3, 9, 13, 12, GRAPHITE[0]);
                frame(img, 3, 9, 13, 12, GRAPHITE[2]);
                for (int x = 4; x < 9; x++) {
                    img.set(x, 10, on ? TEAL[x < 7 ? 4 : 3] : TEAL[1]);
                }
                img.set(10, 10, on ? HELIX_A : shade(HELIX_A, 0.55));
                img.set(11, 10, on ? HELIX_B : shade(HELIX_B, 0.55));
                img.set(7, 12, on ? 0xFF6CDA4E : GRAPHITE[2]);
                img.set(8, 12, on ? 0xFF6CDA4E : GRAPHITE[2]);
            } else {
                // The sides, as on the lab: a centred glass tube of teal liquid (lying down here), a graphite cap either end.
                for (int x = 5; x < 11; x++) {
                    img.set(x, 10, x == 5 || x == 10 ? GRAPHITE[2] : TEAL[x == 7 || x == 8 ? 3 : 2]);
                    img.set(x, 11, x == 5 || x == 10 ? GRAPHITE[2] : TEAL[x == 7 || x == 8 ? 2 : 1]);
                }
            }
            img.save("block/centrifuge_" + (front ? "front" + (on ? "_working" : "") : "side"));
        }
        // The top: the lab's enamel lid, with a steel hub cap in a graphite frame over the rotor's shaft.
        Img top = new Img(16, 16);
        brushed(top, 0, 0, 16, 16, ENAMEL, 4.0, 3.0, 0.35, 97);
        frame(top, 0, 0, 16, 16, ENAMEL[1]);
        frame(top, 4, 4, 12, 12, GRAPHITE[2]);
        top.fill(5, 5, 11, 11, STEEL[3]);
        top.fill(6, 6, 10, 10, STEEL[5]);
        top.fill(7, 7, 9, 9, STEEL[6]);
        top.save("block/centrifuge_top");
        // The deck under the rotor: brushed steel, the bearing ring, the shaft's seat.
        Img deck = new Img(16, 16);
        brushed(deck, 0, 0, 16, 16, STEEL, 3.4, 2.4, 0.5, 98);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double r = Math.hypot(x - 7.5, y - 7.5);
                if (r > 5.2 && r < 6.2) {
                    deck.set(x, y, STEEL[0]);
                } else if (r < 1.6) {
                    deck.set(x, y, GRAPHITE[0]);
                }
            }
        }
        deck.save("block/centrifuge_deck");
        // The glass: clear but for two glints, a light upper edge and a darker lower one (cutout: no half-clear pixels).
        Img glass = new Img(16, 16);
        for (int x = 2; x < 14; x++) {
            glass.set(x, 2, hex(0xD6ECF2));
            glass.set(x, 7, hex(0x6F8E9B));
        }
        for (int[] glint : new int[][] {{3, 3}, {4, 3}, {3, 4}, {12, 6}, {11, 6}, {12, 5}}) {
            glass.set(glint[0], glint[1], hex(0xEAF8FC));
        }
        glass.save("block/centrifuge_glass");
    }

    static void liquids() {
        droplets();
        siteIcons();
        cropSkins();
        liquidChamber();
        centrifuge();
    }

    // --- The nest behind the glass ---
    //
    // Every colony block is a slab of nest material behind glass: per climate, a face and a darker floor for what is carved.

    /**
     * The slab's face by soil: temperate, cold, hot, underground, nether, end, then badlands red, pale garden, deep dark.
     * The red one's last tone is its band of pale clay, the dark one's a cold glint.
     */
    static final int[][] NEST_FACE = {
            ramp(0x644329, 0x765233, 0x8A6240, 0x9B724D, 0xAC825A),
            ramp(0x584E45, 0x696055, 0x7C7065, 0x8D8176, 0xB4BDC6),
            ramp(0xB09058, 0xC2A368, 0xD6BA7A, 0xE2C98A, 0xECD79C),
            ramp(0x4F4C47, 0x615E58, 0x74716B, 0x86837D, 0x97948E),
            ramp(0x461A18, 0x5A2422, 0x6E2E2A, 0x80383A, 0x91453F),
            ramp(0xA9AE7C, 0xBDC289, 0xD3D69A, 0xE2E4AA, 0xEEEFC0),
            ramp(0x743619, 0x904721, 0xA6582A, 0xB96A35, 0xCB8B53),
            ramp(0x767A70, 0x888C81, 0x9CA094, 0xAFB3A7, 0xC8CCC2),
            ramp(0x24222A, 0x302E38, 0x3D3B46, 0x4B4955, 0x3F8A92)};
    /** The floor of what is carved, by soil: the same earth, deeper and in shadow (about half as bright as the face). */
    static final int[][] NEST_FLOOR = {
            ramp(0x2C1D13, 0x362419, 0x402B1F),
            ramp(0x25201B, 0x2E2722, 0x372F29),
            ramp(0x514027, 0x5D4A2E, 0x695536),
            ramp(0x201F1E, 0x282725, 0x31302D),
            ramp(0x1D0A09, 0x260E0D, 0x301312),
            ramp(0x4E4B36, 0x5A573F, 0x666347),
            ramp(0x34180C, 0x3F1E10, 0x4A2414),
            ramp(0x353731, 0x3F413A, 0x494B44),
            ramp(0x100F14, 0x17161C, 0x1F1D25)};
    /** Where each soil's face strip starts in nest.png, px (its floor strip lies right of it): NestRenderer.slabOrigin reads the same places. */
    static final int[][] NEST_ORIGIN = {{0, 0}, {0, 16}, {0, 32}, {0, 48}, {0, 64}, {0, 80}, {0, 96}, {0, 112}, {32, 64}};
    /** The clay bands of the badlands slab, a tone a row from the top. */
    static final int[] RED_BANDS = {2, 2, 3, 3, 2, 1, 2, 4, 3, 2, 2, 3, 3, 1, 1, 2};

    /** The tone map of a climate's slab face (tones 0 to 4 of its ramp). */
    static int[][] nestFace(int climate) {
        int[][] t = clusters(700 + climate * 13, 4, 0.3, 0);
        Random random = new Random(900 + climate);
        switch (climate) {
            case 0 -> pellets(t, 4, 731, 4);
            case 1 -> {
                // Frost: a bright crystal with a paler one beside it.
                for (int i = 0; i < 6; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    t[y][x] = 4;
                    tone(t, x + 1, y, 1, 3);
                }
            }
            case 2 -> {
                // Strata: a thin darker seam every few rows, wavering a pixel, lit just under it.
                double[][] wave = valueNoise(741, 8);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        int band = Math.floorMod(y + (int) Math.round(wave[0][x] * 2), 5);
                        if (band == 0) {
                            t[y][x] = Math.max(0, t[y][x] - 1);
                        } else if (band == 1) {
                            t[y][x] = Math.min(4, t[y][x] + 1);
                        }
                    }
                }
            }
            case 3 -> {
                // Cracks: short dark runs stepping down to the right.
                for (int i = 0; i < 4; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    for (int k = 0; k < 3 + random.nextInt(2); k++) {
                        t[Math.floorMod(y + k / 2, 16)][Math.floorMod(x + k, 16)] = 0;
                    }
                }
            }
            case 6 -> {
                // Badlands: broad bands of clay, each its own tone, their edges wavering a pixel; one band pale, one dark.
                double[][] wave = valueNoise(771, 8);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        int band = RED_BANDS[Math.floorMod(y + (int) Math.round(wave[0][x] * 2), 16)];
                        t[y][x] = Math.clamp(band + (t[y][x] == 3 ? 1 : t[y][x] == 0 ? -1 : 0), 0, band == 4 ? 4 : 3);
                    }
                }
            }
            case 7 -> {
                // Washed out: pale runs trickling down the face, a darker drop where each ends.
                for (int i = 0; i < 6; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    int length = 2 + random.nextInt(3);
                    for (int k = 0; k < length; k++) {
                        t[(y + k) % 16][x] = k == 0 ? 4 : 3;
                    }
                    t[(y + length) % 16][x] = 0;
                }
            }
            case 8 -> {
                // Basalt: joints running straight down, lit along one side, and a few cold glints (sculk, soul fire).
                for (int i = 0; i < 4; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    for (int k = 0; k < 3 + random.nextInt(3); k++) {
                        t[(y + k) % 16][x] = 0;
                        tone(t, x + 1, y + k, 1, 3);
                    }
                }
                for (int i = 0; i < 4; i++) {
                    t[random.nextInt(16)][random.nextInt(16)] = 4;
                }
            }
            case 5 -> {
                // Pebbles: a pale knob two wide, a shadow tucked under it and round its right end.
                for (int i = 0; i < 7; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    t[y][x] = 4;
                    t[y][(x + 1) % 16] = 4;
                    t[(y + 1) % 16][x] = 1;
                    t[(y + 1) % 16][(x + 1) % 16] = 0;
                    t[y][(x + 2) % 16] = 1;
                }
            }
            default -> {
                // Pits: a dark hollow two wide, its lower lip lit.
                for (int i = 0; i < 5; i++) {
                    int x = random.nextInt(16);
                    int y = random.nextInt(16);
                    t[y][x] = 0;
                    t[y][(x + 1) % 16] = 0;
                    tone(t, x, y + 1, 1, 4);
                    tone(t, x + 1, y + 1, 1, 4);
                }
            }
        }
        return t;
    }

    static void nest() {
        Img atlas = new Img(128, 128);
        int[][][] face = new int[NEST_FACE.length][][];
        int[][][] floor = new int[NEST_FACE.length][][];
        for (int climate = 0; climate < NEST_FACE.length; climate++) {
            face[climate] = nestFace(climate);
            floor[climate] = clusters(800 + climate * 17, 3, 0.15, 0);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int[] origin = NEST_ORIGIN[climate];
                    atlas.set(origin[0] + x, origin[1] + y, NEST_FACE[climate][Math.clamp(face[climate][y][x], 0, 4)]);
                    atlas.set(origin[0] + 16 + x, origin[1] + y, NEST_FLOOR[climate][Math.clamp(floor[climate][y][x], 0, 2)]);
                }
            }
        }
        // Plain white, tinted in game: brood, crumbs, shelves, portals, whatever lies in a chamber.
        atlas.fill(112, 112, 128, 128, 0xFFFFFFFF);
        decorNestSprites(atlas);
        atlas.save("entity/nest");

        // The case: plaster panels in the oak frame, with a few pores and two faint trowel strokes.
        int[][] t = clusters(761, 3, 0.1, 0);
        for (int[] row : t) {
            for (int x = 0; x < 16; x++) {
                row[x] += 1;
            }
        }
        Random random = new Random(762);
        for (int i = 0; i < 7; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            t[y][x] = 0;
            tone(t, x + 1, y + 1, 1, 4);
        }
        for (int i = 0; i < 2; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            for (int k = 0; k < 5 + random.nextInt(3); k++) {
                tone(t, x + k, y, 1, 4);
            }
        }
        Img panel = new Img(16, 16);
        render(panel, t, ramp(0xB3A88F, 0xCDC3AC, 0xD7CEB9, 0xE0D8C5, 0xEAE3D2));
        panel.save("block/formicarium_panel");

        nestFronts(face[0], floor[0]);
    }

    /** The colony blocks, in the order of the client's NestLayout.Kind. */
    static final String[] NEST_BLOCKS = {"terrarium", "nest_chamber", "foraging_site", "hunting_ground", "harvesting_site", "storage",
            "queen_chamber", "nether_foraging_site", "end_foraging_site", "colony_connector", "liquid_chamber",
            "tunnel_gallery", "fungus_garden", "seed_larder", "crystal_grotto"};

    /**
     * A picture of each colony block's front, for its item and for far-away blocks. Compiles the client's NestLayout and
     * asks it for each kind's layout, so the two never differ.
     */
    static void nestFronts(int[][] face, int[][] floor) {
        try {
            Path out = Files.createTempDirectory("nestlayout");
            int failed = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", out.toString(),
                    "client/src/main/java/com/antcolonies/client/nest/NestLayout.java");
            if (failed != 0) {
                throw new IllegalStateException("NestLayout.java did not compile");
            }
            try (URLClassLoader loader = new URLClassLoader(new URL[] {out.toUri().toURL()})) {
                Class<?> layoutClass = loader.loadClass("com.antcolonies.client.nest.NestLayout");
                Class<?> kindClass = loader.loadClass("com.antcolonies.client.nest.NestLayout$Kind");
                Class<?> featureClass = loader.loadClass("com.antcolonies.client.nest.NestLayout$Feature");
                Method create = layoutClass.getMethod("create", kindClass, long.class, int[].class, int.class);
                Object[] kinds = kindClass.getEnumConstants();
                if (kinds.length != NEST_BLOCKS.length) {
                    throw new IllegalStateException("NEST_BLOCKS must list the " + kinds.length + " kinds of NestLayout.Kind, in its order");
                }
                for (int k = 0; k < kinds.length; k++) {
                    Object layout = create.invoke(null, kinds[k], 7L, new int[] {-1, -1, -1, -1}, 2);
                    boolean[] carved = (boolean[]) layoutClass.getField("carved").get(layout);
                    List<?> features = (List<?>) layoutClass.getField("features").get(layout);
                    Img img = new Img(16, 16);
                    for (int v = 0; v < 16; v++) {
                        for (int u = 0; u < 16; u++) {
                            boolean above = v < 15 && carved[(v + 1) * 16 + u];
                            boolean below = v > 0 && carved[(v - 1) * 16 + u];
                            int y = 15 - v;
                            if (carved[v * 16 + u]) {
                                boolean wall = u > 0 && !carved[v * 16 + u - 1];
                                img.set(u, y, shade(NEST_FLOOR[0][Math.clamp(floor[y][u], 0, 2)], v < 15 && !above ? 0.68 : wall ? 0.84 : 1));
                            } else {
                                img.set(u, y, shade(NEST_FACE[0][Math.clamp(face[y][u], 0, 4)], above ? 1.07 : below ? 0.9 : 1));
                            }
                        }
                    }
                    boolean nether = NEST_BLOCKS[k].contains("nether");
                    boolean daylight = NEST_BLOCKS[k].equals("foraging_site");
                    int seen = 0;
                    for (Object feature : features) {
                        char type = (char) featureClass.getMethod("type").invoke(feature);
                        int u = (int) featureClass.getMethod("u").invoke(feature);
                        int y = 15 - (int) featureClass.getMethod("v").invoke(feature);
                        boolean odd = seen++ % 2 == 1;
                        switch (type) {
                            case 'q' -> {
                                // The Queen: head, thorax and a big gaster.
                                img.set(u - 1, y, hex(0x8A5A30));
                                img.set(u, y, hex(0xA06C3A));
                                img.set(u + 1, y, hex(0xC68A4C));
                                img.set(u + 1, y - 1, hex(0xD9A260));
                            }
                            case 'e' -> {
                                if (!odd) {
                                    img.set(u, y, hex(0xF2ECDB));
                                }
                            }
                            case 'c' -> {
                                if (!odd) {
                                    img.set(u, y, hex(0xD9B26A));
                                }
                            }
                            case 'w' -> img.set(u, y, hex(0x33221A));
                            case 'k' -> img.set(u, y, hex(y > 0 && img.get(u, y - 1) == hex(0xF1E6C8) ? 0xDDCDA6 : 0xF1E6C8));
                            case 'm' -> img.set(u, y, hex(0xD9B040));
                            case 'i' -> {
                                int color = new int[] {0x5DAA3C, 0xC9A45C, 0x8FD3E8}[seen % 3];
                                img.set(u, y, hex(color));
                                img.set(u, y - 1, shade(hex(color), 1.15));
                            }
                            case 's' -> img.set(u, y, hex((u & 3) == 0 ? 0x8C6238 : 0x9A6F44));
                            case 'f' -> {
                                img.set(u, y, hex(0xE8DDC8));
                                img.set(u, y - 1, hex(odd ? 0xC9A57A : 0xB5462E));
                            }
                            case 'b' -> img.set(u, y, hex(0xE9E3D2));
                            case 'r' -> {
                                img.set(u, y, hex(0x3A2A20));
                                img.set(u, y + 1, hex(0xE0A030));
                            }
                            case 'l' -> img.set(u, y, hex(0x4F9AD6));
                            case 'o' -> img.set(u, y, hex(nether ? 0x1B1029 : 0xDBDE9E));
                            case 'p' -> img.set(u, y, hex(nether ? (odd ? 0x9A3DF0 : 0x7B2BC8) : (odd ? 0x14463A : 0x1D6150)));
                            case 'g' -> img.set(u, y, hex(0x97EBC6));
                            case 'h' -> img.set(u, y, hex(0x140C08));
                            case 'H' -> img.set(u, y, hex(daylight ? 0xCFE8FF : 0x1A100A));
                            default -> decorFrontFeature(img, type, u, y, odd);
                        }
                    }
                    img.save("block/" + NEST_BLOCKS[k] + "_front");
                }
            }
        } catch (ReflectiveOperationException | IOException e) {
            throw new RuntimeException(e);
        }
    }

    // --- Inventory icons of the glass-case blocks ---

    static final int[] ICON_GRASS = ramp(0x2F6B2A, 0x41882F, 0x58A53A, 0x76C04A, 0x9AD866);
    static final int[] ICON_BROOD = ramp(0x6E5E40, 0x9A8A64, 0xC4B48C, 0xE2D6B2, 0xF4ECD2, 0xFFFDF2);
    static final int[] ICON_GOLD = ramp(0x7A4E0C, 0xB07A14, 0xDCA628, 0xF6CE4A, 0xFFEE9A);
    static final int[] ICON_QUEEN = ramp(0x2A1408, 0x47240E, 0x6A3A18, 0x8E5426, 0xB47A3E);
    static final int[] ICON_CRATE = ramp(0x8E5E26, 0xB08A46, 0xD0AE62, 0xE8CC86, 0xFAE8B2);
    static final int[] ICON_BAND = ramp(0x3E3A3C, 0x5E5A5C);
    static final int[] ICON_SACK = ramp(0x7A6440, 0x9C845A, 0xBCA476, 0xD8C494, 0xEEDDB4);
    static final int[] ICON_LEAF = ramp(0x1E5A1E, 0x2F7D26, 0x48A030, 0x6CC244, 0x98DE66);
    static final int[] ICON_BERRY = ramp(0x5E0E16, 0x8E1820, 0xC0262C, 0xE44A44, 0xFF8A78);
    static final int[] ICON_RED_CAP = ramp(0x6E1210, 0x9C1C16, 0xC62A1E, 0xE4472E, 0xF4745A);
    static final int[] ICON_BONE = ramp(0x8E866E, 0xB8B096, 0xD8D2BA, 0xEEEAD8, 0xFFFFF4);
    static final int[] ICON_ROCK = ramp(0x45474C, 0x5C5F66, 0x767A82, 0x92969E, 0xB0B4BA);
    static final int[] ICON_OBSIDIAN = ramp(0x0C0814, 0x161022, 0x241A38, 0x3A2A58, 0x5A4488);
    static final int[] ICON_PORTAL = ramp(0x4A1490, 0x6E22C4, 0x9440EC, 0xB870FF, 0xE0B4FF);
    static final int[] ICON_RIFT = ramp(0x06141A, 0x0C2A30, 0x14463A, 0x1D6150, 0x2E8A70);
    static final int[] ICON_GLAND = ramp(0x2E8A64, 0x4CB486, 0x74D8A8, 0xA8F2CC, 0xE4FFF2);
    static final int[] ICON_POOL = ramp(0x2A5E9A, 0x3C7EBC, 0x559CD6, 0x7CBCE8, 0xB4DEF6);
    static final int[] ICON_REPLETE = ramp(0x8A4A10, 0xB8721E, 0xDC9A30, 0xF2BE50, 0xFFE08A);
    static final int[] ICON_GRUB = ramp(0xA08456, 0xC8AE7C, 0xE6D4A8, 0xF6ECCC, 0xFFFBEC);

    /** The inventory icons of the blocks in a glass case, and of the brood clusters: what their slot models are made of. */
    static void caseIcons() {
        formicariumFaces();
        caseIconTile("gold", 1301, ICON_GOLD, 0.2, 0.1);
        caseIconTile("queen", 1302, ICON_QUEEN, 0.2, 0);
        caseIconTile("sack", 1303, ICON_SACK, 0.15, 0);
        caseIconTile("berry", 1304, ICON_BERRY, 0.25, 0.05);
        caseIconTile("bone", 1305, ICON_BONE, 0.15, 0.1);
        caseIconTile("rock", 1306, ICON_ROCK, 0.25, 0);
        caseIconTile("obsidian", 1307, ICON_OBSIDIAN, 0.3, -0.05);
        caseIconTile("gland", 1308, ICON_GLAND, 0.2, 0.1);
        caseIconTile("pool", 1309, ICON_POOL, 0.12, 0);
        caseIconTile("replete", 1312, ICON_REPLETE, 0.15, 0.1);
        caseIconTile("egg", 1310, Arrays.copyOfRange(ICON_BROOD, 2, 6), 0.12, 0.12);
        seedHeap(1311, ICON_BROOD, 2).save("block/case_icon/brood");
        caseIconPainted();
    }

    /** A plain material of a slot model: soft clusters of one ramp, lighter or darker by {@code bias}. */
    static void caseIconTile(String name, long seed, int[] ramp, double jitter, double bias) {
        Img img = new Img(16, 16);
        render(img, clusters(seed, ramp.length, jitter, bias), ramp);
        img.save("block/case_icon/" + name);
    }

    /** The slot models' textures with a pattern of their own: grass, crates, leaves, caps, the Queen's gaster, grubs, portals. */
    static void caseIconPainted() {
        Random random = new Random(1320);
        // Grass: blades as short upright strokes, a light tip over a darker foot.
        int[][] g = clusters(1321, 3, 0.25, 0);
        for (int i = 0; i < 26; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            g[y][x] = 4;
            tone(g, x, y + 1, -1, 4);
        }
        for (int[] row : g) {
            for (int x = 0; x < 16; x++) {
                row[x] = Math.min(4, row[x] + 1);
            }
        }
        Img grass = new Img(16, 16);
        render(grass, g, ICON_GRASS);
        grass.save("block/case_icon/formicarium_top");

        // Crates: a side 6, 5 and 4 px square, each pale planks under dark iron bands.
        Img crate = new Img(16, 16);
        render(crate, clusters(1322, 3, 0.15, 0.1), ICON_CRATE);
        Object[] wood = {'F', ICON_CRATE[0], 'd', ICON_CRATE[1], 'm', ICON_CRATE[2], 'l', ICON_CRATE[3], 'h', ICON_CRATE[4],
                'I', ICON_BAND[0], 'i', ICON_BAND[1]};
        paint(crate, 0, 0, new String[] {"FhllmF", "IiIIiI", "FlmllF", "FmllmF", "IIiIII", "FmmddF"}, wood);
        paint(crate, 6, 0, new String[] {"FhlmF", "IiIII", "FlmlF", "IIIiI", "FmddF"}, wood);
        paint(crate, 11, 0, new String[] {"FhlF", "IiII", "FmlF", "FmdF"}, wood);
        crate.save("block/case_icon/crate");

        // Leaves: each a pointed blade three or four pixels long with a pale midrib, lying every way.
        int[][] l = clusters(1323, 3, 0.2, -0.05);
        for (int i = 0; i < 14; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            boolean across = random.nextBoolean();
            for (int k = 0; k < 4; k++) {
                int px = Math.floorMod(x + (across ? k : k / 2), 16);
                int py = Math.floorMod(y + (across ? k / 2 : k), 16);
                l[py][px] = k == 0 ? 3 : 4;
                l[Math.floorMod(py + (across ? 1 : 0), 16)][Math.floorMod(px + (across ? 0 : 1), 16)] = k == 3 ? 1 : 2;
            }
        }
        Img leaf = new Img(16, 16);
        render(leaf, l, ICON_LEAF);
        leaf.save("block/case_icon/leaf");

        // Caps: red with pale spots, brown with pale warts. Each spot two pixels and its shadow.
        for (int cap = 0; cap < 2; cap++) {
            int[] ramp = cap == 0 ? ICON_RED_CAP : DECOR_CAP;
            Img img = new Img(16, 16);
            int[][] t = clusters(1324 + cap, 3, 0.2, 0);
            for (int[] row : t) {
                for (int x = 0; x < 16; x++) {
                    row[x] += 1;
                }
            }
            render(img, t, ramp);
            for (int[] spot : new int[][] {{1, 1}, {6, 3}, {11, 1}, {3, 7}, {9, 8}, {14, 6}, {0, 12}, {6, 13}, {12, 12}}) {
                int x = spot[0] + (cap == 0 ? 0 : 1);
                int y = spot[1];
                img.set(x % 16, y, hex(cap == 0 ? 0xFFF6E8 : 0xEADBB8));
                img.set((x + 1) % 16, y, hex(cap == 0 ? 0xF0DCCC : 0xD2BE96));
                img.set(x % 16, y + 1, ramp[0]);
            }
            img.save("block/case_icon/" + (cap == 0 ? "red_cap" : "brown_cap"));
        }

        // The Queen's gaster: bands of amber between dark plates.
        Img gaster = new Img(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int band = Math.floorMod(y + (x % 5 == 2 ? 1 : 0), 4);
                int lit = x % 7 == 3 ? 1 : 0;
                gaster.set(x, y, band == 0 ? ICON_QUEEN[1 + lit] : ICON_REPLETE[Math.min(4, (band == 1 ? 3 : band == 2 ? 2 : 1) + lit)]);
            }
        }
        gaster.save("block/case_icon/gaster");

        // A grub's skin: fat rings, a crease between them every third pixel along it.
        Img grub = new Img(16, 16);
        int[][] s = clusters(1326, 2, 0.1, 0);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int ring = x % 3;
                grub.set(x, y, ICON_GRUB[ring == 0 ? 1 : Math.min(4, 2 + s[y][x] + (ring == 1 && y % 4 == 1 ? 1 : 0))]);
            }
        }
        grub.save("block/case_icon/grub");

        // The portals' panes: a swirl of purple; the dark of the End with stars in it.
        Img portal = new Img(16, 16);
        Img rift = new Img(16, 16);
        double[][] swirl = valueNoise(1327, 4);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double wave = Math.sin((x + y * 0.6 + swirl[y][x] * 5) * 0.9);
                portal.set(x, y, ICON_PORTAL[Math.clamp((int) Math.round(2 + wave * 1.8), 0, 4)]);
                rift.set(x, y, ICON_RIFT[Math.clamp((int) Math.round(1.5 + wave * 1.6 + swirl[x][y]), 0, 4)]);
            }
        }
        for (int i = 0; i < 9; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            rift.set(x, y, hex(i % 3 == 0 ? 0xD8FFF0 : 0x64D8B4));
        }
        portal.save("block/case_icon/portal");
        rift.save("block/case_icon/rift");
    }

    /**
     * block/case_icon/formicarium_north and _east: the two soil faces of the Formicarium's slot model, cut open to show
     * the nest (rows 4-13, columns 1-14 are seen): the Queen's chamber with her eggs on one, the brood and a food store on the other.
     */
    static void formicariumFaces() {
        String[][] faces = {{"formicarium_north",
                "GGgGGGGGgGtGGGgG",
                ".g...g....t..g..",
                "....ttttttt.....",
                "....t...........",
                "....t......t....",
                ".TTTtT.....t....",
                ".TQqeeT..ttt....",
                ".lllllt..t......",
                "......tttt......",
                "................"},
                {"formicarium_east",
                "GgGtGGGgGGGGgGGG",
                "..gt...g.....g..",
                "...tttttttt.....",
                "..........t.....",
                ".TTTT.....tTTT..",
                ".teEettttttfsF..",
                ".llll..t..llll..",
                ".......t........",
                ".......t........",
                "................"}};
        for (String[] face : faces) {
            // The anthill soil one step lighter, as a slot shades its sides dark.
            Img img = load("block/anthill_soil");
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int i = SOIL.length - 2; i >= 0; i--) {
                        if (img.get(x, y) == SOIL[i]) {
                            img.set(x, y, SOIL[i + 1]);
                        }
                    }
                }
            }
            paint(img, 0, 4, Arrays.copyOfRange(face, 1, face.length),
                    'T', hex(0x1E1008), 't', hex(0x2E1A0E), 'l', SOIL[5], 'G', ICON_GRASS[3], 'g', ICON_GRASS[1],
                    'q', hex(0x1A0E08), 'Q', hex(0x8A4A1E), 'e', hex(0xF4ECD6), 'E', hex(0xD2C4A2),
                    'f', hex(0x6AAE3C), 'F', hex(0x3E7A26), 's', hex(0xD8B060));
            img.save("block/case_icon/" + face[0]);
        }
        // The mound's summit (the slot model reads it from the unseen top left of the north face): the entrance in the soil.
        Img north = load("block/case_icon/formicarium_north");
        paint(north, 0, 0, new String[] {"....", ".Tt.", ".tt.", "...."}, 'T', hex(0x1E1008), 't', hex(0x2E1A0E));
        north.save("block/case_icon/formicarium_north");
    }

    // --- The colony decorations ---

    static final int[] DECOR_MOSS = ramp(0x183A26, 0x23512E, 0x2F6A38, 0x438646, 0x62A257, 0x8CC070);
    static final int[] DECOR_HUMUS = ramp(0x1C130E, 0x2A1D14, 0x3A2A1C, 0x4C3926, 0x5E4A32);
    static final int[] DECOR_CAP = ramp(0x4A2C1A, 0x6E4526, 0x8E5E34, 0xAE7C48, 0xCC9E66);
    static final int[] DECOR_OCHRE = ramp(0x5A3A16, 0x8A6226, 0xB4883A, 0xD8B25C, 0xF0D68A);
    static final int[] DECOR_STEM = ramp(0x8A7A5E, 0xB0A283, 0xD2C6A6, 0xEAE2CA, 0xFBF7EA);
    static final int[] DECOR_SEEDS = ramp(0x5E4012, 0x8A631E, 0xB4872E, 0xD6AA48, 0xEECB70, 0xFBE6A4);
    static final int[] DECOR_KERNEL = ramp(0x3A160C, 0x5E2614, 0x8A3C1E, 0xB25A2E, 0xD88448, 0xF0B078);
    static final int[] DECOR_PIPS = ramp(0x7A6840, 0xA4925E, 0xC8BA88, 0xE4DAB0, 0xF6F0D4, 0xFFFDF0);
    static final int[] DECOR_GEODE = ramp(0x25222E, 0x34303F, 0x474253, 0x5D586B, 0x7A7488);
    static final int[] DECOR_CALCITE = ramp(0x8A8590, 0xA49FAA, 0xBEBAC4, 0xD5D2DA, 0xE8E6EC);
    static final int[] DECOR_AMETHYST = ramp(0x2C1650, 0x47267E, 0x6638AA, 0x8A56CC, 0xB184E6, 0xD9BEF8, 0xFFFFFF);
    static final int[] DECOR_ROOT = ramp(0x4E3A22, 0x6E5638, 0x9A7C52, 0xC4A676);
    static final int DECOR_HOLE = hex(0x140C07);

    /** The four decorative colony blocks: each one's own floor ({@code <id>_top}) and the textures of its props. */
    static void colonyDecor() {
        decorTunnelGallery();
        decorFungusGarden();
        decorSeedLarder();
        decorCrystalGrotto();
    }

    /** Tunnel Gallery: dug-over soil; the hills' soil in heaped layers, a crater (0-3, 0-3) and a hole's dark (4-7, 0-3) in its corner. */
    static void decorTunnelGallery() {
        int[][] t = clusters(1201, 4, 0.25, -0.04);
        pellets(t, 4, 1202, 6);
        Img top = new Img(16, 16);
        render(top, t, SOIL);
        for (int[] hole : new int[][] {{3, 4}, {11, 10}, {6, 12}, {13, 2}}) {
            top.set(hole[0], hole[1], DECOR_HOLE);
            top.set(hole[0] + 1, hole[1], hex(0x24150C));
            top.set(hole[0], hole[1] + 1, SOIL[4]);
            top.set(hole[0] + 1, hole[1] + 1, SOIL[3]);
        }
        top.save("block/tunnel_gallery_top");

        // Heaped soil: lighter than the ground, a darker seam every few rows that wavers a pixel, lit just under it.
        int[][] m = clusters(1203, 4, 0.3, 0.1);
        double[][] wave = valueNoise(1205, 8);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                m[y][x] += 1;
                int band = Math.floorMod(y + (int) Math.round(wave[0][x] * 2), 4);
                if (band == 0) {
                    m[y][x] -= 1;
                } else if (band == 1 && (x + y) % 3 != 0) {
                    m[y][x] += 1;
                }
            }
        }
        pellets(m, 5, 1204, 4);
        Img mound = new Img(16, 16);
        render(mound, m, SOIL);
        // In its corner, out of the way of every face that takes its texels by place: a crater from above, and a hole's dark.
        paint(mound, 0, 0, new String[] {
                "LLLMdDdd",
                "LddMddDd",
                "LdDSDddd",
                "MSSSddDd"}, 'L', SOIL[5], 'M', SOIL[4], 'S', SOIL[2], 'd', DECOR_HOLE, 'D', hex(0x24150C));
        mound.save("block/tunnel_gallery_mound");
    }

    /**
     * Fungus Garden: dark compost threaded with pale mycelium; the moss cushions; and the mushrooms' sheet: cap tops
     * 6, 4, 3 and 2 px square along the top, their rims under them, stems and gills below.
     */
    static void decorFungusGarden() {
        int[][] t = clusters(1211, DECOR_HUMUS.length, 0.25, -0.03);
        Img top = new Img(16, 16);
        render(top, t, DECOR_HUMUS);
        // Mycelium: pale threads three or four pixels long, each stepping once.
        Random random = new Random(1212);
        for (int i = 0; i < 7; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            boolean across = random.nextBoolean();
            for (int k = 0; k < 3 + random.nextInt(2); k++) {
                int px = Math.floorMod(x + (across ? k : k / 2), 16);
                int py = Math.floorMod(y + (across ? k / 2 : k), 16);
                top.set(px, py, k == 1 ? hex(0xB8AC90) : hex(0x857A64));
            }
        }
        // Flecks of moss taking hold.
        for (int i = 0; i < 6; i++) {
            int x = random.nextInt(15);
            int y = random.nextInt(15);
            top.set(x, y, DECOR_MOSS[3]);
            top.set(x + 1, y, DECOR_MOSS[2]);
            top.set(x, y + 1, DECOR_MOSS[1]);
        }
        top.save("block/fungus_garden_top");

        // Moss: fronds two pixels long, a light tip over a darker foot, packed in a loose weave.
        int[][] m = clusters(1213, 3, 0.2, 0);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                m[y][x] += 1;
                int weave = Math.floorMod(x * 2 + y + (x / 3 % 2), 4);
                if (weave == 0) {
                    m[y][x] += 1;
                } else if (weave == 2) {
                    m[y][x] -= 1;
                }
            }
        }
        random = new Random(1214);
        for (int i = 0; i < 9; i++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            m[y][x] = 5;
            tone(m, x, y + 1, -1, 5);
        }
        Img moss = new Img(16, 16);
        render(moss, m, DECOR_MOSS);
        moss.save("block/fungus_garden_moss");

        Img sheet = new Img(16, 16);
        sheet.fill(0, 0, 16, 16, DECOR_STEM[1]);
        Object[] cap = {'o', DECOR_CAP[0], 'd', DECOR_CAP[1], 'c', DECOR_CAP[2], 'l', DECOR_CAP[3], 'h', DECOR_CAP[4], 'w', hex(0xEADBB8)};
        Object[] ochre = {'o', DECOR_OCHRE[0], 'd', DECOR_OCHRE[1], 'c', DECOR_OCHRE[2], 'l', DECOR_OCHRE[3], 'h', DECOR_OCHRE[4]};
        Object[] pale = {'o', DECOR_STEM[0], 'd', DECOR_STEM[1], 'c', DECOR_STEM[2], 'l', DECOR_STEM[3], 'h', DECOR_STEM[4]};
        // The big brown cap from above: a pale crown, darker to the rim, warts.
        paint(sheet, 0, 0, new String[] {
                "dcccd",
                "clhwc",
                "chhlc",
                "cwlhc",
                "dcccd"}, cap);
        paint(sheet, 6, 0, new String[] {
                "dccd",
                "clhc",
                "chlc",
                "dccd"}, ochre);
        paint(sheet, 10, 0, new String[] {
                "clc",
                "lhl",
                "clc"}, pale);
        paint(sheet, 13, 0, new String[] {
                "lh",
                "cl"}, pale);
        // Rims, under each cap: its edge over the shadow of its gills.
        paint(sheet, 0, 5, new String[] {"cllcd", "oddod"}, cap);
        paint(sheet, 6, 4, new String[] {"cllc", "odod"}, ochre);
        paint(sheet, 10, 3, new String[] {"clc", "dod"}, pale);
        paint(sheet, 13, 2, new String[] {"cl", "dd"}, pale);
        // Stems, top to foot: the ring's shadow, fibres, a wider foot in the dark.
        paint(sheet, 0, 8, new String[] {
                "odcd",
                "clhc",
                "clhc",
                "dlld",
                "clhc",
                "clhc",
                "clcc",
                "dccd"}, pale);
        // Gills from below: dark lines running out from the stem.
        paint(sheet, 5, 9, new String[] {
                "dodod",
                "oddoo",
                "ddcdo",
                "odddd",
                "dodod"}, 'o', hex(0x5A4636), 'd', hex(0x7A6450), 'c', DECOR_STEM[1]);
        sheet.save("block/fungus_garden_mushroom");
    }

    /** A tiling heap of seeds: each one a small lit oval, laid at random and overlapping, shaded seeds between them. */
    static Img seedHeap(long seed, int[] ramp, int kind) {
        int[][] t = new int[16][16];
        Random random = new Random(seed);
        // Under the lit seeds lie more seeds in shade: no flat dark between them.
        for (int[] row : t) {
            for (int x = 0; x < 16; x++) {
                int roll = random.nextInt(10);
                row[x] = roll < 5 ? 1 : roll < 9 ? 2 : 0;
            }
        }
        List<int[]> placed = new ArrayList<>();
        for (int tries = 0; tries < 900; tries++) {
            int x = random.nextInt(16);
            int y = random.nextInt(16);
            int shape = random.nextInt(3);
            boolean clear = true;
            for (int[] p : placed) {
                int dx = Math.min(Math.abs(p[0] - x), 16 - Math.abs(p[0] - x));
                int dy = Math.min(Math.abs(p[1] - y), 16 - Math.abs(p[1] - y));
                if (dx * dx + dy * dy < 5) {
                    clear = false;
                    break;
                }
            }
            if (!clear) {
                continue;
            }
            placed.add(new int[] {x, y});
            int top = ramp.length - 1;
            int bias = random.nextInt(4) == 0 ? -1 : 0;
            String[] stamp = switch (kind * 3 + shape) {
                // Grains: long ovals, lying across, down or aslant.
                case 0 -> new String[] {"543", "432"};
                case 1 -> new String[] {"54", "43", "32"};
                case 2 -> new String[] {"54.", "432", ".32"};
                // Kernels: round and plump.
                case 3 -> new String[] {"453", "432"};
                case 4 -> new String[] {"45", "43", "32"};
                case 5 -> new String[] {".54", "543", "32."};
                // Flat pips: round and pale with a rim.
                case 6 -> new String[] {"454", "543", "432"};
                case 7 -> new String[] {"45", "54", "43"};
                default -> new String[] {"454", "432"};
            };
            for (int sy = 0; sy < stamp.length; sy++) {
                for (int sx = 0; sx < stamp[sy].length(); sx++) {
                    char c = stamp[sy].charAt(sx);
                    if (c != '.') {
                        t[Math.floorMod(y + sy, 16)][Math.floorMod(x + sx, 16)] = Math.clamp(c - '0' + bias + (top - 5), 1, top);
                    }
                }
            }
        }
        Img img = new Img(16, 16);
        render(img, t, ramp);
        return img;
    }

    /** Seed Larder: a trodden store floor with spilled seeds; the three kinds of seed in its heaps. */
    static void decorSeedLarder() {
        int[][] t = clusters(1221, 4, 0.3, -0.05);
        Img top = new Img(16, 16);
        render(top, t, SOIL);
        Random random = new Random(1222);
        for (int i = 0; i < 9; i++) {
            int x = random.nextInt(15);
            int y = random.nextInt(15);
            int[] ramp = i % 4 == 3 ? DECOR_PIPS : DECOR_SEEDS;
            top.set(x, y, ramp[4]);
            top.set(x + 1, y, ramp[3]);
            top.set(x + 1, y + 1, SOIL[0]);
        }
        top.save("block/seed_larder_top");
        seedHeap(1223, DECOR_SEEDS, 0).save("block/seed_larder_seeds");
        seedHeap(1224, DECOR_KERNEL, 1).save("block/seed_larder_kernels");
        seedHeap(1225, DECOR_PIPS, 2).save("block/seed_larder_pips");
    }

    /**
     * Crystal Grotto: the floor and the rocks, dark geode stone with calcite in its seams; the amethyst, tip at the top:
     * a lit face (0-3), a plain one (4-7), one in shade (8-11) and, at 12-15, a crystal's top.
     */
    static void decorCrystalGrotto() {
        for (String name : new String[] {"top", "rock"}) {
            boolean rock = name.equals("rock");
            int[][] t = clusters(rock ? 1233 : 1231, DECOR_GEODE.length, 0.22, rock ? 0.06 : -0.04);
            Img img = new Img(16, 16);
            render(img, t, DECOR_GEODE);
            // Calcite seams: a pale run with a brighter grain in it, stepping down to the right.
            Random random = new Random(rock ? 1234 : 1232);
            for (int i = 0; i < (rock ? 6 : 4); i++) {
                int x = random.nextInt(16);
                int y = random.nextInt(16);
                for (int k = 0; k < 3 + random.nextInt(3); k++) {
                    img.set(Math.floorMod(x + k, 16), Math.floorMod(y + k / 2, 16), DECOR_CALCITE[k == 1 ? 4 : k % 2 == 0 ? 1 : 2]);
                }
            }
            if (!rock) {
                for (int[] shard : new int[][] {{3, 3}, {12, 5}, {6, 11}, {13, 13}, {9, 8}}) {
                    img.set(shard[0], shard[1], DECOR_AMETHYST[4]);
                    img.set(shard[0] + 1, shard[1], DECOR_AMETHYST[2]);
                    img.set(shard[0], shard[1] + 1, DECOR_AMETHYST[1]);
                }
            }
            img.save("block/crystal_grotto_" + name);
        }

        Img crystal = new Img(16, 16);
        // Down each face: the point's two rows a tone lighter, then darker toward the foot; a bright edge and a glint on the lit one.
        int[][] faces = {{5, 4, 3, 3}, {3, 3, 2, 2}, {2, 1, 1, 0}};
        for (int f = 0; f < 3; f++) {
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 16; y++) {
                    int tone = faces[f][x] - (y > 3 ? 1 : 0) - (y > 12 ? 1 : 0) + (y < 2 ? 1 : 0) + (f < 2 && x == 1 && y % 5 == 3 ? 1 : 0);
                    crystal.set(f * 4 + x, y, DECOR_AMETHYST[Math.clamp(tone, 0, 5)]);
                }
            }
        }
        for (int[] glint : new int[][] {{0, 0}, {0, 3}, {1, 6}, {4, 0}}) {
            crystal.set(glint[0], glint[1], DECOR_AMETHYST[6]);
        }
        // A crystal's top: the point's own (rows 0-3), and the shoulders round it (rows 4-7).
        paint(crystal, 12, 0, new String[] {
                "6554",
                "5544",
                "5443",
                "4433",
                "5443",
                "4433",
                "4332",
                "3322"}, '6', DECOR_AMETHYST[6], '5', DECOR_AMETHYST[5], '4', DECOR_AMETHYST[4], '3', DECOR_AMETHYST[3], '2', DECOR_AMETHYST[2]);
        for (int y = 8; y < 16; y++) {
            for (int x = 12; x < 16; x++) {
                crystal.set(x, y, DECOR_AMETHYST[2 + (x + y) % 2]);
            }
        }
        crystal.save("block/crystal_grotto_crystal");
    }

    // --- The decorations behind an upright colony's glass: sprites, four texels to a nest cell ---

    /** Where the sprites' sheet starts in the nest atlas, right of the climates' strips (NestRenderer SHEET_U, keep in step). */
    static final int DECOR_SHEET_U = 32;

    /** The sprites' sheet, 96 x 64: the far-away fronts are scaled down from it. */
    static Img decorSheet;

    /** Paints the decorations' sprites and puts them into the nest atlas. */
    static void decorNestSprites(Img atlas) {
        decorSprites();
        for (int y = 0; y < decorSheet.h; y++) {
            for (int x = 0; x < decorSheet.w; x++) {
                atlas.set(DECOR_SHEET_U + x, y, decorSheet.get(x, y));
            }
        }
    }

    /** Where each feature letter's sprites are on the sheet: x, y, width, height, then more of the same for its other makes. */
    static int[][] decorSprite(char type) {
        return switch (type) {
            case 'U' -> new int[][] {{0, 0, 12, 12}};
            case 'n' -> new int[][] {{12, 0, 8, 8}};
            case 'u' -> new int[][] {{20, 0, 8, 6}};
            case 'v' -> new int[][] {{0, 12, 16, 6}};
            case 'y' -> new int[][] {{28, 0, 4, 12}, {32, 0, 4, 12}, {36, 0, 4, 12}};
            case 'a' -> new int[][] {{48, 0, 4, 10}, {52, 0, 4, 10}};
            case 't' -> new int[][] {{56, 0, 8, 4}, {64, 0, 8, 4}};
            case 'd' -> new int[][] {{0, 20, 24, 12}};
            case 'D' -> new int[][] {{24, 20, 12, 6}};
            case 'j' -> new int[][] {{36, 20, 12, 6}};
            case 'X' -> new int[][] {{0, 34, 12, 16}};
            case 'x' -> new int[][] {{12, 34, 8, 8}, {20, 34, 8, 8}};
            case 'Z' -> new int[][] {{28, 34, 12, 12}};
            case 'z' -> new int[][] {{40, 34, 8, 8}, {48, 34, 8, 8}};
            default -> new int[0][];
        };
    }

    /** One crystal: a shaft {@code w} wide standing on {@code base} (or hanging from it), lit on the left, its point to one side. */
    static void crystal(Img img, int x, int base, int w, int h, int lean, boolean down) {
        for (int i = 0; i < h; i++) {
            int fromTip = h - 1 - i;
            int wr = Math.min(w, 1 + fromTip);
            int xl = lean < 0 ? x : x + w - wr;
            int y = down ? base + i : base - i;
            for (int c = 0; c < wr; c++) {
                int tone;
                if (fromTip == 0) {
                    tone = w >= 3 ? 6 : 5;
                } else if (c == 0 && lean < 0 || wr == w && c == 0) {
                    tone = fromTip < h * 0.55 ? 5 : 4;
                } else if (c == wr - 1 && wr > 1) {
                    tone = fromTip < 3 ? 3 : 2;
                } else {
                    tone = c == 1 && w >= 4 && fromTip > 1 && fromTip < h * 0.5 ? 4 : 3;
                }
                if (i < 2) {
                    tone -= 2 - i;
                }
                img.set(xl + c, y, DECOR_AMETHYST[Math.clamp(tone, 0, 6)]);
            }
        }
    }

    /** A heap of seeds as seen from the side: a rounded mound of single seeds, lit from the upper left. */
    static void seedMound(Img img, int x0, int y0, int w, int h, int[] ramp, long seed) {
        Random random = new Random(seed);
        int top = ramp.length - 1;
        int[] crest = new int[w];
        for (int x = 0; x < w; x++) {
            double r = (x + 0.5 - w / 2.0) / (w / 2.0);
            crest[x] = h - Math.max(1, (int) Math.round(h * Math.pow(1 - r * r, 0.75)));
            for (int y = crest[x]; y < h; y++) {
                img.set(x0 + x, y0 + y, ramp[1]);
            }
        }
        // Seeds three wide and two high, band under band from the crest down, each a little out of line with its
        // neighbours: light at its upper left, a dark gap at its lower right.
        String[] stamp = {"543", "431"};
        for (int band = 0; band * 2 < h; band++) {
            for (int x = -2 + band % 2 * 2 + random.nextInt(2); x < w; x += 3) {
                int y = band * 2 + (random.nextInt(3) == 0 ? 1 : 0);
                int fall = (x > w * 0.6 ? 1 : 0) + (band * 2 >= h - 2 ? 1 : 0) + (random.nextInt(5) == 0 ? 1 : 0);
                for (int sy = 0; sy < 2; sy++) {
                    for (int sx = 0; sx < 3; sx++) {
                        int px = x + sx;
                        int py = y + sy;
                        if (px >= 0 && px < w && py < h && py >= crest[px]) {
                            int tone = stamp[sy].charAt(sx) - '0' - fall + (top - 5);
                            img.set(x0 + px, y0 + py, ramp[Math.clamp(tone, 0, top)]);
                        }
                    }
                }
            }
        }
        // The mound's own outline: its sunny shoulder light, its far side and its foot in shade.
        for (int x = 0; x < w; x++) {
            img.set(x0 + x, y0 + crest[x], x < w * 0.5 ? ramp[top] : x < w * 0.7 ? ramp[top - 2] : ramp[1]);
            img.set(x0 + x, y0 + h - 1, ramp[x < w / 2 ? 1 : 0]);
        }
    }

    /** Paints the sprites of everything in the decorations' nests. */
    static void decorSprites() {
        Img s = new Img(96, 64);
        // The big brown mushroom.
        paint(s, 0, 0, new String[] {
                "...occcco...",
                "..oclhhlco..",
                ".oclwhllwco.",
                "oclllwlllcdo",
                "ocwlllllccdo",
                "odccccccdddo",
                ".oggGgGggGo.",
                "....sSSL....",
                "....sSSL....",
                "....sRRs....",
                "....sSSL....",
                "...ssSSSL..."}, 'o', DECOR_CAP[0], 'd', DECOR_CAP[1], 'c', DECOR_CAP[2], 'l', DECOR_CAP[3], 'h', DECOR_CAP[4],
                'w', hex(0xEADBB8), 'g', hex(0x8A735C), 'G', hex(0x5A4636), 's', DECOR_STEM[0], 'S', DECOR_STEM[2], 'L', DECOR_STEM[4],
                'R', DECOR_STEM[1]);
        // The ochre one: a low, wide cap.
        paint(s, 12, 0, new String[] {
                "........",
                "..occo..",
                ".olhhco.",
                "olhllcdo",
                "odccdddo",
                ".ogGgGo.",
                "...sL...",
                "..ssSL.."}, 'o', DECOR_OCHRE[0], 'd', DECOR_OCHRE[1], 'c', DECOR_OCHRE[2], 'l', DECOR_OCHRE[3], 'h', DECOR_OCHRE[4],
                'g', hex(0x8A735C), 'G', hex(0x5A4636), 's', DECOR_STEM[0], 'S', DECOR_STEM[2], 'L', DECOR_STEM[4]);
        // Three small pale ones, of three heights.
        paint(s, 20, 0, new String[] {
                "...ohc..",
                "..ohhlc.",
                "oc..sL..",
                "hlc.sLoc",
                ".L..sLhl",
                ".L..sL.L"}, 'o', DECOR_STEM[1], 'h', DECOR_STEM[4], 'l', DECOR_STEM[3], 'c', DECOR_STEM[2], 's', DECOR_STEM[0], 'L', DECOR_STEM[2]);
        // Moss on the floor: cushions of uneven height, light tips over a dark foot.
        int[] cushion = {3, 4, 5, 5, 4, 3, 4, 5, 6, 6, 5, 4, 3, 4, 4, 3};
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < cushion[x]; y++) {
                int fromTop = cushion[x] - 1 - y;
                int tone = fromTop == 0 ? (x % 3 == 0 ? 5 : 4) : fromTop == 1 ? 3 + (x + y) % 2 : y == 0 ? 0 : 1 + (x * 3 + y) % 2;
                s.set(x, 12 + 5 - y, DECOR_MOSS[tone]);
            }
        }
        // Moss hanging from the ceiling: beaded strands of uneven length.
        int[][] strands = {{5, 11, 7, 9}, {9, 4, 12, 6}, {7, 10, 5, 12}};
        for (int make = 0; make < 3; make++) {
            for (int x = 0; x < 4; x++) {
                int length = strands[make][x];
                for (int y = 0; y < length; y++) {
                    int tone = y == length - 1 ? 5 : y == 0 ? 1 : 2 + (y + x) % 2 + (y > length / 2 ? 1 : 0);
                    if (x % 2 == 1 || y < length - 2) {
                        s.set(28 + make * 4 + x, y, DECOR_MOSS[Math.clamp(tone, 0, 5)]);
                    }
                }
            }
        }
        // Roots through a tunnel's ceiling.
        paint(s, 48, 0, new String[] {
                ".rR.",
                ".rR.",
                "..rR",
                "r.rR",
                ".rR.",
                ".rR.",
                ".r.R",
                ".rR.",
                "..R.",
                "..r."}, 'r', DECOR_ROOT[2], 'R', DECOR_ROOT[3]);
        paint(s, 52, 0, new String[] {
                "rR..",
                "rR..",
                ".rR.",
                ".rRr",
                ".rR.",
                "rR..",
                "r...",
                "....",
                "....",
                "...."}, 'r', DECOR_ROOT[2], 'R', DECOR_ROOT[3]);
        // Dug soil left on a tunnel's floor.
        paint(s, 56, 0, new String[] {
                "........",
                "..54....",
                ".5433.54",
                "54322432"}, '5', SOIL[5], '4', SOIL[4], '3', SOIL[3], '2', SOIL[1]);
        paint(s, 64, 0, new String[] {
                "........",
                "....54..",
                "54.5433.",
                "43243322"}, '5', SOIL[5], '4', SOIL[4], '3', SOIL[3], '2', SOIL[1]);
        // The larder's heaps.
        seedMound(s, 0, 20, 24, 12, DECOR_SEEDS, 1241);
        seedMound(s, 24, 20, 12, 6, DECOR_KERNEL, 1242);
        seedMound(s, 36, 20, 12, 6, DECOR_PIPS, 1243);
        // The grotto: a stand of crystals on a foot of geode stone, back ones first.
        crystal(s, 1, 47, 3, 9, -1, false);
        crystal(s, 8, 47, 3, 11, 1, false);
        crystal(s, 4, 47, 4, 14, -1, false);
        crystal(s, 0, 48, 2, 5, 1, false);
        crystal(s, 10, 48, 2, 6, -1, false);
        crystal(s, 7, 48, 2, 4, 1, false);
        paint(s, 0, 48, new String[] {".3423.34232.", "232123212212"}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2],
                '1', DECOR_GEODE[0]);
        crystal(s, 13, 40, 2, 5, -1, false);
        crystal(s, 15, 40, 3, 7, 1, false);
        paint(s, 12, 41, new String[] {".3242.3.", "..2121.."}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2], '1', DECOR_GEODE[0]);
        crystal(s, 21, 40, 2, 6, 1, false);
        crystal(s, 24, 40, 2, 4, -1, false);
        paint(s, 20, 41, new String[] {".23422..", "..1212.."}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2], '1', DECOR_GEODE[0]);
        // From the ceiling.
        crystal(s, 29, 35, 3, 8, -1, true);
        crystal(s, 36, 35, 3, 6, 1, true);
        crystal(s, 32, 35, 4, 11, 1, true);
        paint(s, 28, 34, new String[] {"23432342312."}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2], '1', DECOR_GEODE[0]);
        crystal(s, 41, 35, 2, 5, 1, true);
        crystal(s, 43, 35, 3, 7, -1, true);
        paint(s, 40, 34, new String[] {".234232."}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2]);
        crystal(s, 50, 35, 2, 6, -1, true);
        crystal(s, 53, 35, 2, 4, 1, true);
        paint(s, 48, 34, new String[] {"..23423."}, '4', DECOR_CALCITE[2], '3', DECOR_GEODE[4], '2', DECOR_GEODE[2]);
        decorSheet = s;
    }

    /** A decoration's feature as the far-away nest picture shows it: its sprite at a pixel a cell, where the sprite covers half or more. */
    static void decorFrontFeature(Img img, char type, int u, int y, boolean odd) {
        int[][] makes = decorSprite(type);
        if (makes.length == 0) {
            return;
        }
        int[] sprite = makes[odd ? makes.length - 1 : 0];
        int cellsW = sprite[2] / 4;
        int cellsH = (sprite[3] + 3) / 4;
        boolean hangs = type == 'y' || type == 'a' || type == 'Z' || type == 'z';
        int left = type == 'v' ? u : u - (cellsW - 1) / 2;
        for (int cy = 0; cy < cellsH; cy++) {
            for (int cx = 0; cx < cellsW; cx++) {
                int r = 0;
                int g = 0;
                int b = 0;
                int n = 0;
                for (int ty = 0; ty < 4; ty++) {
                    for (int tx = 0; tx < 4; tx++) {
                        // A floor sprite's cells count up from its foot; a hanging one's down from the ceiling.
                        int sy = hangs ? cy * 4 + ty : sprite[3] - 4 - cy * 4 + ty;
                        int c = sy < 0 || sy >= sprite[3] ? 0 : decorSheet.get(sprite[0] + cx * 4 + tx, sprite[1] + sy);
                        if (c >>> 24 != 0) {
                            r += c >> 16 & 0xFF;
                            g += c >> 8 & 0xFF;
                            b += c & 0xFF;
                            n++;
                        }
                    }
                }
                if (n >= 7) {
                    img.set(left + cx, hangs ? y + cy : y - cy, 0xFF000000 | r / n << 16 | g / n << 8 | b / n);
                }
            }
        }
    }

    // --- Frame woods ---

    /** The woods a colony block's frame can be made of besides oak (oak is {@code block/terrarium_wood}); the planks' names. */
    static final String[] FRAME_WOODS = {"spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped"};
    /** A wood's five tones, darkest first: the seam between boards, dark grain, the wood, light grain, its brightest mark. */
    static final int[][] FRAME_WOOD_RAMPS = {
            {rgb(62, 43, 28), rgb(84, 60, 36), rgb(100, 72, 43), rgb(113, 84, 50), rgb(127, 96, 58)},
            {rgb(139, 119, 80), rgb(172, 152, 102), rgb(197, 180, 126), rgb(209, 194, 141), rgb(221, 208, 158)},
            {rgb(112, 70, 58), rgb(149, 98, 78), rgb(171, 118, 93), rgb(185, 133, 105), rgb(198, 148, 117)},
            {rgb(116, 56, 34), rgb(151, 76, 42), rgb(172, 93, 50), rgb(189, 109, 57), rgb(205, 127, 66)},
            {rgb(40, 25, 13), rgb(56, 36, 18), rgb(69, 46, 23), rgb(83, 56, 29), rgb(99, 69, 38)},
            {rgb(78, 32, 33), rgb(103, 45, 42), rgb(120, 56, 48), rgb(135, 67, 54), rgb(151, 81, 63)},
            {rgb(166, 116, 122), rgb(207, 158, 157), rgb(226, 180, 172), rgb(236, 195, 184), rgb(245, 211, 199)},
            {rgb(164, 156, 156), rgb(207, 199, 197), rgb(226, 218, 214), rgb(236, 230, 225), rgb(246, 241, 237)},
            {rgb(132, 112, 46), rgb(171, 149, 64), rgb(196, 176, 84), rgb(213, 196, 102), rgb(230, 215, 126)},
            {rgb(66, 29, 50), rgb(88, 40, 62), rgb(104, 50, 72), rgb(121, 58, 79), rgb(168, 72, 92)},
            {rgb(25, 68, 70), rgb(35, 90, 90), rgb(44, 106, 100), rgb(54, 122, 109), rgb(78, 160, 132)}};
    /**
     * The rows that are seams between boards, a wood a row: most have four boards as oak has, spruce two wide ones, dark
     * oak and cherry three, birch narrow and wide ones in turn, pale oak wide and narrow, bamboo five thin canes.
     */
    static final int[][] FRAME_WOOD_SEAMS = {{7, 15}, {2, 7, 10, 15}, {3, 7, 11, 15}, {3, 7, 11, 15}, {4, 10, 15}, {3, 7, 11, 15},
            {5, 10, 15}, {4, 7, 12, 15}, {2, 5, 8, 11, 15}, {3, 7, 11, 15}, {3, 7, 11, 15}};
    /** Where each board is butted against the next along its row, a board a column (-1: a whole cane, never cut). */
    static final int[][] FRAME_WOOD_BUTTS = {{10, 3}, {12, 5, 9, 2}, {4, 13, 7, 10}, {9, 1, 12, 6}, {6, 13, 2}, {2, 11, 5, 14},
            {7, 14, 3}, {11, 4, 13, 6}, {-1, -1, -1, -1, -1}, {5, 12, 1, 8}, {13, 6, 10, 3}};
    /**
     * What is drawn over a wood's grain by hand, a digit a tone of its ramp: spruce knots, birch lenticels, jungle pin
     * flecks, dark oak cracks, cherry eyes, pale oak hairlines, crimson veins that fork, warped veins that curl.
     */
    static final String[][] FRAME_WOOD_MARKS = {{
            "....33..........",
            "...1001.........",
            "....11..........",
            "..............10",
            "1...............",
            "................",
            "................",
            "................",
            "................",
            "................",
            "...........33...",
            "..........1001..",
            "...........11...",
            "................",
            "......1.........",
            "................"}, {
            "......11........",
            "1.............11",
            "................",
            "................",
            "...........11...",
            "...101..........",
            "................",
            "................",
            "........11......",
            "11..............",
            "................",
            "................",
            "................",
            ".............101",
            ".....11.........",
            "................"}, {
            "..........0.....",
            "..0.............",
            "...............0",
            "................",
            "......0.........",
            "................",
            ".............0..",
            "................",
            "0...............",
            "...........0....",
            "....0...........",
            "................",
            ".........0......",
            "................",
            ".0............0.",
            "................"}, {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................"}, {
            "................",
            "................",
            "..000...........",
            "................",
            "................",
            "................",
            "................",
            ".........0000...",
            "................",
            "................",
            "................",
            "................",
            "00...........000",
            "................",
            "................",
            "................"}, {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................"}, {
            "................",
            "................",
            "...14...........",
            "................",
            "................",
            "................",
            "................",
            "............14..",
            "................",
            "................",
            "................",
            "................",
            ".14.............",
            "................",
            ".........14.....",
            "................"}, {
            "..........11111.",
            "................",
            "111.............",
            "................",
            "................",
            "....111111......",
            "................",
            "................",
            "............1111",
            "11..............",
            "......1111......",
            "................",
            "................",
            "................",
            "..11111.........",
            "................"}, {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "................"}, {
            "...44......1....",
            "444..4........44",
            "......44...1....",
            "................",
            ".........44.....",
            "..1....44..4....",
            "......4.....44..",
            "................",
            "44...........4..",
            "..44........4.44",
            "....4...1..4....",
            "................",
            ".....444........",
            "...44...4......1",
            "..4......44.....",
            "................"}, {
            "..44.......4....",
            ".4..4.....4.4...",
            ".4........4.....",
            "................",
            ".......44......4",
            "4.....4..4......",
            "......4.......1.",
            "................",
            "...4.........44.",
            "..4.4.......4..4",
            "....4...1...4...",
            "................",
            ".........44.....",
            "44......4..4....",
            "..4........4...4",
            "................"}};

    /** How far mangrove's root grain rises and falls along a board, a column a step. */
    static final int[] MANGROVE_WAVE = {0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, -1, -1, -1, -1, -1};

    /** A row of grain: streaks of the tones in {@code bag}, each {@code min} to {@code max} long, never the same tone twice running. */
    static void streaks(int[][] tone, int y, Random random, int min, int max, int... bag) {
        int shift = random.nextInt(16);
        int last = -1;
        for (int x = 0; x < 16; ) {
            int pick = bag[random.nextInt(bag.length)];
            if (pick == last) {
                continue;
            }
            last = pick;
            int length = Math.min(16 - x, min + random.nextInt(max - min + 1));
            for (int i = 0; i < length; i++) {
                tone[y][(x + i + shift) % 16] = pick;
            }
            x += length;
        }
    }

    /** The tones of one wood's 16 x 16 frame texture: its grain board by board, its marks, then the seams and butts. */
    static int[][] frameWood(int wood) {
        String name = FRAME_WOODS[wood];
        int[] seams = FRAME_WOOD_SEAMS[wood];
        Random random = new Random(11 + wood);
        int[][] tone = new int[16][16];
        for (int board = 0; board < seams.length; board++) {
            int top = board == 0 ? 0 : seams[board - 1] + 1;
            int rows = seams[board] - top;
            for (int j = 0; j < rows; j++) {
                int y = top + j;
                switch (name) {
                    // Tight, straight grain: a dark row, a light row, in long runs.
                    case "spruce" -> streaks(tone, y, random, 5, 9, j % 2 == 0 ? new int[] {2, 2, 3} : new int[] {1, 1, 2});
                    case "birch" -> streaks(tone, y, random, 3, 6, 2, 2, 3, 3, 4);
                    // Heartwood and sapwood: every second board a tone darker.
                    case "jungle" -> streaks(tone, y, random, 2, 4, board % 2 == 0 ? new int[] {2, 3, 3, 4} : new int[] {1, 1, 2, 2});
                    // Herringbone: a light and a dark slant cross each board, the next board's the other way.
                    case "acacia" -> {
                        for (int x = 0; x < 16; x++) {
                            int k = Math.floorMod(x + (board % 2 == 0 ? j : -j) + board * 3, 8);
                            tone[y][x] = k == 0 ? 4 : k == 1 || k == 7 ? 3 : k == 4 ? 1 : 2;
                        }
                    }
                    // Heavy timber: a worn, lighter upper edge and a dark foot on every board.
                    case "dark_oak" -> {
                        if (j == 0) {
                            streaks(tone, y, random, 2, 5, 3, 3, 2, 4);
                        } else if (j == rows - 1) {
                            streaks(tone, y, random, 4, 7, 1, 1, 2);
                        } else {
                            streaks(tone, y, random, 4, 8, 2, 2, 1);
                        }
                    }
                    case "mangrove" -> streaks(tone, y, random, 4, 7, 2, 2, 3);
                    // A pale stripe of sapwood down the middle of each board.
                    case "cherry" -> {
                        if (j == rows / 2) {
                            streaks(tone, y, random, 3, 6, 3, 3, 4, 2);
                        } else {
                            streaks(tone, y, random, 3, 6, 2, 2, 1);
                        }
                    }
                    case "pale_oak" -> streaks(tone, y, random, 4, 7, 2, 2, 3);
                    // A cane, not a board: lit along its top, dark underneath.
                    case "bamboo" -> {
                        if (j == 0) {
                            streaks(tone, y, random, 3, 6, 3, 3, 4);
                        } else {
                            streaks(tone, y, random, 4, 8, j == rows - 1 ? new int[] {1, 2} : new int[] {2, 3});
                        }
                    }
                    default -> streaks(tone, y, random, 3, 6, 2, 2, 1);
                }
            }
            if (name.equals("mangrove")) {
                // Root grain: one dark line that rises and falls slowly along the board, a light one riding on it.
                for (int x = 0; x < 16; x++) {
                    int wave = MANGROVE_WAVE[(x + board * 5) % 16];
                    tone[top + 1 + wave][x] = 1;
                    tone[wave == -1 ? top + 1 : top + wave][x] = 3;
                }
            }
            if (name.equals("bamboo")) {
                // The cane's nodes, two to a tile: a dark ring and the swell lit beside it.
                for (int node = (board * 3 + 5) % 8; node < 16; node += 8) {
                    tone[top][node] = 2;
                    for (int y = top + 1; y < seams[board]; y++) {
                        tone[y][node] = 0;
                    }
                    tone[top][(node + 1) % 16] = 4;
                    tone[top][(node + 15) % 16] = 4;
                }
            }
            int butt = FRAME_WOOD_BUTTS[wood][board];
            for (int y = top; y < seams[board] && butt >= 0; y++) {
                tone[y][butt] = 0;
            }
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char mark = FRAME_WOOD_MARKS[wood][y].charAt(x);
                if (mark != '.') {
                    tone[y][x] = mark - '0';
                }
            }
        }
        for (int i = 0; i < seams.length; i++) {
            for (int x = 0; x < 16; x++) {
                // Pale oak's seams are washed out for a stretch each.
                tone[seams[i]][x] = name.equals("pale_oak") && Math.floorMod(x - i * 7 - 6, 16) < 4 ? 1 : 0;
            }
        }
        return tone;
    }

    /** One frame texture per wood, {@code block/terrarium_wood_<wood>}: the oak frame's boards and seams, each wood its own grain. */
    static void plankFrames() {
        for (int i = 0; i < FRAME_WOODS.length; i++) {
            Img wood = new Img(16, 16);
            render(wood, frameWood(i), FRAME_WOOD_RAMPS[i]);
            wood.save("block/terrarium_wood_" + FRAME_WOODS[i]);
        }
    }

    public static void main(String[] args) {
        liquids();
        antSkins();
        costumes();
        wears();
        terrariumInside();
        blocks();
        plankFrames();
        generator();
        items();
        chitinGear();
        chitinTiers();
        particles();
        guiSprites();
        sideSprites();
        nestBlocks();
        newChambers();
        nestItems();
        nest();
        colonyDecor();
        caseIcons();
        System.out.println("Wrote " + written + " textures.");
    }
}
