package com.jason.npcs.client;

import com.jason.npcs.Npc;
import com.jason.npcs.NpcsMod;
import com.jason.npcs.Rede;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraftforge.event.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.entity.player.Inventory;
import com.jason.npcs.MenuEquip;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Cliente {
    private static final Map<Integer, List<String>> HISTORICO = new HashMap<>();
    private static Rede.Abrir atual;
    // seleção de área para plantar/construir
    private static String selTipo, selDetalhe;
    private static int selNpc = -1;
    private static BlockPos selPrimeiro;
    private static int selQuantidade = 4;
    private static final Map<Integer, ModifierLayer<IAnimation>> CAMADAS = new HashMap<>();
    private static final Map<Integer, String> ANIM_ATUAL = new HashMap<>();
    private static final Map<Integer, String> BALOES = new HashMap<>();
    private static final Map<Integer, Long> BALAO_ATE = new HashMap<>();

    public static void receberBalao(Rede.Balao m) {
        BALOES.put(m.id(), m.texto());
        BALAO_ATE.put(m.id(), System.currentTimeMillis() + 6000);
    }

    private static final Map<Integer, Integer> GESTO_VISTO = new HashMap<>(), FIXA = new HashMap<>(), COMBO = new HashMap<>();

    private static void tocarAnim(Npc npc, String nome) {
        if (nome.equals(ANIM_ATUAL.get(npc.getId()))) return;
        var anim = PlayerAnimationRegistry.getAnimation(nome.indexOf(':') >= 0 ? new ResourceLocation(nome) : new ResourceLocation(NpcsMod.ID, nome));
        if (anim == null) return;
        CAMADAS.computeIfAbsent(npc.getId(), k -> new ModifierLayer<>()).setAnimation(new KeyframeAnimationPlayer(anim));
        ANIM_ATUAL.put(npc.getId(), nome);
    }

    private static void animar(Npc npc) {
        int id = npc.getId();
        int gesto = npc.gesto();
        Integer antes = GESTO_VISTO.put(id, gesto);
        int preso = FIXA.getOrDefault(id, 0);
        if (preso > 0) FIXA.put(id, preso - 1);
        boolean golpe = npc.swinging && npc.swingTime == 0 && npc.acao() <= 1;
        if (golpe) {
            int n = COMBO.merge(id, 1, Integer::sum) % 3;
            ANIM_ATUAL.remove(id);
            // com o Souls Moves, espada e machado usam os movesets dele
            var arma = npc.getMainHandItem().getItem();
            String moveset = null;
            if (arma instanceof net.minecraft.world.item.TieredItem) {
                int golpes = COMBO.get(id);
                boolean machado = arma instanceof net.minecraft.world.item.AxeItem;
                int total = machado ? 5 : 6, passo = golpes % total + 1; // o ultimo do combo e o golpe pesado
                moveset = "souls_" + (machado ? "axe_" : "sword_") + (passo == total ? "heavy" : String.valueOf(passo));
            }
            tocarAnim(npc, moveset != null ? moveset : "golpe" + (n + 1));
            FIXA.put(id, moveset != null ? 22 : 12);
        } else if (antes != null && antes != gesto && gesto % 10 == 4) {
            ANIM_ATUAL.remove(id);
            tocarAnim(npc, "souls_backstep");
            FIXA.put(id, 14);
        } else if (antes != null && antes != gesto && gesto % 10 > 0) {
            ANIM_ATUAL.remove(id);
            tocarAnim(npc, gesto % 10 == 1 ? "acenar" : gesto % 10 == 2 ? "falar" : "comer");
            FIXA.put(id, 30);
        } else if (preso == 0 || npc.interacao() != 0) {
            int tipo = npc.interacao() % 10;
            String nome = tipo == 1 ? "maos_npc" : tipo == 2 ? "abraco" : tipo == 3 ? "beijo" : switch (npc.acao()) {
                case 1 -> "guarda";
                case 2 -> "cortar";
                case 3 -> "minerar";
                case 4 -> "plantar";
                case 5 -> "construir";
                case 7 -> "pescar";
                case 8 -> "chorar";
                default -> "parado";
            };
            tocarAnim(npc, nome);
        }
        var camada = CAMADAS.get(id);
        if (camada != null) camada.tick();
    }

    public static void abrirMenu(Rede.Abrir m) {
        atual = m;
        Minecraft.getInstance().setScreen(new MenuNpc());
    }

    public static void resposta(Rede.Resposta m) {
        HISTORICO.computeIfAbsent(m.id(), k -> new ArrayList<>()).add(m.nome() + ": " + m.texto());
        if (atual != null && atual.id() == m.id())
            atual = new Rede.Abrir(atual.id(), atual.nome(), atual.genero(), atual.personalidade(),
                    m.confianca(), atual.divida(), atual.idade(), atual.estadoCivil(), atual.movimento());
    }

    @Mod.EventBusSubscriber(modid = NpcsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Registro {
        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(NpcsMod.NPC.get(), DesenhoNpc::new);
        }

        @SubscribeEvent
        public static void menus(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e) {
            e.enqueueWork(() -> MenuScreens.register(NpcsMod.MENU_EQUIP.get(), TelaInventario::new));
        }
    }

    @Mod.EventBusSubscriber(modid = NpcsMod.ID, value = Dist.CLIENT)
    public static class Animacoes {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent ev) {
            if (ev.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) { CAMADAS.clear(); ANIM_ATUAL.clear(); GESTO_VISTO.clear(); FIXA.clear(); return; }
            if (mc.isPaused()) return;
            for (var e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Npc npc)) continue;
                animar(npc);
                if (npc.acao() == 8 && npc.tickCount % 2 == 0) { // lagrimas saindo dos olhos
                    var frente = net.minecraft.world.phys.Vec3.directionFromRotation(0, npc.yHeadRot);
                    for (int lado = -1; lado <= 1; lado += 2)
                        mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.FALLING_WATER,
                                npc.getX() + frente.x * 0.3 - frente.z * 0.12 * lado, npc.getEyeY() - 0.05,
                                npc.getZ() + frente.z * 0.3 + frente.x * 0.12 * lado, 0, 0, 0);
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = NpcsMod.ID, value = Dist.CLIENT)
    public static class Selecao {
        @SubscribeEvent
        public static void clicar(PlayerInteractEvent.RightClickBlock e) {
            if (selNpc < 0) return;
            e.setCanceled(true);
            Minecraft mc = Minecraft.getInstance();
            if (selPrimeiro == null) {
                selPrimeiro = e.getPos();
                if (mc.player != null) mc.player.displayClientMessage(
                        Component.literal("§ePrimeiro canto marcado. Clique no outro canto da área."), false);
            } else {
                Rede.tarefa(selNpc, selTipo, selDetalhe, selPrimeiro, e.getPos(), selQuantidade);
                selNpc = -1; selPrimeiro = null;
                if (mc.player != null) mc.player.displayClientMessage(
                        Component.literal("§aÁrea selecionada! O NPC já vai trabalhar."), false);
            }
        }
    }

    private static void comecarSelecao(String tipo, String detalhe) {
        selNpc = atual.id(); selTipo = tipo; selDetalhe = detalhe; selPrimeiro = null;
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(
                "§eClique com o botão direito em dois cantos para marcar a área."), false);
    }

    public static class DesenhoNpc extends HumanoidMobRenderer<Npc, PlayerModel<Npc>> {
        private final PlayerModel<Npc> modeloProprio;
        private final PlayerModel<Npc> modeloFino;

        public DesenhoNpc(EntityRendererProvider.Context ctx) {
            super(ctx, new ModeloNpc(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F);
            modeloProprio = this.model;
            modeloFino = new ModeloNpc(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }

        @Override public void render(Npc npc, float yaw, float partial, PoseStack pose,
                                     MultiBufferSource buffer, int luz) {
            this.model = com.jason.npcs.Skins.fina(npc.feminino(), pele(npc)) ? modeloFino : modeloProprio;
            super.render(npc, yaw, partial, pose, buffer, luz);
            String texto = BALOES.get(npc.getId());
            if (texto == null || System.currentTimeMillis() > BALAO_ATE.getOrDefault(npc.getId(), 0L)) return;
            var fonte = Minecraft.getInstance().font;
            var linhas = fonte.split(Component.literal(texto), 140);
            pose.pushPose();
            pose.translate(0, npc.getBbHeight() + 0.55, 0);
            pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
            pose.scale(-0.02F, -0.02F, 0.02F);
            int largura = 0;
            for (var l : linhas) largura = Math.max(largura, fonte.width(l));
            int altura = linhas.size() * 10;
            var matriz = pose.last().pose();
            var vc = buffer.getBuffer(net.minecraft.client.renderer.RenderType.textBackground());
            vc.vertex(matriz, -largura / 2F - 4, -altura - 4, 0).color(0, 0, 0, 140).uv2(luz).endVertex();
            vc.vertex(matriz, largura / 2F + 4, -altura - 4, 0).color(0, 0, 0, 140).uv2(luz).endVertex();
            vc.vertex(matriz, largura / 2F + 4, 2, 0).color(0, 0, 0, 140).uv2(luz).endVertex();
            vc.vertex(matriz, -largura / 2F - 4, 2, 0).color(0, 0, 0, 140).uv2(luz).endVertex();
            int y = -altura;
            for (var l : linhas) {
                fonte.drawInBatch(l, -fonte.width(l) / 2F, y, 0xFFFFFF, false, matriz, buffer,
                        net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, luz);
                y += 10;
            }
            pose.popPose();
        }

        private static int pele(Npc npc) {
            return Math.floorMod(npc.pele(), npc.feminino() ? com.jason.npcs.Skins.FEMININAS : com.jason.npcs.Skins.MASCULINAS);
        }

        @Override protected void setupRotations(Npc npc, PoseStack pose, float idade, float yaw, float parcial) {
            super.setupRotations(npc, pose, idade, yaw, parcial);
            float nado = npc.getSwimAmount(parcial);
            if (nado > 0) { // deita o corpo na agua
                float alvo = npc.isInWater() ? -90 - npc.getXRot() : -90;
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(net.minecraft.util.Mth.lerp(nado, 0, alvo)));
                if (npc.isVisuallySwimming()) pose.translate(0, -1, 0.3);
            }
            ModifierLayer<IAnimation> camada = CAMADAS.get(npc.getId());
            String nome = ANIM_ATUAL.get(npc.getId());
            if (camada == null || nome == null || !nome.startsWith("souls_") || !camada.isActive()) return;
            camada.setupAnim(parcial);
            Vec3f p = camada.get3DTransform("body", TransformType.POSITION, parcial, new Vec3f(0, 0, 0));
            Vec3f r = camada.get3DTransform("body", TransformType.ROTATION, parcial, new Vec3f(0, 0, 0));
            pose.translate(p.getX(), p.getY() + 0.7, p.getZ());
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(r.getZ()));
            pose.mulPose(com.mojang.math.Axis.YP.rotation(r.getY()));
            pose.mulPose(com.mojang.math.Axis.XP.rotation(r.getX()));
            pose.translate(0, -0.7, 0);
        }

        @Override public net.minecraft.world.phys.Vec3 getRenderOffset(Npc npc, float parcial) {
            double y = npc.acao() == 6 ? -0.45 : npc.isCrouching() ? -0.125 : 0;
            return new net.minecraft.world.phys.Vec3(0, y, 0);
        }

        @Override public ResourceLocation getTextureLocation(Npc npc) {
            return new ResourceLocation(NpcsMod.ID, "textures/entity/" + (npc.feminino() ? "f" : "m") + pele(npc) + ".png");
        }
    }

    public static class ModeloNpc extends PlayerModel<Npc> {
        public ModeloNpc(ModelPart raiz) { super(raiz, false); }
        public ModeloNpc(ModelPart raiz, boolean fino) { super(raiz, fino); }

        @Override public void setupAnim(Npc npc, float balanco, float qtdBalanco, float idade,
                                        float yawCabeca, float pitchCabeca) {
            crouching = npc.isCrouching();
            if (npc.acao() == 6) riding = true;
            for (ModelPart parte : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) parte.resetPose();
            super.setupAnim(npc, balanco, qtdBalanco, idade, yawCabeca, pitchCabeca);
            if (npc.isVisuallySwimming()) { copiarCamadas(); return; } // mantem o nado do jogo
            // andar: pernas e braços alternando
            boolean andando = qtdBalanco > 0.05F && npc.acao() != 6;
            float ciclo = balanco * 0.6662F, amp = Math.min(1F, qtdBalanco) * 1.15F;
            if (andando) {
                rightLeg.xRot = (float) Math.cos(ciclo) * amp;
                leftLeg.xRot = (float) Math.cos(ciclo + Math.PI) * amp;
                rightArm.xRot = (float) Math.cos(ciclo + Math.PI) * amp * 0.85F;
                leftArm.xRot = (float) Math.cos(ciclo) * amp * 0.85F;
                body.yRot = (float) Math.sin(ciclo) * 0.09F * amp;
            }
            ModifierLayer<IAnimation> camada = CAMADAS.get(npc.getId());
            String nome = ANIM_ATUAL.get(npc.getId());
            // andando, a animação de ficar parado não pode travar braços e pernas
            if (camada != null && camada.isActive() && npc.isCrouching()) {
                if ("maos_npc".equals(nome)) aplicar(camada, "leftArm", leftArm, Minecraft.getInstance().getFrameTime());
            } else if (camada != null && camada.isActive() && !(andando && "parado".equals(nome))) {
                float parcial = Minecraft.getInstance().getFrameTime();
                camada.setupAnim(parcial);
                aplicar(camada, "head", head, parcial);
                boolean souls = nome != null && nome.startsWith("souls_");
                if (!souls) aplicar(camada, "torso", body, parcial); // no souls, "body" gira o corpo inteiro
                if (souls) {
                    mover(camada, "head", head, parcial);
                    mover(camada, "rightArm", rightArm, parcial);
                    mover(camada, "leftArm", leftArm, parcial);
                    mover(camada, "rightLeg", rightLeg, parcial);
                    mover(camada, "leftLeg", leftLeg, parcial);
                }
                aplicar(camada, "rightArm", rightArm, parcial);
                aplicar(camada, "leftArm", leftArm, parcial);
                if ((!andando || souls) && npc.acao() != 6) {
                    aplicar(camada, "rightLeg", rightLeg, parcial);
                    aplicar(camada, "leftLeg", leftLeg, parcial);
                }
            }
            copiarCamadas();
        }

        private void copiarCamadas() {
            hat.copyFrom(head);
            jacket.copyFrom(body);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);
            leftPants.copyFrom(leftLeg);
        }

        private void mover(ModifierLayer<IAnimation> camada, String nome, ModelPart parte, float parcial) {
            Vec3f pos = camada.get3DTransform(nome, TransformType.POSITION, parcial, new Vec3f(parte.x, parte.y, parte.z));
            parte.x = pos.getX();
            parte.y = pos.getY();
            parte.z = pos.getZ();
        }

        private void aplicar(ModifierLayer<IAnimation> camada, String nome, ModelPart parte, float parcial) {
            Vec3f rot = camada.get3DTransform(nome, TransformType.ROTATION, parcial,
                    new Vec3f(parte.xRot, parte.yRot, parte.zRot));
            parte.xRot = rot.getX();
            parte.yRot = rot.getY();
            parte.zRot = rot.getZ();
        }
    }

    // ---------------- telas ----------------

    private abstract static class TelaBase extends Screen {
        TelaBase() { super(Component.literal(atual.nome())); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void onClose() {
            if (atual != null) Rede.simples(atual.id(), 4);
            super.onClose();
        }
        void infoEsquerda(GuiGraphics g) {
            int x = 24, y = height / 2 - 70;
            g.fill(x - 8, y - 10, x + 150, y + 124, 0x66000000);
            var mundo = Minecraft.getInstance().level;
            if (mundo != null && mundo.getEntity(atual.id()) instanceof Npc npc) {
                int vida = (int) Math.ceil(npc.getHealth()), total = (int) Math.ceil(npc.getMaxHealth() / 2);
                g.drawString(font, "Vida: " + (vida / 2F) + " de " + total + " corações", x, y + 96, 0xFF6060);
                var icones = new ResourceLocation("textures/gui/icons.png");
                for (int i = 0; i < total; i++) {
                    int cx = x + (i % 10) * 9, cy = y + 108 + (i / 10) * 10;
                    g.blit(icones, cx, cy, 16, 0, 9, 9);
                    if (vida >= i * 2 + 2) g.blit(icones, cx, cy, 52, 0, 9, 9);
                    else if (vida == i * 2 + 1) g.blit(icones, cx, cy, 61, 0, 9, 9);
                }
            }
            g.drawString(font, atual.nome(), x, y, 0xFFFFFF);
            g.drawString(font, atual.genero() + ", " + atual.personalidade(), x, y + 16, 0xCCCCCC);
            g.drawString(font, "Idade: " + atual.idade() + " anos", x, y + 32, 0xCCCCCC);
            g.drawString(font, "Estado civil: " + atual.estadoCivil(), x, y + 48, 0xCCCCCC);
            g.drawString(font, "Confiança: " + atual.confianca() + "/100", x, y + 64, 0xFFE080);
            if (atual.divida() > 0)
                g.drawString(font, "Dívida: " + atual.divida() + " esmeraldas", x, y + 80, 0xFF8080);
        }
        Button botao(String texto, int y, Runnable acao) {
            Button b = Button.builder(Component.literal(texto), btn -> acao.run())
                    .bounds(width - 244, y, 220, 20).build();
            addRenderableWidget(b);
            return b;
        }
        void fundo(GuiGraphics g) { renderBackground(g); infoEsquerda(g); }
    }

    private static class MenuNpc extends TelaBase {
        @Override protected void init() {
            int y = height / 2 - 84;
            botao("Conversas", y, () -> Minecraft.getInstance().setScreen(new TelaConversa()));
            botao("Ações", y + 26, () -> Minecraft.getInstance().setScreen(new TelaAcoes()));
            botao("Inventário", y + 52, () -> { Rede.simples(atual.id(), 1); });
            if (atual.movimento().equals("esperando"))
                botao("Ande livremente", y + 78, () -> { Rede.simples(atual.id(), 5); onClose(); });
            else
                botao("Espere aqui", y + 78, () -> { Rede.simples(atual.id(), 2); onClose(); });
            if (atual.movimento().equals("seguindo"))
                botao("Ande livremente", y + 104, () -> { Rede.simples(atual.id(), 5); onClose(); });
            else
                botao("Me siga", y + 104, () -> { Rede.simples(atual.id(), 3); onClose(); });
            int extra = 130;
            if (atual.divida() > 0) {
                botao("Pagar " + atual.divida() + " esmeraldas", y + extra,
                        () -> { Rede.simples(atual.id(), 0); onClose(); });
                extra += 26;
            }
            if (atual.estadoCivil().equals("Casado com você")) {
                botao("Interação", y + extra, () -> Minecraft.getInstance().setScreen(new TelaInteracao()));
                extra += 26;
            }
            boolean casado = atual.estadoCivil().equals("Casado com você");
            boolean protegendo = atual.movimento().equals("protegendo");
            if (casado || !protegendo) {
                String rotulo = casado ? (protegendo ? "Encerrar aliança" : "Aliança (me defender)")
                        : "Contratar: 8 esmeraldas (10 min)";
                botao(rotulo, y + extra, () -> { Rede.simples(atual.id(), 11); onClose(); });
                extra += 26;
            }
            botao("Fechar", y + extra, this::onClose);
        }
        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            fundo(g); super.render(g, mx, my, pt);
        }
    }

    private static class TelaInteracao extends TelaBase {
        @Override protected void init() {
            int y = height / 2 - 70;
            String[] nomes = {"Dar as mãos", "Abraçar", "Beijar", "Marcar esta casa como residência"};
            for (int i = 0; i < 4; i++) {
                int acao = 6 + i;
                botao(nomes[i], y + i * 26, () -> { Rede.simples(atual.id(), acao); onClose(); });
            }
            botao("Voltar", y + 104, () -> Minecraft.getInstance().setScreen(new MenuNpc()));
        }
        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            fundo(g); super.render(g, mx, my, pt);
        }
    }

    private static class TelaAcoes extends TelaBase {
        @Override protected void init() {
            int y = height / 2 - 84;
            botao("Pegar Madeira", y, () -> Minecraft.getInstance().setScreen(
                    new TelaEscolha("madeira", new String[][]{{"Carvalho", "carvalho"}, {"Pinheiro", "pinheiro"},
                            {"Bétula", "betula"}, {"Selva", "selva"}})));
            botao("Plantar Algo", y + 26, () -> Minecraft.getInstance().setScreen(
                    new TelaEscolha("plantar", new String[][]{{"Trigo", "trigo"}, {"Cenoura", "cenoura"},
                            {"Batata", "batata"}, {"Beterraba", "beterraba"}})));
            botao("Construir", y + 52, () -> Minecraft.getInstance().setScreen(
                    new TelaEscolha("construir", new String[][]{{"Cabana com cama", "cabana"},
                            {"Acampamento", "acampamento"}})));
            botao("Caçar", y + 78, () -> Minecraft.getInstance().setScreen(
                    new TelaEscolha("cacar", new String[][]{{"Porco", "porco"}, {"Vaca", "vaca"},
                            {"Galinha", "galinha"}, {"Ovelha", "ovelha"}})));
            botao("Minerar", y + 104, () -> Minecraft.getInstance().setScreen(
                    new TelaEscolha("minerar", new String[][]{{"Carvão", "carvao"}, {"Ferro", "ferro"},
                            {"Ouro", "ouro"}, {"Diamante", "diamante"}, {"Pedra", "pedra"}})));
            botao("Pescar", y + 130, () -> { Rede.tarefa(atual.id(), "pescar", "peixe", null, null, 8); onClose(); });
            botao("Voltar", y + 156, () -> Minecraft.getInstance().setScreen(new MenuNpc()));
        }
        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            fundo(g); super.render(g, mx, my, pt);
        }
    }

    private static class TelaEscolha extends TelaBase {
        private final String tipo;
        private final String[][] opcoes;
        private int quantidade = 4;
        TelaEscolha(String tipo, String[][] opcoes) { this.tipo = tipo; this.opcoes = opcoes; }
        @Override protected void init() {
            int y = height / 2 - 110;
            // quantidade ao lado, maximo 16
            addRenderableWidget(Button.builder(Component.literal("-"), b -> {
                quantidade = Math.max(1, quantidade - 1); rebuildWidgets();
            }).bounds(width - 244, y, 40, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Quantidade: " + quantidade + " / 16"), b -> {})
                    .bounds(width - 200, y, 136, 20).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> {
                quantidade = Math.min(16, quantidade + 1); rebuildWidgets();
            }).bounds(width - 60, y, 36, 20).build());
            y += 26;
            for (String[] op : opcoes) {
                String detalhe = op[1];
                botao(op[0], y, () -> {
                    selQuantidade = quantidade;
                    if (tipo.equals("plantar") || (tipo.equals("construir") && detalhe.equals("cabana")))
                        comecarSelecao(tipo, detalhe);
                    else { Rede.tarefa(atual.id(), tipo, detalhe, null, null, quantidade); onClose(); }
                });
                y += 26;
            }
            botao("Voltar", y, () -> Minecraft.getInstance().setScreen(new TelaAcoes()));
        }
        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            fundo(g); super.render(g, mx, my, pt);
        }
    }

    public static class TelaInventario extends AbstractContainerScreen<MenuEquip> {
        public TelaInventario(MenuEquip menu, Inventory inv, Component titulo) {
            super(menu, inv, titulo);
            imageWidth = 196; imageHeight = 260;
        }
        @Override protected void init() {
            super.init();
            addRenderableWidget(Button.builder(Component.literal("Voltar"), b -> {
                onClose();
                if (atual != null) Minecraft.getInstance().setScreen(new MenuNpc());
            }).bounds(leftPos + imageWidth - 64, topPos + 4, 60, 18).build());
        }
        @Override protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
            g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xD8202020);
            g.fill(leftPos + 30, topPos + 16, leftPos + 86, topPos + 86, 0xFF000000);
            g.drawString(font, "Mochila do NPC", leftPos + 8, topPos + 104, 0xFFFFFF);
            g.drawString(font, "Mão   Escudo", leftPos + 98, topPos + 60, 0xAAAAAA);
            // slots
            for (var slot : menu.slots)
                g.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF555555);
            // preview do NPC igual tela do player
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && atual != null
                    && mc.level.getEntity(atual.id()) instanceof net.minecraft.world.entity.LivingEntity vivo) {
                net.minecraft.client.gui.screens.inventory.InventoryScreen
                        .renderEntityInInventoryFollowsMouse(g, leftPos + 58, topPos + 82, 30,
                                leftPos + 58 - mx, topPos + 40 - my, vivo);
            }
        }
        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            super.render(g, mx, my, pt);
            renderTooltip(g, mx, my);
        }
    }

    private static class TelaConversa extends TelaBase {
        private EditBox campo;

        @Override protected void init() {
            campo = new EditBox(font, width / 2 - 150, height - 44, 240, 20, Component.literal("Mensagem"));
            campo.setMaxLength(200);
            addRenderableWidget(campo);
            setInitialFocus(campo);
            addRenderableWidget(Button.builder(Component.literal("Enviar"), b -> enviar())
                    .bounds(width / 2 + 96, height - 44, 60, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Voltar"),
                    b -> Minecraft.getInstance().setScreen(new MenuNpc()))
                    .bounds(8, 8, 60, 20).build());
        }

        private void enviar() {
            String texto = campo.getValue().trim();
            if (texto.isEmpty()) return;
            HISTORICO.computeIfAbsent(atual.id(), k -> new ArrayList<>()).add("Você: " + texto);
            Rede.falar(atual.id(), texto);
            campo.setValue("");
        }

        @Override public boolean keyPressed(int tecla, int scan, int mods) {
            if (tecla == 257 || tecla == 335) { enviar(); return true; } // Enter
            return super.keyPressed(tecla, scan, mods);
        }

        @Override public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g);
            infoEsquerda(g);
            List<String> hist = HISTORICO.getOrDefault(atual.id(), List.of());
            List<net.minecraft.util.FormattedCharSequence> linhas = new ArrayList<>();
            for (String msg : hist) linhas.addAll(font.split(Component.literal(msg), 320));
            int inicio = Math.max(0, linhas.size() - 14);
            int y = 64;
            for (int i = inicio; i < linhas.size(); i++) {
                g.drawString(font, linhas.get(i), width / 2 - 160, y, 0xFFFFFF);
                y += 12;
            }
            super.render(g, mx, my, pt);
        }
    }
}
