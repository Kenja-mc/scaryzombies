package net.scaryzombies.bench;

import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "scaryzombies_bench", dist = Dist.CLIENT)
public final class FrameRecorder {
    private final PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("frames.csv")));
    private long lastFrame;
    private long lastFlush;

    public FrameRecorder() throws IOException {
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> onFrame());
    }

    private void onFrame() {
        if (Minecraft.getInstance().level == null) {
            lastFrame = 0;
            return;
        }
        long now = System.nanoTime();
        if (lastFrame == 0) {
            var info = RenderSystem.getDevice().getDeviceInfo();
            out.println("gpu," + info.backendName() + " " + info.name());
        } else {
            out.println(System.currentTimeMillis() + "," + (now - lastFrame) / 1000);
        }
        if (now - lastFlush > 500_000_000L) {
            var minecraft = Minecraft.getInstance();
            int rendered = minecraft.gameRenderer.gameRenderState().levelRenderState.lastEntityRenderStateCount;
            out.println("entities," + rendered + "/" + minecraft.level.getEntityCount());
            out.flush();
            lastFlush = now;
        }
        lastFrame = now;
    }
}
