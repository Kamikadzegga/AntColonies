package com.antcolonies.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The small parts a costume adds to the ant model: horns, a hat, a book. Plain Java, so the texture generator reads
 * the same boxes and texture corners as the game (tools/TexGen.java compiles this class).
 * <p>
 * Units are the model's (1/16 block at scale 1); up is -y and the ant faces -z, as in AntModel. A part hangs from the
 * head, the thorax or the gaster and turns with it.
 */
public final class CostumeParts {
    /** The costumes, by the names of the species look's "costume". */
    public static final String[] NAMES = {"cow", "chicken", "sheep", "baker", "bookworm", "party", "pirate", "pig", "rabbit", "fisher",
            "carpenter", "leafcutter", "weaver", "dye"};

    /** What a companion wears or turns into, each a set of parts like a costume's (and a texture of its own). */
    public static final String[] WEAR = {"wear_pirate", "wear_explorer", "wear_miner", "wear_crown", "wear_chef", "wear_flower", "wear_backpack",
            "wear_party", "wear_plates", "wear_helm", "wear_bindle", "wear_jumping", "wear_wizard", "wear_cowboy", "wear_top_hat", "wear_viking",
            "wear_winter", "wear_propeller", "wear_straw", "wear_detective", "wear_jester", "wear_halo", "wear_halo_glow"};

    /** A suit of Ant Plates over the thorax and the gaster. */
    public static final String PLATES = "wear_plates";

    /** The helm of a suit of plates: a hat, the ant's own or one it was given, is worn in its place. */
    public static final String HELM = "wear_helm";

    /** The wears whose texture also paints the thorax, head or legs, and those that paint the gaster (TexGen's wears). */
    public static final Set<String> PAINTS_BODY = Set.of("wear_pirate", "wear_backpack", "wear_bindle", "wear_jumping");
    public static final Set<String> PAINTS_GASTER = Set.of("wear_jumping");

    /** How far a plate stands off the shell under it. */
    private static final float PLATE = 0.45F;
    /** How far the dye tray stands over the back: its top is not level with the hump's. */
    private static final float TRAY_LIFT = 0.1F;
    /** How far over the head a carried leaf's lower edge is. */
    private static final float LEAF_CLEAR = 0.7F;

    public enum Anchor {
        HEAD, BODY, GASTER
    }

    /** The sizes of one caste's head, thorax and gaster (AntModel.Shape's numbers). */
    public record Dims(float thoraxW, float thoraxH, float thoraxL, float headW, float headH, float headL, float gasterW, float gasterH,
                       float gasterL) {}

    /**
     * One box.
     *
     * @param name  what it is: the texture generator paints by it
     * @param grow  how far the box is inflated; a shell (see {@link #shell}) has only this
     * @param u     its corner in the costume's texture, the layout of a model box
     */
    public record Part(String name, Anchor anchor, float pivotX, float pivotY, float pivotZ, float pitch, float yaw, float roll,
                       float x, float y, float z, float w, float h, float d, float grow, int u, int v) {
        Part at(int u, int v) {
            return new Part(name, anchor, pivotX, pivotY, pivotZ, pitch, yaw, roll, x, y, z, w, h, d, grow, u, v);
        }
    }

    // Free corners of the ant skin's layout (128 x 64): two regions no model box of any caste reaches.
    private static final int[][] REGIONS = {{14, 43, 64, 64}, {106, 28, 128, 64}};
    /** A wear that paints nothing on the ant has the whole texture for its parts. */
    private static final int[][] WHOLE = {{0, 0, 128, 64}};

    /** The parts of a costume for one caste, each with its place in the texture. */
    public static List<Part> parts(String costume, Dims s) {
        List<Part> parts = new ArrayList<>();
        float top = -s.headH() / 2 - 0.5F;
        float crown = -s.headL() * 0.5F;
        // Hats grow with the head: a soldier's is half again a worker's.
        float k = Math.min(1.5F, s.headW() / 5.2F);
        switch (costume) {
            case "cow" -> {
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("horn", Anchor.HEAD, side * s.headW() * 0.36F, top + 0.2F, crown, 0, 0, side * 0.35F, -0.5F, -1.9F, -0.5F, 1, 1.9F, 1));
                    parts.add(box("ear", Anchor.HEAD, side * s.headW() / 2, top + 1.2F, -s.headL() * 0.32F, 0, 0, side * 0.3F,
                            side > 0 ? 0 : -1.5F, -0.4F, -0.7F, 1.5F, 0.8F, 1.4F));
                }
                parts.add(box("bell", Anchor.BODY, 0, s.thoraxH() / 2 - 0.2F, -s.thoraxL() / 2 + 0.7F, 0, 0, 0, -0.7F, 0, -0.7F, 1.4F, 1.4F, 1.4F));
            }
            case "chicken" -> {
                parts.add(box("comb", Anchor.HEAD, 0, top, -s.headL() * 0.55F, 0, 0, 0, -0.4F, -1.7F, -1.5F, 0.8F, 1.7F, 3));
                parts.add(box("wattle", Anchor.HEAD, 0, s.headH() / 2 - 0.5F, -s.headL() + 0.4F, 0, 0, 0, -0.5F, 0, -0.5F, 1, 1.4F, 1));
                parts.add(box("beak", Anchor.HEAD, 0, s.headH() / 2 - 2.0F, -s.headL(), 0.15F, 0, 0, -0.8F, -0.5F, -1.5F, 1.6F, 1, 1.5F));
                float fan = s.gasterW() * 0.7F;
                parts.add(box("tail", Anchor.GASTER, 0, -s.gasterH() / 2 + 0.8F, s.gasterL() - 0.4F, -0.85F, 0, 0, -fan / 2, -3.4F, 0, fan, 3.4F, 0.6F));
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("tail_side", Anchor.GASTER, side * s.gasterW() * 0.32F, -s.gasterH() / 2 + 1.2F, s.gasterL() - 0.6F, -0.7F, 0,
                            side * 0.45F, -0.9F, -2.6F, 0, 1.8F, 2.6F, 0.5F));
                }
            }
            case "sheep" -> {
                parts.add(shell("wool_thorax", Anchor.BODY, -s.thoraxW() / 2, -s.thoraxH() / 2, -s.thoraxL() / 2, s.thoraxW(), s.thoraxH(), s.thoraxL(),
                        0.95F, 0, 0));
                parts.add(shell("wool_gaster", Anchor.GASTER, -s.gasterW() / 2, -s.gasterH() / 2, 0, s.gasterW(), s.gasterH(), s.gasterL(), 0.9F, 0, 20));
                parts.add(box("wool_cap", Anchor.HEAD, 0, top, crown, 0, 0, 0, -s.headW() * 0.38F, -1.1F, -s.headL() * 0.3F, s.headW() * 0.76F, 1.1F,
                        s.headL() * 0.6F));
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("ear", Anchor.HEAD, side * s.headW() / 2, top + 1.5F, -s.headL() * 0.35F, 0, 0, side * 0.45F,
                            side > 0 ? 0 : -1.6F, -0.4F, -0.7F, 1.6F, 0.8F, 1.4F));
                }
            }
            case "baker" -> {
                parts.add(box("toque_band", Anchor.HEAD, 0, top, crown, 0, 0, 0, -s.headW() * 0.4F, -1.3F, -s.headL() * 0.36F, s.headW() * 0.8F, 1.3F,
                        s.headL() * 0.72F));
                parts.add(box("toque_puff", Anchor.HEAD, 0, top - 1.2F, crown, -0.08F, 0, 0.06F, -s.headW() * 0.5F, -2.4F, -s.headL() * 0.45F, s.headW(),
                        2.4F, s.headL() * 0.9F));
            }
            case "bookworm" -> {
                float lens = s.headW() * 0.42F - 0.3F;
                float eyeY = -0.5F - s.headH() * 0.14F;
                parts.add(box("lens", Anchor.HEAD, 0, eyeY, -s.headL(), 0, 0, 0, -s.headW() * 0.42F, -0.9F, -0.35F, lens, 1.8F, 0.35F));
                parts.add(box("lens", Anchor.HEAD, 0, eyeY, -s.headL(), 0, 0, 0, 0.3F, -0.9F, -0.35F, lens, 1.8F, 0.35F));
                parts.add(box("bridge", Anchor.HEAD, 0, eyeY, -s.headL(), 0, 0, 0, -0.3F, -0.35F, -0.35F, 0.6F, 0.5F, 0.35F));
                parts.add(box("book_red", Anchor.BODY, 0, -s.thoraxH() / 2, -s.thoraxL() * 0.2F, 0, 0.12F, 0, -s.thoraxW() * 0.48F, -1.0F,
                        -s.thoraxL() * 0.26F, s.thoraxW() * 0.96F, 1.0F, s.thoraxL() * 0.52F));
                parts.add(box("book_blue", Anchor.BODY, 0, -s.thoraxH() / 2 - 1.0F, -s.thoraxL() * 0.2F, 0, -0.2F, 0, -s.thoraxW() * 0.38F, -0.8F,
                        -s.thoraxL() * 0.2F, s.thoraxW() * 0.76F, 0.8F, s.thoraxL() * 0.4F));
            }
            case "party" -> {
                parts.add(box("hat_low", Anchor.HEAD, 0, top, crown, 0, 0, 0, -1.3F * k, -1.2F * k, -1.3F * k, 2.6F * k, 1.2F * k, 2.6F * k));
                parts.add(box("hat_mid", Anchor.HEAD, 0, top - 1.2F * k, crown, 0, 0, 0, -0.9F * k, -1.2F * k, -0.9F * k, 1.8F * k, 1.2F * k, 1.8F * k));
                parts.add(box("hat_tip", Anchor.HEAD, 0, top - 2.4F * k, crown, 0, 0, 0, -0.5F * k, -1.1F * k, -0.5F * k, k, 1.1F * k, k));
                parts.add(box("pompom", Anchor.HEAD, 0, top - 3.5F * k, crown, 0, 0.6F, 0, -0.6F * k, -1.0F * k, -0.6F * k, 1.2F * k, k, 1.2F * k));
            }
            case "pirate" -> {
                parts.add(box("hat_brim", Anchor.HEAD, 0, top, crown, 0.06F, 0, 0, -s.headW() / 2 - 0.8F, -0.6F, -s.headL() / 2 - 0.4F, s.headW() + 1.6F,
                        0.6F, s.headL() + 0.8F));
                parts.add(box("hat_crown", Anchor.HEAD, 0, top - 0.5F, crown, 0.06F, 0, 0, -s.headW() * 0.38F, -1.9F, -s.headL() * 0.34F, s.headW() * 0.76F,
                        1.9F, s.headL() * 0.68F));
            }
            case "pig" -> {
                parts.add(box("snout", Anchor.HEAD, 0, 0.3F, -s.headL(), 0, 0, 0, -1.3F * k, -0.9F * k, -1.0F, 2.6F * k, 1.8F * k, 1.0F));
                for (int side = -1; side <= 1; side += 2) {
                    // Flop ears: flat, hanging forward over the eyes.
                    parts.add(box("pig_ear", Anchor.HEAD, side * s.headW() * 0.34F, top + 0.2F, -s.headL() * 0.42F, 0.55F, 0, side * 0.3F,
                            -0.9F * k, -0.6F, -1.9F * k, 1.8F * k, 0.6F, 1.9F * k));
                }
                // The tail: a stub that turns up, and the curl on top of it.
                float g = s.gasterW() / 6;
                float stub = 2.8F * g;
                float tailY = -0.4F - (float) Math.sin(0.9) * stub;
                float tailZ = s.gasterL() + 1.2F + (float) Math.cos(0.9) * stub;
                parts.add(box("curl", Anchor.GASTER, 0, -0.4F, s.gasterL() + 1.2F, 0.9F, 0, 0, -0.5F * g, -0.5F * g, 0, g, g, stub));
                parts.add(box("curl", Anchor.GASTER, 0.7F * g, tailY - 0.2F * g, tailZ - 0.3F * g, -0.5F, 0.9F, 0, -0.5F * g, -0.5F * g, -1.6F * g,
                        g, g, 1.6F * g));
            }
            case "rabbit" -> {
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("rabbit_ear", Anchor.HEAD, side * s.headW() * 0.22F, top + 0.2F, crown + 0.6F, -0.18F, 0, side * 0.12F,
                            -0.6F * k, -4.6F * k, -0.4F, 1.2F * k, 4.6F * k, 0.8F));
                }
                parts.add(box("teeth", Anchor.HEAD, 0, s.headH() / 2 - 0.9F, -s.headL(), 0, 0, 0, -0.6F, 0, -0.3F, 1.2F, 1.0F, 0.3F));
                parts.add(box("cottontail", Anchor.GASTER, 0, -s.gasterH() * 0.12F, s.gasterL() + 0.8F, 0, 0, 0, -1.1F, -1.1F, 0, 2.2F, 2.2F, 1.7F));
            }
            case "fisher" -> {
                // A sou'wester: a round crown and a brim that runs long and low over the neck.
                parts.add(box("rain_crown", Anchor.HEAD, 0, top, crown, 0, 0, 0, -s.headW() * 0.4F, -1.6F, -s.headL() * 0.36F, s.headW() * 0.8F, 1.6F,
                        s.headL() * 0.72F));
                parts.add(box("rain_brim", Anchor.HEAD, 0, top + 0.1F, crown, -0.14F, 0, 0, -s.headW() / 2 - 0.6F, -0.5F, -s.headL() * 0.5F - 0.5F,
                        s.headW() + 1.2F, 0.5F, s.headL() + 2.2F));
                // The rod over the right shoulder, its line and float behind.
                float reach = s.thoraxL() * 1.1F;
                float rodX = s.thoraxW() / 2 + 0.3F;
                float rodY = -s.thoraxH() / 2 + 0.3F;
                float tipY = rodY - (float) Math.sin(0.55) * reach;
                float tipZ = 0.5F + (float) Math.cos(0.55) * reach;
                // Long in x and turned to point back and up: a box long in z would not fit the texture's free corners.
                parts.add(box("rod", Anchor.BODY, rodX, rodY, 0.5F, 0, 0.55F - (float) Math.PI / 2, -(float) Math.PI / 2,
                        -2.2F, -0.3F, -0.3F, reach + 2.2F, 0.6F, 0.6F));
                parts.add(box("line", Anchor.BODY, rodX, tipY, tipZ, 0, 0, 0, -0.1F, 0, -0.1F, 0.2F, 1.4F, 0.2F));
                parts.add(box("float", Anchor.BODY, rodX, tipY + 1.4F, tipZ, 0, 0, 0, -0.6F, 0, -0.6F, 1.2F, 1.4F, 1.2F));
            }
            case "carpenter" -> {
                // A hard hat with a peak and a ridge, a pencil tucked under its rim, and a saw laid along the back.
                parts.add(box("helmet", Anchor.HEAD, 0, top + 0.1F, crown, 0.04F, 0, 0, -s.headW() * 0.46F, -1.8F, -s.headL() * 0.42F, s.headW() * 0.92F,
                        1.8F, s.headL() * 0.84F));
                parts.add(box("helmet_peak", Anchor.HEAD, 0, top + 0.1F, crown - s.headL() * 0.42F, 0.12F, 0, 0, -s.headW() * 0.4F, -0.5F, -1.3F,
                        s.headW() * 0.8F, 0.5F, 1.3F));
                parts.add(box("helmet_ridge", Anchor.HEAD, 0, top - 1.7F, crown, 0.04F, 0, 0, -0.6F, -0.7F, -s.headL() * 0.36F, 1.2F, 0.7F,
                        s.headL() * 0.72F));
                parts.add(box("pencil", Anchor.HEAD, s.headW() / 2 + 0.1F, top + 1.5F, crown + 0.4F, 0.25F, -0.12F, 0, 0, -0.5F, -2.4F, 1, 1, 4.8F));
                // The saw rises to the rear, over the hump.
                float back = -s.thoraxH() / 2 - 0.3F;
                float sawZ = -s.thoraxL() * 0.12F;
                parts.add(box("saw_blade", Anchor.BODY, 0.2F, back, sawZ, 0.25F, 0.1F, 0, -1, -0.5F, 0, 2, 0.5F, Math.round(s.thoraxL() * 0.72F)));
                parts.add(box("saw_handle", Anchor.BODY, 0.2F, back, sawZ, 0.25F, 0.1F, 0, -1.5F, -1.0F, -2, 3, 1, 2));
            }
            case "leafcutter" -> {
                // A cut piece of leaf held up in the jaws: its stalk rises in front of the face and the blade stands over the
                // head like a sail, clear of the ant all round and a little askew. A tiny ant rides on it.
                float turn = 0.3F;
                float tilt = 0.1F;
                float py = top - LEAF_CLEAR;
                float pz = -s.headL() - 0.8F;
                float thick = 0.6F;
                float tall = 6.5F * k;
                float reach = s.headL() + 3.0F;
                float jaws = s.headH() / 2 - 1.4F;
                parts.add(box("leaf_stem", Anchor.HEAD, 0, py, pz, 0, turn, tilt, -thick / 2, 0, -0.4F, thick, jaws - py, 0.8F));
                // The blade, front to rear: a round lobe, the tall middle, and two steps to its point.
                float[][] blade = {{-2.0F, -0.2F, 0.62F, 0.14F}, {-0.2F, reach * 0.45F, 1.0F, 0}, {reach * 0.45F, reach * 0.78F, 0.92F, 0.2F},
                        {reach * 0.78F, reach, 0.78F, 0.42F}};
                String[] names = {"leaf_front", "leaf", "leaf_tail", "leaf_tip"};
                for (int i = 0; i < blade.length; i++) {
                    parts.add(box(names[i], Anchor.HEAD, 0, py, pz, 0, turn, tilt, -thick / 2, -tall * blade[i][2], blade[i][0], thick,
                            tall * (blade[i][2] - blade[i][3]), blade[i][1] - blade[i][0]));
                }
                parts.add(box("rider", Anchor.HEAD, 0, py, pz, 0, turn, tilt, -0.55F, -tall - 1.0F, reach * 0.2F, 1.1F, 1.0F, 2.2F));
                parts.add(box("rider_head", Anchor.HEAD, 0, py, pz, 0, turn, tilt, -0.65F, -tall - 1.3F, reach * 0.2F - 1.2F, 1.3F, 1.3F, 1.3F));
                // The spines of its back, two pairs.
                for (int i = 0; i < 2; i++) {
                    for (int side = -1; side <= 1; side += 2) {
                        parts.add(box("thorn", Anchor.BODY, side * s.thoraxW() * 0.3F, -s.thoraxH() / 2 + 0.2F, -s.thoraxL() * 0.24F + i * s.thoraxL() * 0.3F,
                                -0.3F, 0, side * 0.5F, -0.4F, -1.8F, -0.4F, 0.8F, 1.8F, 0.8F));
                    }
                }
            }
            case "weaver" -> {
                // A knitted cap with a folded brim and a pompom, a scarf with its end flying, a ball of silk with two needles in it.
                parts.add(box("cap_brim", Anchor.HEAD, 0, top + 0.2F, crown, 0.04F, 0, 0, -s.headW() / 2 - 0.2F, -0.9F, -s.headL() * 0.45F - 0.2F,
                        s.headW() + 0.4F, 0.9F, s.headL() * 0.9F + 0.4F));
                parts.add(box("cap", Anchor.HEAD, 0, top - 0.6F, crown, 0.04F, 0, 0, -s.headW() * 0.42F, -1.4F, -s.headL() * 0.38F, s.headW() * 0.84F, 1.4F,
                        s.headL() * 0.76F));
                parts.add(box("cap_pompom", Anchor.HEAD, 0, top - 1.9F, crown, 0, 0.5F, 0, -0.7F * k, -1.3F * k, -0.7F * k, 1.4F * k, 1.3F * k, 1.4F * k));
                parts.add(box("scarf", Anchor.BODY, 0, 0, -s.thoraxL() / 2 + 0.6F, 0, 0, 0, -s.thoraxW() / 2 - 0.55F, -s.thoraxH() / 2 - 0.55F, -0.9F,
                        s.thoraxW() + 1.1F, s.thoraxH() + 1.1F, 1.8F));
                parts.add(box("scarf_end", Anchor.BODY, 0.7F, -s.thoraxH() / 2 - 0.4F, -s.thoraxL() / 2 + 1.3F, 0.35F, -0.2F, 0, -0.8F, -0.7F, 0, 1.6F, 0.7F,
                        s.thoraxL() * 0.6F));
                float g = s.gasterW() / 6;
                float ballY = -s.gasterH() / 2 - 0.3F;
                float ballZ = s.gasterL() * 0.45F;
                parts.add(box("silk_ball", Anchor.GASTER, 0, ballY, ballZ, 0, 0.4F, 0, -1.4F * g, -2.8F * g, -1.4F * g, 2.8F * g, 2.8F * g, 2.8F * g));
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("needle", Anchor.GASTER, 0, ballY - 1.6F * g, ballZ, -0.35F, side * 0.55F, 0, -0.3F, -0.3F, -3.4F * g, 0.6F, 0.6F,
                            6.8F * g));
                }
            }
            case "dye" -> {
                // A tray on the back with a cake of each of the sixteen dyes: four by four, a cake a texel, for every caste.
                parts.add(box("dye_tray", Anchor.BODY, 0, -s.thoraxH() / 2 - TRAY_LIFT, -s.thoraxL() / 2 + 0.9F, 0, 0, 0, -2, -1, 0, 4, 1, 4));
            }
            case "wear_pirate" -> {
                parts.addAll(parts("pirate", s));
                // A patch over the right eye.
                parts.add(box("patch", Anchor.HEAD, s.headW() * 0.27F, -0.5F - s.headH() * 0.14F, -s.headL(), 0, 0, 0, -0.9F * k, -0.8F * k, -0.3F,
                        1.8F * k, 1.7F * k, 0.3F));
            }
            case "wear_explorer" -> {
                // A sun helmet: a wide flat brim, a domed crown with a button on top.
                parts.add(box("sun_brim", Anchor.HEAD, 0, top, crown, 0.05F, 0, 0, -s.headW() / 2 - 1.2F, -0.5F, -s.headL() / 2 - 1.0F,
                        s.headW() + 2.4F, 0.5F, s.headL() + 2.0F));
                parts.add(box("sun_crown", Anchor.HEAD, 0, top - 0.4F, crown, 0.05F, 0, 0, -s.headW() * 0.38F, -1.6F, -s.headL() * 0.38F,
                        s.headW() * 0.76F, 1.6F, s.headL() * 0.76F));
                parts.add(box("sun_top", Anchor.HEAD, 0, top - 1.9F, crown, 0.05F, 0, 0, -s.headW() * 0.24F, -0.8F, -s.headL() * 0.24F,
                        s.headW() * 0.48F, 0.8F, s.headL() * 0.48F));
            }
            case "wear_miner" -> {
                parts.add(box("hard_hat", Anchor.HEAD, 0, top + 0.1F, crown, 0.04F, 0, 0, -s.headW() * 0.46F, -1.7F, -s.headL() * 0.42F, s.headW() * 0.92F,
                        1.7F, s.headL() * 0.84F));
                parts.add(box("hard_peak", Anchor.HEAD, 0, top + 0.1F, crown - s.headL() * 0.42F, 0.12F, 0, 0, -s.headW() * 0.4F, -0.5F, -1.2F,
                        s.headW() * 0.8F, 0.5F, 1.2F));
                parts.add(box("hard_ridge", Anchor.HEAD, 0, top - 1.5F, crown, 0.04F, 0, 0, -0.6F, -0.7F, -s.headL() * 0.36F, 1.2F, 0.7F, s.headL() * 0.72F));
                parts.add(box("lamp", Anchor.HEAD, 0, top - 0.7F, crown - s.headL() * 0.42F, 0.04F, 0, 0, -0.9F, -0.9F, -0.9F, 1.8F, 1.8F, 0.9F));
            }
            case "wear_crown" -> {
                parts.add(box("crown_band", Anchor.HEAD, 0, top + 0.1F, crown, 0.06F, 0, 0, -s.headW() * 0.34F, -2.4F, -s.headL() * 0.32F, s.headW() * 0.68F,
                        2.4F, s.headL() * 0.64F));
                parts.add(box("crown_velvet", Anchor.HEAD, 0, top, crown, 0.06F, 0, 0, -s.headW() * 0.27F, -1.4F, -s.headL() * 0.25F, s.headW() * 0.54F,
                        1.4F, s.headL() * 0.5F));
                parts.add(box("jewel", Anchor.HEAD, 0, top - 0.9F, crown - s.headL() * 0.32F, 0.06F, 0, 0.785F, -0.5F, -0.5F, -0.35F, 1, 1, 0.5F));
            }
            case "wear_chef" -> parts.addAll(parts("baker", s));
            case "wear_party" -> parts.addAll(parts("party", s));
            case "wear_flower" -> {
                float ringW = s.headW() * 0.44F;
                float ringD = s.headL() * 0.42F;
                parts.add(box("vine", Anchor.HEAD, 0, top + 0.2F, crown, 0.05F, 0, 0, -ringW, -0.7F, -ringD, ringW * 2, 0.7F, ringD * 2));
                // Blossoms round the ring, each turned its own way.
                float[][] spots = {{0, -1}, {-1, -0.45F}, {1, -0.45F}, {-0.8F, 0.75F}, {0.8F, 0.75F}};
                for (int i = 0; i < spots.length; i++) {
                    parts.add(box("bloom" + i % 3, Anchor.HEAD, spots[i][0] * ringW, top - 0.3F, crown + spots[i][1] * ringD, 0, 0.4F + i * 0.7F, 0,
                            -0.8F * k, -0.9F, -0.8F * k, 1.6F * k, 0.9F, 1.6F * k));
                }
            }
            case "wear_backpack" -> {
                float w = s.thoraxW() * 1.05F;
                float back = -s.thoraxH() / 2;
                parts.add(box("pack", Anchor.BODY, 0, back, 0.4F, -0.08F, 0, 0, -w / 2, -3.2F, -2, w, 3.2F, 4));
                parts.add(box("flap", Anchor.BODY, 0, back - 3.1F, 0.4F, -0.08F, 0, 0, -w / 2 - 0.2F, -0.7F, -2.2F, w + 0.4F, 1.1F, 4.4F));
                parts.add(box("bedroll", Anchor.BODY, 0, back - 4.4F, 0.6F, -0.08F, 0, 0, -w / 2 - 0.9F, -0.8F, -0.8F, w + 1.8F, 1.6F, 1.6F));
                parts.add(box("pocket", Anchor.BODY, 0, back, 2.4F, -0.08F, 0, 0, -w * 0.3F, -2.2F, 0, w * 0.6F, 1.6F, 0.8F));
            }
            case "wear_helm" -> {
                // The plates' helm, worn unless a hat is: domed, and it leaves the face and the feelers free.
                float helmW = s.headW() + 0.8F;
                float helmFront = -s.headL() + 1.8F;
                float helmSplit = -s.headL() * 0.5F;
                parts.add(box("helm_neck", Anchor.HEAD, 0, top, 0, 0, 0, 0, -helmW / 2, -PLATE, helmSplit, helmW, s.headH() * 0.62F + PLATE,
                        -helmSplit + 0.2F));
                parts.add(box("helm_brow", Anchor.HEAD, 0, top, 0, 0, 0, 0, -helmW / 2 + 0.15F, -PLATE + 0.05F, helmFront, helmW - 0.3F,
                        s.headH() * 0.26F + PLATE, helmSplit - helmFront + 0.1F));
                parts.add(box("helm_dome", Anchor.HEAD, 0, top, 0, 0, 0, 0, -helmW * 0.28F, -PLATE - 0.55F, helmFront + 0.5F, helmW * 0.56F, 0.7F,
                        -helmFront - 0.7F));
            }
            case "wear_plates" -> {
                // A suit of overlapping chitin lames, like a pill bug's: one over the thorax, one over its hump, three down the
                // gaster. Spines and fins are painted for some tiers only.
                float back = -s.thoraxH() / 2;
                float lameW = s.thoraxW() + 0.9F;
                parts.add(box("lame_thorax", Anchor.BODY, 0, back, -s.thoraxL() / 2, 0, 0, 0, -lameW / 2, -PLATE, 0.6F, lameW,
                        s.thoraxH() * 0.5F + PLATE, s.thoraxL() - 4.0F));
                parts.add(box("lame_hump", Anchor.BODY, 0, back - 1, s.thoraxL() / 2 - 3.5F, 0, 0, 0, -lameW / 2 + 0.2F, -PLATE, -0.25F, lameW - 0.4F,
                        s.thoraxH() * 0.4F + 1 + PLATE, 3.5F));
                for (int i = 0; i < 3; i++) {
                    float w = s.gasterW() + 1.5F - i * 0.25F;
                    float from = i * s.gasterL() / 3 - (i == 0 ? 0.5F : 0.15F);
                    // Each lifts a little to the rear, over the next one's front.
                    parts.add(box("lame_gaster", Anchor.GASTER, 0, -s.gasterH() / 2 - 0.4F, from, 0.05F, 0, 0, -w / 2, -PLATE, 0, w,
                            s.gasterH() * (0.5F - i * 0.05F) + 0.4F + PLATE, s.gasterL() / 3 + (i == 2 ? 0.4F : 0.75F)));
                }
                for (int i = 0; i < 2; i++) {
                    parts.add(box("plate_spine", Anchor.BODY, 0, back - PLATE - i, -s.thoraxL() * 0.2F + i * s.thoraxL() * 0.44F, -0.4F, 0, 0,
                            -0.5F, -1.9F, -0.5F, 1, 1.9F, 1));
                }
                for (int side = -1; side <= 1; side += 2) {
                    // Two fins swept back from the hump, like wing cases half open.
                    parts.add(box("plate_fin", Anchor.BODY, side * s.thoraxW() * 0.36F, back - 1 - PLATE, s.thoraxL() / 2 - 2.4F, 0.18F, side * 0.2F,
                            side * 0.4F, -0.3F, -2.0F, 0, 0.6F, 2.0F, s.thoraxL() * 0.5F));
                }
            }
            case "wear_bindle" -> {
                float eyeY = -0.5F - s.headH() * 0.12F;
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("sad_eye", Anchor.HEAD, side * s.headW() * 0.26F, eyeY, -s.headL(), 0, 0, 0, -0.9F * k, -0.9F * k, -0.35F, 1.8F * k,
                            1.8F * k, 0.35F));
                    // Brows that rise to the middle.
                    parts.add(box("brow", Anchor.HEAD, side * s.headW() * 0.26F, eyeY - 1.3F * k, -s.headL(), 0, 0, side * 0.45F, -1.0F * k, -0.3F, -0.45F,
                            2.0F * k, 0.6F, 0.45F));
                }
                parts.add(box("tear", Anchor.HEAD, -s.headW() * 0.26F, eyeY + 0.9F * k, -s.headL(), 0, 0, 0, -0.35F, 0, -0.5F, 0.7F, 1.1F, 0.5F));
                // The stick over the right shoulder, and the spotted cloth knotted to its end.
                float reach = s.thoraxL() * 0.95F;
                float rodX = s.thoraxW() / 2 + 0.4F;
                float rodY = -s.thoraxH() / 2 + 0.2F;
                float tipY = rodY - (float) Math.sin(0.62) * reach;
                float tipZ = 0.5F + (float) Math.cos(0.62) * reach;
                parts.add(box("stick", Anchor.BODY, rodX, rodY, 0.5F, 0, 0.62F - (float) Math.PI / 2, -(float) Math.PI / 2, -3.2F, -0.35F, -0.35F,
                        reach + 3.8F, 0.7F, 0.7F));
                parts.add(box("knot", Anchor.BODY, rodX, tipY, tipZ, 0, 0.5F, 0, -0.8F, -0.6F, -0.8F, 1.6F, 1.1F, 1.6F));
                parts.add(box("cloth", Anchor.BODY, rodX, tipY + 0.3F, tipZ, 0, 0.5F, 0, -1.9F, 0, -1.9F, 3.8F, 3.4F, 3.8F));
            }
            case "wear_jumping" -> {
                float eyeY = -0.5F - s.headH() * 0.06F;
                for (int side = -1; side <= 1; side += 2) {
                    // Two big eyes in front, two small ones beside them, fluff over them and soft feelers under them.
                    parts.add(box("big_eye", Anchor.HEAD, side * s.headW() * 0.27F, eyeY, -s.headL(), 0, 0, 0, -1.0F * k, -1.2F * k, -0.7F, 2.0F * k,
                            2.2F * k, 0.8F));
                    parts.add(box("small_eye", Anchor.HEAD, side * s.headW() * 0.5F, eyeY - 0.7F * k, -s.headL() * 0.84F, 0, 0, 0, -0.55F * k, -0.6F * k,
                            -0.6F, 1.1F * k, 1.2F * k, 1.2F));
                    parts.add(box("tuft", Anchor.HEAD, side * s.headW() * 0.3F, top + 0.2F, -s.headL() * 0.62F, 0.25F, 0, side * 0.3F, -0.7F, -1.3F,
                            -0.5F, 1.4F, 1.3F, 1.0F));
                    parts.add(box("palp", Anchor.HEAD, side * 0.9F, s.headH() / 2 - 1.2F, -s.headL(), 0.5F, 0, 0, -0.6F, 0, -0.9F, 1.2F, 1.6F, 1.1F));
                }
            }
            default -> {
                if (!moreHats(parts, costume, s)) {
                    throw new IllegalArgumentException("No such costume: " + costume);
                }
            }
        }
        return pack(parts, costume);
    }

    // --- More hats ---

    /** The second set of hats: none paints the ant, so each has its whole texture for its parts. */
    public static final Set<String> MORE_HATS = Set.of("wear_wizard", "wear_cowboy", "wear_top_hat", "wear_viking", "wear_winter",
            "wear_propeller", "wear_straw", "wear_detective", "wear_jester", "wear_halo", "wear_halo_glow");

    /** The halo's ring, and the light round it: a wear of its own, drawn as a veil of light over the ring. */
    public static final String HALO = "wear_halo";
    public static final String HALO_GLOW = "wear_halo_glow";
    /** The cap with a propeller, and the part of it that turns. */
    public static final String PROPELLER_CAP = "wear_propeller";
    public static final String PROPELLER = "propeller";

    /** How far behind the face these hats start: the feelers rise in front of that line, whatever the ant does. */
    private static final float FEELER_CLEAR = 1.5F;
    /** How thick a brim is. */
    private static final float BRIM = 0.6F;
    /** How far the halo's light stands off its ring. */
    private static final float HALO_LIGHT = 0.4F;

    /** The parts of one of the second set of hats, or false for another costume. Boxes have whole sizes: a texel a unit. */
    private static boolean moreHats(List<Part> parts, String costume, Dims s) {
        float top = -s.headH() / 2 - 0.5F;
        float k = Math.min(1.5F, s.headW() / 5.2F);
        // The crown's width and depth, and the height of one of its steps.
        int cw = Math.round(s.headW() * 0.8F);
        int cd = Math.round(s.headL() - FEELER_CLEAR);
        int tall = Math.round(2 * k);
        float front = -s.headL() + FEELER_CLEAR;
        float mid = front + cd / 2F;
        // A bill, or the front of a brim, fits between the feelers' roots.
        int gap = (int) Math.floor(2 * (s.headW() * 0.3F - 0.5F));
        switch (costume) {
            case "wear_wizard" -> {
                // A brim, and a cone that leans back with its point drooping behind.
                parts.add(seat("wiz_brim", top, mid, cw + tall + 1, BRIM, cd));
                parts.add(seat("wiz_brim_front", top, front - 0.5F, gap, BRIM, 1));
                int base = Math.min(cw, cd) - 1;
                int middle = Math.max(1, Math.round(base * 0.67F));
                int bend = Math.max(1, Math.round(base * 0.4F));
                float y = top - BRIM;
                parts.add(seat("wiz_cone", y, mid, base, tall, base));
                parts.add(seat("wiz_cone_mid", y - tall, mid, middle, tall, middle));
                float lean = -0.55F;
                float sway = 0.2F;
                float bendY = y - 2 * tall + 0.3F;
                parts.add(box("wiz_bend", Anchor.HEAD, 0, bendY, mid, lean, 0, sway, -bend / 2F, -tall, -bend / 2F, bend, tall, bend));
                float up = tall - 0.3F;
                parts.add(box("wiz_tip", Anchor.HEAD, up * (float) (Math.cos(lean) * Math.sin(sway)), bendY - up * (float) (Math.cos(lean) * Math.cos(sway)),
                        mid - up * (float) Math.sin(lean), -1.9F, 0, sway, -0.5F, -tall, -0.5F, 1, tall, 1));
            }
            case "wear_cowboy" -> {
                // A brim rolled up at both sides and a crown pinched along its top.
                parts.add(seat("cow_brim", top, mid, cw + 2, BRIM, cd));
                parts.add(seat("cow_brim_front", top, front - 0.5F, gap, BRIM, 1));
                parts.add(seat("cow_crown", top - BRIM, mid, cw - 1, tall, cd - 1));
                int ridge = Math.max(1, (cw - 1) / 2);
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("cow_curl", Anchor.HEAD, side * (cw + 2) / 2F, top, mid, 0, 0, -side * 0.7F, side > 0 ? 0 : -tall, -BRIM, -cd / 2F,
                            tall, BRIM, cd));
                    parts.add(box("cow_ridge", Anchor.HEAD, side * ((cw - 1) / 2F - ridge / 2F), top - BRIM - tall, mid, 0, 0, 0, -ridge / 2F, -1,
                            -(cd - 1) / 2F, ridge, 1, cd - 1));
                }
            }
            case "wear_top_hat" -> {
                // A tall crown that widens to its lid, on a narrow brim.
                parts.add(seat("top_brim", top, mid, cw + 1, BRIM, cd));
                parts.add(seat("top_brim_front", top, front - 0.5F, gap, BRIM, 1));
                parts.add(seat("top_crown", top - BRIM, mid, cw - 1, 2 * tall, cd - 1));
                parts.add(seat("top_lid", top - BRIM - 2 * tall, mid, cw, 1, cd));
            }
            case "wear_viking" -> {
                // An iron cap with a nose guard that comes forward between the feelers, and a horn at each side.
                parts.add(seat("vik_cap", top, mid, cw + 1, tall, cd));
                parts.add(seat("vik_dome", top - tall, mid, cw - 1, 1, cd - 2));
                int bar = Math.round(k);
                float face = -s.headL() - 0.5F;
                parts.add(box("vik_bridge", Anchor.HEAD, 0, top, face, 0, 0, 0, -bar / 2F, -1, 0, bar, 1, 2));
                parts.add(box("vik_nose", Anchor.HEAD, 0, top, face, 0, 0, 0, -bar / 2F, 0, 0, bar, Math.round(s.headH() * 0.4F), 0.5F));
                int thick = Math.round(1.6F * k + 0.3F);
                int horn = tall + 1;
                float rise = 0.6F;
                float hornY = top - tall * 0.5F;
                float reach = horn - 0.5F;
                for (int side = -1; side <= 1; side += 2) {
                    float x = side * (cw + 1) / 2F;
                    parts.add(box("vik_horn" + (side < 0 ? "_l" : "_r"), Anchor.HEAD, x, hornY, mid, 0, 0, -side * rise, side > 0 ? -0.5F : -reach, -thick / 2F, -thick / 2F,
                            horn, thick, thick));
                    parts.add(box("vik_horn_tip" + (side < 0 ? "_l" : "_r"), Anchor.HEAD, x + side * reach * (float) Math.cos(rise), hornY - reach * (float) Math.sin(rise), mid,
                            0, 0, -side * 1.4F, side > 0 ? -0.5F : -horn + 0.5F, -(thick - 1) / 2F, -(thick - 1) / 2F, horn, thick - 1, thick - 1));
                }
            }
            case "wear_winter" -> {
                // A knitted cap with a thick turned-up cuff and a big pompom. Nothing hangs beside the head: the legs pass there.
                parts.add(seat("win_cuff", top, mid, cw + 2, 1, cd));
                parts.add(seat("win_cap", top - 1, mid, cw + 1, tall, cd - 1));
                parts.add(seat("win_top", top - 1 - tall, mid, cw - 1, 1, cd - 2));
                parts.add(box("win_pom", Anchor.HEAD, 0, top - 1.8F - tall, mid, 0, 0.6F, 0, -tall / 2F, -tall, -tall / 2F, tall, tall, tall));
            }
            case "wear_propeller" -> {
                // A beanie of four coloured panels with a bill, and a propeller on a stalk.
                parts.add(seat("prop_cap", top, mid, cw + 1, tall, cd));
                parts.add(seat("prop_dome", top - tall, mid, cw - 1, 1, cd - 2));
                parts.add(seat("prop_bill", top, front - 1, gap, BRIM, 2));
                float stalk = 1.5F;
                float hub = top - tall - 1 - stalk;
                parts.add(seat("prop_stalk", top - tall - 1, mid, 1, stalk, 1));
                int blades = 2 * Math.round(2.6F * k);
                parts.add(box(PROPELLER, Anchor.HEAD, 0, hub, mid, 0, 0.5F, 0, -blades / 2F, -0.4F, -0.5F, blades, 0.4F, 1));
                parts.add(box("prop_hub", Anchor.HEAD, 0, hub - 0.4F, mid, 0, 0.785F, 0, -0.5F, -0.6F, -0.5F, 1, 0.6F, 1));
            }
            case "wear_straw" -> {
                // A wide, frayed brim and a low crown with a ribbon round it.
                parts.add(seat("straw_brim", top, mid, cw + 2 * tall, 0.5F, cd));
                parts.add(seat("straw_brim_front", top, front - 0.5F, gap, 0.5F, 1));
                parts.add(seat("straw_crown", top - 0.5F, mid, cw - 1, tall, cd - 1));
                parts.add(seat("straw_top", top - 0.5F - tall, mid, cw - 2, 0.6F, cd - 2));
            }
            case "wear_detective" -> {
                // A deerstalker: a bill in front and one behind, the ear flaps tied up over the crown with a bow. The crystals of a
                // mineral ant stand right behind the head, so the rear bill lies on it.
                float capMid = mid - 0.5F;
                parts.add(seat("deer_cap", top, capMid, cw + 1, tall, cd - 1));
                parts.add(seat("deer_top", top - tall, capMid, cw - 1, 1, cd - 3));
                parts.add(box("deer_bill", Anchor.HEAD, 0, top - 0.35F, front + 0.2F, 0.25F, 0, 0, -gap / 2F, -BRIM, -2, gap, BRIM, 2));
                parts.add(seat("deer_bill_back", top, front + cd - 0.5F, cw - 1, BRIM, 1));
                for (int side = -1; side <= 1; side += 2) {
                    parts.add(box("deer_flap", Anchor.HEAD, side * (cw + 1) / 2F, top - 0.4F, capMid, 0, 0, 0, side > 0 ? 0 : -BRIM, -tall,
                            -(cd - 2) / 2F, BRIM, tall, cd - 2));
                }
                parts.add(seat("deer_bow", top - tall - 1, capMid, cw - 2, 1, 1));
            }
            case "wear_jester" -> {
                // Two horns that flop out to the sides, a bell at the end of each.
                parts.add(seat("jest_band", top, mid, cw + 1, 1, cd));
                parts.add(seat("jest_cap", top - 1, mid, cw - 1, 1, cd - 1));
                float out = 0.6F;
                float droop = 2.0F;
                int horn = tall + 1;
                for (int side = -1; side <= 1; side += 2) {
                    String half = side < 0 ? "_l" : "_r";
                    float x = side * ((cw + 1) / 2F - 1);
                    float y = top - 1;
                    parts.add(box("jest_horn" + half, Anchor.HEAD, x, y, mid, 0, 0, side * out, -tall / 2F, -horn, -tall / 2F, tall, horn, tall));
                    x += side * (horn - 0.3F) * (float) Math.sin(out);
                    y -= (horn - 0.3F) * (float) Math.cos(out);
                    parts.add(box("jest_tail" + half, Anchor.HEAD, x, y, mid, 0, 0, side * droop, -(tall - 1) / 2F, -tall, -(tall - 1) / 2F,
                            tall - 1, tall, tall - 1));
                    x += side * tall * (float) Math.sin(droop);
                    y -= tall * (float) Math.cos(droop);
                    float bell = 1.5F * k;
                    parts.add(box("jest_bell", Anchor.HEAD, x, y, mid, 0, 0.5F, 0, -bell / 2, -bell / 2, -bell / 2, bell, bell, bell));
                }
            }
            case HALO, HALO_GLOW -> {
                // A ring over the head: four bars with open corners. Its light is the same bars, a little bigger.
                float grow = costume.equals(HALO_GLOW) ? HALO_LIGHT : 0;
                int bar = 2 * Math.round(1.4F * k) + 1;
                float y = top - 2 * k;
                float thick = 1 + 2 * grow;
                for (int end = -1; end <= 1; end += 2) {
                    float off = end * (bar + 1) / 2F - 0.5F - grow;
                    parts.add(box("halo_bar", Anchor.HEAD, 0, y, mid, 0, 0, 0, -bar / 2F - grow, -1 - grow, off, bar + 2 * grow, thick, thick));
                    parts.add(box("halo_side", Anchor.HEAD, 0, y, mid, 0, 0, 0, off, -1 - grow, -bar / 2F - grow, thick, thick, bar + 2 * grow));
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** A box on the head that stands on height {@code y}, its middle over {@code z}. */
    private static Part seat(String name, float y, float z, float w, float h, float d) {
        return box(name, Anchor.HEAD, 0, y, z, 0, 0, 0, -w / 2, -h, -d / 2, w, h, d);
    }

    private static Part box(String name, Anchor anchor, float pivotX, float pivotY, float pivotZ, float pitch, float yaw, float roll,
                            float x, float y, float z, float w, float h, float d) {
        return new Part(name, anchor, pivotX, pivotY, pivotZ, pitch, yaw, roll, x, y, z, w, h, d, 0, -1, -1);
    }

    /** A copy of one of the model's own boxes, inflated: it takes that box's place in the texture, so a coat is painted there. */
    private static Part shell(String name, Anchor anchor, float x, float y, float z, float w, float h, float d, float grow, int u, int v) {
        return new Part(name, anchor, 0, 0, 0, 0, 0, 0, x, y, z, w, h, d, grow, u, v);
    }

    /** Gives every part without a place one in the free regions: left to right in rows, like shelves. */
    private static List<Part> pack(List<Part> parts, String costume) {
        List<Part> placed = new ArrayList<>();
        // Parts borrowed from another costume are placed afresh.
        parts.replaceAll(part -> part.grow() > 0 ? part : part.at(-1, -1));
        int[][] regions = costume.equals("wear_plates") || costume.equals("wear_helm") || MORE_HATS.contains(costume) ? WHOLE : REGIONS;
        int region = 0;
        int x = regions[0][0];
        int y = regions[0][1];
        int shelf = 0;
        for (Part part : parts) {
            if (part.u() >= 0) {
                placed.add(part);
                continue;
            }
            int width = (int) Math.ceil(2 * (part.w() + part.d()));
            int height = (int) Math.ceil(part.d() + part.h());
            while (true) {
                int[] r = regions[region];
                if (x + width > r[2]) {
                    // Next shelf.
                    x = r[0];
                    y += shelf;
                    shelf = 0;
                }
                if (x + width <= r[2] && y + height <= r[3]) {
                    break;
                }
                if (++region >= regions.length) {
                    throw new IllegalStateException("The " + costume + " costume's parts do not fit the texture: " + part.name());
                }
                x = regions[region][0];
                y = regions[region][1];
                shelf = 0;
            }
            placed.add(part.at(x, y));
            x += width;
            shelf = Math.max(shelf, height);
        }
        return placed;
    }

    private CostumeParts() {}
}
