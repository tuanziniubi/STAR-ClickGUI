package dev.prismclickgui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import java.io.IOException;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

public final class PrismClient {
    static final PrismConfig CONFIG = PrismConfig.load(FMLPaths.CONFIGDIR.get().resolve("prismclickgui.json"));
    static final KeyMapping OPEN = new KeyMapping("key.prismclickgui.open", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT, "key.categories.prismclickgui");
    private PrismClient() {}

    @Mod.EventBusSubscriber(modid = PrismMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ClientSetup {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(OPEN); }
        @SubscribeEvent public static void shaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),new ResourceLocation(PrismMod.ID,"glass"),
                    DefaultVertexFormat.POSITION_TEX), loaded -> Glass.shader=loaded);
        }
        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("prism_hud", (gui, graphics, tick, width, height) ->
                    HudRenderer.render(Minecraft.getInstance(), graphics, width, height, CONFIG));
        }
    }

    private static final class LaunchButton extends Button {
        LaunchButton(Screen parent) {
            super(6,Math.max(6,parent.height-36),96,20,Component.literal("Star ClickGUI"),
                    button -> ClickScreen.open(Minecraft.getInstance(),CONFIG,parent),DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(net.minecraft.client.gui.GuiGraphics g,int mx,int my,float delta) {
            String label=getMessage().getString();
            PrismFont.weight(CONFIG.fontWeight);
            g.drawManaged(() -> {
                Paint.round(g,getX(),getY(),getWidth(),getHeight(),4,isHoveredOrFocused()?0xFF444C73:0xED22283E);
                float x=getX()+(getWidth()-PrismFont.width(label,1))/2;
                PrismFont.draw(g,label,x,getY()+5,1,Paint.TEXT);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = PrismMod.ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        private static boolean keyWasDown;

        private static boolean hasMenuEntry(Screen screen) {
            return screen instanceof PauseScreen || screen instanceof TitleScreen;
        }

        private static void open(Minecraft mc, Screen parent) {
            ClickScreen.open(mc, CONFIG, parent);
        }

        @SubscribeEvent public static void mouse(InputEvent.MouseButton.Post event) {
            if (event.getAction()==GLFW.GLFW_PRESS && event.getButton()==GLFW.GLFW_MOUSE_BUTTON_LEFT)
                Activity.click(Minecraft.getInstance());
        }
        @SubscribeEvent(priority=EventPriority.LOWEST) public static void interact(PlayerInteractEvent.RightClickBlock event) {
            Activity.observe(Minecraft.getInstance(),event);
        }
        @SubscribeEvent public static void highlight(net.minecraftforge.client.event.RenderHighlightEvent.Block event) {
            if (!CONFIG.visibleHighlight) return;
            Minecraft mc=Minecraft.getInstance();
            if (mc.level==null || mc.options.hideGui) return;
            var hit=event.getTarget();
            var pos=hit.getBlockPos();
            var state=mc.level.getBlockState(pos);
            var block=state.getBlock();
            if (!(block instanceof net.minecraft.world.level.block.AbstractChestBlock<?> ||
                  block instanceof net.minecraft.world.level.block.BedBlock ||
                  block instanceof net.minecraft.world.level.block.AbstractGlassBlock ||
                  block instanceof net.minecraft.world.level.block.StainedGlassPaneBlock ||
                  block==net.minecraft.world.level.block.Blocks.GLASS_PANE)) return;
            var shape=state.getShape(mc.level,pos);
            if (shape.isEmpty()) return;
            var cam=event.getCamera().getPosition();
            var out=event.getMultiBufferSource().getBuffer(net.minecraft.client.renderer.RenderType.lines());
            for (var box:shape.toAabbs()) net.minecraft.client.renderer.LevelRenderer.renderLineBox(
                    event.getPoseStack(),out,box.inflate(.003).move(pos.getX()-cam.x,pos.getY()-cam.y,pos.getZ()-cam.z),1f,.05f,.05f,1f);
            event.setCanceled(true);
        }
        @SubscribeEvent public static void gameplayKey(InputEvent.Key event) {
            if (event.getAction() != GLFW.GLFW_PRESS || !OPEN.matches(event.getKey(), event.getScanCode())) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null && mc.player != null) {
                keyWasDown = true;
                open(mc, null);
            }
        }

        @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            CONFIG.autosave();
            Minecraft mc = Minecraft.getInstance();
            Activity.tick(mc);
            long window = mc.getWindow().getWindow();
            InputConstants.Key binding = OPEN.getKey();
            boolean down = binding.getType() == InputConstants.Type.KEYSYM
                    && binding.getValue() >= GLFW.GLFW_KEY_SPACE && binding.getValue() <= GLFW.GLFW_KEY_LAST
                    && InputConstants.isKeyDown(window, binding.getValue());
            boolean pressed = down && !keyWasDown;
            keyWasDown = down;
            if (pressed && mc.isWindowActive() && mc.screen == null && mc.player != null) open(mc, null);
        }

        @SubscribeEvent public static void menuKey(ScreenEvent.KeyPressed.Pre event) {
            if (!hasMenuEntry(event.getScreen()) || !OPEN.matches(event.getKeyCode(), event.getScanCode())) return;
            event.setCanceled(true);
            open(Minecraft.getInstance(), event.getScreen());
        }

        @SubscribeEvent public static void menuButton(ScreenEvent.Init.Post event) {
            Screen screen = event.getScreen();
            if (!hasMenuEntry(screen)) return;
            event.addListener(new LaunchButton(screen));
        }
    }
}
