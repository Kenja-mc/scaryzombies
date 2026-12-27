package net.scaryzombies.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.scaryzombies.ScaryZombiesMod;

/** An eye and a bar in the bottom left corner that show how far away zombies can see you. Full is a sprint in daylight. */
final class VisibilityBar {
    static final Identifier ID = ScaryZombiesMod.id("visibility_bar");
    static final BooleanValue SHOW;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        SHOW = builder.comment("Show how visible you are to zombies, in the bottom left corner.").define("showVisibilityBar", true);
        SPEC = builder.build();
    }

    private static final Identifier EYE = ScaryZombiesMod.id("eye");
    private static final int MARGIN = 5;
    private static final int EYE_WIDTH = 11;
    private static final int EYE_HEIGHT = 7;
    private static final int BAR_WIDTH = 42;
    private static final int BAR_HEIGHT = 5;
    private static final int FRAME = 0xFF000000;
    private static final int EMPTY = 0xFF3A3A3A;
    private static final float GREEN_HUE = 0.33F;

    private static float shown;

    static void render(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.hud.isHidden() || !SHOW.get() || minecraft.gameMode == null || !minecraft.gameMode.canHurtPlayer()) {
            return;
        }
        float visibility = ScaryZombiesMod.clientVisibility / 100.0F;
        float delta = minecraft.getDeltaTracker().getRealtimeDeltaTicks();
        shown = Mth.lerp(Math.min(1.0F, delta * 0.3F), shown, visibility);

        int top = graphics.guiHeight() - MARGIN - EYE_HEIGHT;
        graphics.blitSprite(GuiPipeline.TEXTURED, EYE, MARGIN, top, EYE_WIDTH, EYE_HEIGHT);
        int left = MARGIN + EYE_WIDTH + 3;
        int color = 0xFF000000 | Mth.hsvToRgb(GREEN_HUE * (1.0F - shown), 0.8F, 0.9F);
        graphics.fill(left - 1, top, left + BAR_WIDTH + 1, top + BAR_HEIGHT + 2, FRAME);
        graphics.fill(left, top + 1, left + BAR_WIDTH, top + 1 + BAR_HEIGHT, EMPTY);
        graphics.fill(left, top + 1, left + Math.round(BAR_WIDTH * shown), top + 1 + BAR_HEIGHT, color);
    }

    private VisibilityBar() {
    }
}
