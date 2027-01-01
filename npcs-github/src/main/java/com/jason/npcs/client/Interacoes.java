package com.jason.npcs.client;

import com.jason.npcs.Npc;
import com.jason.npcs.NpcsMod;
import com.jason.npcs.Rede;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.HashMap;
import java.util.Map;

/** Animação do jogador de mãos dadas, abraço e beijo com câmera de cena. */
@Mod.EventBusSubscriber(modid = NpcsMod.ID, value = Dist.CLIENT)
public class Interacoes {
    private static final ResourceLocation CAMADA = new ResourceLocation(NpcsMod.ID, "interacao");
    private static final Map<Integer, String> TOCANDO = new HashMap<>();
    private static int meuNpc = -1, meuTipo;
    private static CameraType cameraAntes;
    private static float direcao, pitchAntes;

    @Mod.EventBusSubscriber(modid = NpcsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Preparo {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                    CAMADA, 1000, p -> new ModifierLayer<IAnimation>()));
        }
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void tick(TickEvent.ClientTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer eu = mc.player;
        if (mc.level == null || eu == null) { fimDaCena(); TOCANDO.clear(); meuNpc = -1; return; }
        Map<Integer, String> querem = new HashMap<>();
        meuNpc = -1; meuTipo = 0;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Npc npc) || npc.interacao() == 0) continue;
            int id = npc.interacao() / 10, tipo = npc.interacao() % 10;
            querem.put(id, tipo == 1 ? "maos_jogador" : tipo == 2 ? "abraco" : "beijo");
            if (id == eu.getId()) { meuNpc = npc.getId(); meuTipo = tipo; }
        }
        // mãos dadas: posiciona o NPC junto do jogador também no cliente, sem atraso
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Npc npc) || npc.interacao() % 10 != 1) continue;
            if (!(mc.level.getEntity(npc.interacao() / 10) instanceof AbstractClientPlayer p)) continue;
            var f = net.minecraft.world.phys.Vec3.directionFromRotation(0, p.yBodyRot);
            double dx = -f.z * 0.85, dz = f.x * 0.85;
            npc.setPos(p.getX() + dx, p.getY(), p.getZ() + dz);
            npc.xo = npc.xOld = p.xo + dx;
            npc.yo = npc.yOld = p.yo;
            npc.zo = npc.zOld = p.zo + dz;
            npc.setYRot(p.yBodyRot);
            npc.yBodyRot = npc.yHeadRot = p.yBodyRot;
            npc.yBodyRotO = npc.yHeadRotO = p.yBodyRotO;
        }
        for (AbstractClientPlayer p : mc.level.players()) {
            String nome = querem.get(p.getId());
            String antes = TOCANDO.get(p.getId());
            if (java.util.Objects.equals(nome, antes)) continue;
            var camada = (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(p).get(CAMADA);
            if (camada == null) continue;
            if (nome == null) { camada.setAnimation(null); TOCANDO.remove(p.getId()); }
            else {
                var anim = PlayerAnimationRegistry.getAnimation(new ResourceLocation(NpcsMod.ID, nome));
                if (anim != null) { camada.setAnimation(new KeyframeAnimationPlayer(anim)); TOCANDO.put(p.getId(), nome); }
            }
        }
        if (meuTipo == 3) {
            if (cameraAntes == null) {
                cameraAntes = mc.options.getCameraType();
                direcao = eu.getYRot();
                pitchAntes = eu.getXRot();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            // câmera de lado; o corpo continua virado para o NPC
            eu.setYRot(direcao + 90);
            eu.setXRot(8);
            eu.yBodyRot = direcao;
        } else fimDaCena();
    }

    private static void fimDaCena() {
        if (cameraAntes == null) return;
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(cameraAntes);
        cameraAntes = null;
        if (mc.player != null) { mc.player.setYRot(direcao); mc.player.setXRot(pitchAntes); }
    }

    @SubscribeEvent
    public static void clique(InputEvent.InteractionKeyMappingTriggered e) {
        if (e.isUseItem() && meuNpc >= 0 && meuTipo == 1) {
            Rede.simples(meuNpc, 10);
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void parado(MovementInputUpdateEvent e) {
        if (meuTipo != 3) return;
        var in = e.getInput();
        in.forwardImpulse = 0; in.leftImpulse = 0; in.jumping = false; in.shiftKeyDown = false;
    }

    // esconde todo o HUD durante a cena
    @SubscribeEvent
    public static void semHud(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre e) {
        if (meuTipo == 3) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void faixas(RenderGuiEvent.Post e) {
        if (meuTipo != 3) return;
        var g = e.getGuiGraphics();
        int l = e.getWindow().getGuiScaledWidth(), a = e.getWindow().getGuiScaledHeight();
        g.fill(0, 0, l, a / 8, 0xFF000000);
        g.fill(0, a - a / 8, l, a, 0xFF000000);
    }
}
