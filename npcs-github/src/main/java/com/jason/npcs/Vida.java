package com.jason.npcs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** Vida propria: interacoes, espera, sono, cadeiras, pesca, comercio, abrigo e relacoes entre NPCs. */
class Vida {
    static final int MAOS = 1, ABRACO = 2, BEIJO = 3;
    static final String[] SONHOS = {"ter uma casa com jardim", "encontrar um diamante", "pescar o maior peixe do mundo",
            "conhecer o oceano", "formar uma familia", "juntar uma pilha de esmeraldas", "ver o End um dia"};

    /** Devolve true quando este comportamento substitui a rotina normal neste tick. */
    static boolean tick(Npc n, ServerLevel m) {
        cuidar(n, m);
        if (n.inimigo != null && duelar(n, m)) return true;
        if (n.parceiro != null) return interagir(n, m);
        if (n.isSleeping()) {
            if (m.isDay() || n.getTarget() != null) n.stopSleeping();
            return true;
        }
        if (n.sentado > 0) {
            if (--n.sentado == 0 || n.hurtTime > 0 || n.tarefaTipo != null) { n.sentado = 0; n.trabalhando(0, 1); }
            else { n.getNavigation().stop(); n.trabalhando(6, 5); }
            return n.sentado > 0;
        }
        pedirComida(n, m);
        if (n.hospedeAte > 0) {
            if (m.getGameTime() > n.hospedeAte || m.isDay()) { n.hospedeAte = 0; n.pontoHospede = null; }
            else { rondar(n, n.pontoHospede); return true; }
        }
        if (n.guarda != null && !n.esperandoAqui && (n.tarefaTipo == null || !n.tarefaDoPlayer) && proteger(n, m)) return true;
        if (n.esperandoAqui) {
            n.setTarget(null);
            if (n.isPassenger()) { n.pontoEspera = null; return true; }
            if (n.pontoEspera == null || n.distanceToSqr(Vec3.atBottomCenterOf(n.pontoEspera)) > 64) {
                // foi carregado para outro lugar: passa a esperar onde foi deixado
                if (n.onGround() || n.isInWater()) n.pontoEspera = n.blockPosition();
                return true;
            }
            var itens = m.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, n.getBoundingBox().inflate(6),
                    i -> !i.hasPickUpDelay() && n.inventario.canAddItem(i.getItem()));
            if (!itens.isEmpty()) n.getNavigation().moveTo(itens.get(0), 0.9);
            else rondar(n, n.pontoEspera);
            return true;
        }
        if (n.seguindo != null) {
            ServerPlayer dono = m.getServer().getPlayerList().getPlayer(n.seguindo);
            if (dono != null && dono.level() == m) { imitar(n, dono); return true; }
        }
        if (n.tarefaTipo != null || n.getTarget() != null || n.esperandoCom != null) return false;
        if (pedirAbrigo(n, m)) return true;
        if (n.tickCount % 100 == 0) {
            if (m.isNight() && n.casaFeita && dormir(n, m)) return true;
            if (n.getRandom().nextInt(6) == 0 && sentar(n, m)) return true;
        }
        return false;
    }

    private static void rondar(Npc n, BlockPos centro) {
        if (centro == null) return;
        double d = n.distanceToSqr(Vec3.atBottomCenterOf(centro));
        if (d > 4) n.getNavigation().moveTo(centro.getX() + 0.5, centro.getY(), centro.getZ() + 0.5, 0.8);
        else if (n.tickCount % 60 == 0 && n.getRandom().nextBoolean()) {
            double x = centro.getX() + 0.5 + n.getRandom().nextDouble() * 2.4 - 1.2;
            double z = centro.getZ() + 0.5 + n.getRandom().nextDouble() * 2.4 - 1.2;
            n.getNavigation().moveTo(x, centro.getY(), z, 0.6);
        }
    }

    /** Seguindo: corre, pula e agacha junto com o jogador. */
    private static void imitar(Npc n, ServerPlayer dono) {
        boolean agachado = dono.isCrouching();
        if (!n.isInWater()) n.setPose(agachado ? Pose.CROUCHING : Pose.STANDING);
        n.setSprinting(dono.isSprinting());
        double d = n.distanceTo(dono);
        if (d > 32) n.teleportTo(dono.getX(), dono.getY(), dono.getZ());
        else if (d > 2.5) {
            if (n.tickCount % 5 == 0) n.getNavigation().moveTo(dono, agachado ? 0.55 : dono.isSprinting() ? 1.5 : 1.1);
        } else n.getNavigation().stop();
        if (dono.isSprinting() && !dono.onGround() && n.onGround() && d > 2) n.getJumpControl().jump();
    }

    static void iniciar(Npc n, ServerPlayer p, int tipo) {
        if (!n.casadoCom(p) || n.distanceTo(p) > 6) {
            n.falarPerto(p, "Isso só com quem é casado comigo, e de pertinho.");
            return;
        }
        n.stopSleeping();
        n.sentado = 0; n.esperandoCom = null; n.tarefaTipo = null; n.setTarget(null);
        n.parceiro = p.getUUID();
        n.tipoInteracao = tipo;
        n.inicioInteracao = n.tickCount;
        n.direcao = p.getYRot();
        n.sincronizarInteracao(p.getId() * 10 + tipo);
    }

    static void parar(Npc n) {
        n.parceiro = null;
        n.tipoInteracao = 0;
        n.sincronizarInteracao(0);
    }

    private static boolean interagir(Npc n, ServerLevel m) {
        ServerPlayer p = m.getServer().getPlayerList().getPlayer(n.parceiro);
        int tempo = n.tickCount - n.inicioInteracao;
        if (p == null || p.level() != m || !p.isAlive() || n.distanceTo(p) > 8
                || (n.tipoInteracao == ABRACO && tempo > 10 && (p.isCrouching() || !p.onGround()))
                || (n.tipoInteracao == BEIJO && tempo > 80)) {
            parar(n);
            return false;
        }
        n.getNavigation().stop();
        float yaw = n.tipoInteracao == BEIJO ? n.direcao : p.getYRot();
        Vec3 frente = Vec3.directionFromRotation(0, yaw);
        Vec3 alvo = n.tipoInteracao == MAOS ? p.position().add(-frente.z * 0.85, 0, frente.x * 0.85)
                : p.position().add(frente.scale(n.tipoInteracao == BEIJO ? 0.6 : 0.5));
        for (double subida : new double[]{0, 0.6, 1.05}) {
            Vec3 tenta = alvo.add(0, subida, 0);
            if (!m.noCollision(n, n.getBoundingBox().move(tenta.subtract(n.position())))) continue;
            n.setPos(tenta.x, tenta.y, tenta.z);
            break;
        }
        float olhar = n.tipoInteracao == MAOS ? yaw : yaw + 180;
        n.setYRot(olhar); n.setYBodyRot(olhar); n.setYHeadRot(olhar); n.setXRot(0);
        n.setDeltaMovement(Vec3.ZERO);
        n.setPose(n.tipoInteracao == MAOS && p.isCrouching() ? Pose.CROUCHING : Pose.STANDING);
        if (n.tipoInteracao != MAOS && tempo % 20 == 10)
            m.sendParticles(ParticleTypes.HEART, n.getX(), n.getY() + 2.1, n.getZ(), 2, 0.3, 0.2, 0.3, 0);
        return true;
    }

    private static boolean dormir(Npc n, ServerLevel m) {
        if (n.casaPos == null || n.blockPosition().distSqr(n.casaPos) > 100) return false;
        for (BlockPos p : BlockPos.betweenClosed(n.casaPos.offset(-5, -2, -5), n.casaPos.offset(5, 3, 5))) {
            BlockState e = m.getBlockState(p);
            if (e.getBlock() instanceof BedBlock && e.getValue(BedBlock.PART) == BedPart.HEAD && !e.getValue(BedBlock.OCCUPIED)) {
                if (n.blockPosition().distSqr(p) > 6) n.getNavigation().moveTo(p.getX(), p.getY(), p.getZ(), 0.8);
                else { n.getNavigation().stop(); n.startSleeping(p.immutable()); }
                return true;
            }
        }
        return false;
    }

    /** Senta em cadeiras, bancos e sofas de outros mods. */
    private static boolean sentar(Npc n, ServerLevel m) {
        for (BlockPos p : BlockPos.betweenClosed(n.blockPosition().offset(-4, -1, -4), n.blockPosition().offset(4, 1, 4))) {
            var id = ForgeRegistries.BLOCKS.getKey(m.getBlockState(p).getBlock());
            if (id == null || !id.getPath().matches(".*(chair|stool|bench|sofa|couch|seat).*")) continue;
            if (n.blockPosition().distSqr(p) > 3) n.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.7);
            else {
                n.setPos(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                n.sentado = 300 + n.getRandom().nextInt(300);
            }
            return true;
        }
        return false;
    }

    static void pescar(Npc n) {
        if (n.alvoBloco == null || n.margem == null || !n.level().getFluidState(n.alvoBloco).is(FluidTags.WATER)) {
            if (!acharMargem(n)) { n.desistir("Não achei um lugar na beira da água pra pescar."); return; }
        }
        if (!n.irAte(n.margem, 1.3)) return;
        if (n.distanceToSqr(Vec3.atBottomCenterOf(n.margem)) > 9) { // não conseguiu chegar: tenta outra margem
            n.margensRuins.add(n.margem);
            n.margem = null;
            return;
        }
        n.getLookControl().setLookAt(Vec3.atCenterOf(n.alvoBloco));
        if (!n.getMainHandItem().is(Items.FISHING_ROD)) n.equiparMao(Items.FISHING_ROD);
        n.trabalhando(7, 14);
        if (n.getRandom().nextInt(14) != 0) return;
        n.swing(InteractionHand.MAIN_HAND);
        n.inventario.addItem(new ItemStack(n.getRandom().nextInt(3) == 0 ? Items.SALMON : Items.COD));
        som(n, SoundEvents.FISHING_BOBBER_SPLASH);
        if (++n.progresso >= n.meta) n.concluirTarefa();
    }

    private static boolean livre(Npc n, BlockPos p) {
        BlockState e = n.level().getBlockState(p);
        return e.getCollisionShape(n.level(), p).isEmpty() && e.getFluidState().isEmpty();
    }

    private static boolean acharMargem(Npc n) {
        double melhor = 1e9;
        BlockPos aqui = n.blockPosition();
        n.margem = null;
        for (BlockPos agua : BlockPos.betweenClosed(aqui.offset(-40, -20, -40), aqui.offset(40, 4, 40))) {
            if (agua.distSqr(aqui) >= melhor || !n.level().hasChunkAt(agua)
                    || !n.level().getFluidState(agua).is(FluidTags.WATER) || !livre(n, agua.above())) continue;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                for (int k = 1; k <= 2; k++) {
                    BlockPos pe = agua.relative(d, k).above();
                    if (n.margensRuins.contains(pe) || livre(n, pe.below()) || !livre(n, pe) || !livre(n, pe.above())) continue;
                    double dist = pe.distSqr(aqui);
                    if (dist < melhor) { melhor = dist; n.margem = pe.immutable(); n.alvoBloco = agua.immutable(); }
                }
            }
        }
        return n.margem != null;
    }

    private static int peixes(Npc n) { return n.contarItem(Items.COD) + n.contarItem(Items.SALMON); }

    /** Negocios e pedidos feitos pelo chat. Devolve null se a frase nao for disso. */
    static String negociar(Npc n, ServerPlayer p, String texto) {
        String t = Conversa.limpar(texto);
        boolean sim = t.matches(".* (sim|aceito|fechado|pode|claro|ok|beleza) .*");
        boolean nao = t.matches(".* (nao|recuso|caro demais) .*");
        if (p.getUUID().equals(n.pedidoEmprestimo) && (sim || nao)) {
            n.pedidoEmprestimo = null;
            if (nao) return "Tudo bem, amor. Eu me viro.";
            if (!cobrar(p, n.pedidoItem.getItem(), n.pedidoItem.getCount())) return "Você também está sem. Deixa pra lá!";
            n.emprestimo = n.pedidoItem.copy();
            n.inventario.addItem(n.pedidoItem.copy());
            n.cobrarEm = n.level().getGameTime() + 24000;
            return "Obrigado, amor! Eu devolvo assim que der.";
        }
        if (p.getUUID().equals(n.pedidoAbrigo) && (sim || nao)) {
            n.pedidoAbrigo = null;
            if (nao) return "Tudo bem, desculpa incomodar.";
            ItemHandlerHelper.giveItemToPlayer(p, new ItemStack(Items.EMERALD, 3));
            n.pontoHospede = p.blockPosition();
            n.hospedeAte = n.level().getGameTime() + 12000;
            if (n.porta != null && n.level().getBlockState(n.porta).getBlock() instanceof DoorBlock porta)
                porta.setOpen(n, n.level(), n.level().getBlockState(n.porta), n.porta, true);
            return "Muito obrigado! Aqui estão as 3 esmeraldas.";
        }
        int numero = 0;
        var achado = java.util.regex.Pattern.compile(" (\\d{1,3}) ").matcher(t);
        if (achado.find()) numero = Integer.parseInt(achado.group(1));
        int[] oferta = n.ofertas.get(p.getUUID()); // {quantidade, preco, minimo}
        if (oferta != null) {
            if (t.contains(" esmeralda") && numero > 0) {
                if (numero < oferta[2]) return "Por " + numero + " não dá. Faço os " + oferta[0] + " peixes por " + oferta[1] + ".";
                oferta[1] = numero;
                return vender(n, p, oferta);
            }
            if (nao) { n.ofertas.remove(p.getUUID()); return "Sem problema, fica pra próxima."; }
            if (sim) return vender(n, p, oferta);
        }
        if (t.contains(" peixe") && t.matches(".* (comprar|compro|vende|vender|quero|quanto) .*")) {
            int tem = peixes(n);
            if (tem == 0) return "Agora não tenho peixe. Me peça pra pescar em Ações.";
            int q = Math.min(tem, numero > 0 ? numero : tem);
            int preco = (q + 1) / 2;
            n.ofertas.put(p.getUUID(), new int[]{q, preco, Math.max(1, preco * 7 / 10)});
            return "Tenho " + tem + ". Faço " + q + " peixe(s) por " + preco + " esmeralda(s). Aceita ou faz uma proposta?";
        }
        return null;
    }

    private static String vender(Npc n, ServerPlayer p, int[] oferta) {
        int q = oferta[0], preco = oferta[1];
        if (peixes(n) < q) { n.ofertas.remove(p.getUUID()); return "Ih, já não tenho tudo isso."; }
        if (p.getInventory().countItem(Items.EMERALD) < preco) return "Você precisa de " + preco + " esmeralda(s) na mochila.";
        int falta = preco;
        for (ItemStack s : p.getInventory().items) {
            if (falta > 0 && s.is(Items.EMERALD)) { int tira = Math.min(falta, s.getCount()); s.shrink(tira); falta -= tira; }
        }
        if (falta > 0) return "Deixe as esmeraldas na mochila, não na outra mão.";
        int resta = q;
        for (int i = 0; i < n.inventario.getContainerSize() && resta > 0; i++) {
            ItemStack s = n.inventario.getItem(i);
            if (s.is(Items.COD) || s.is(Items.SALMON)) {
                int tira = Math.min(resta, s.getCount());
                ItemHandlerHelper.giveItemToPlayer(p, s.split(tira));
                resta -= tira;
            }
        }
        n.inventario.addItem(new ItemStack(Items.EMERALD, preco));
        n.ofertas.remove(p.getUUID());
        return "Fechado! " + q + " peixe(s) por " + preco + " esmeralda(s).";
    }

    private static boolean cobrar(ServerPlayer p, net.minecraft.world.item.Item item, int qtd) {
        var inv = p.getInventory();
        int tem = 0;
        for (ItemStack s : inv.items) if (s.is(item)) tem += s.getCount();
        if (tem < qtd) return false;
        for (ItemStack s : inv.items) {
            if (qtd <= 0 || !s.is(item)) continue;
            int tira = Math.min(qtd, s.getCount());
            s.shrink(tira);
            qtd -= tira;
        }
        return true;
    }

    /** Casados: cura, comida, pedido de emprestimo e devolucao. */
    private static void cuidar(Npc n, ServerLevel m) {
        if (n.tickCount % 20 != 0 || n.conjuge == null || n.inimigo != null) return;
        for (ServerPlayer p : m.players()) {
            if (!n.casadoCom(p) || n.distanceTo(p) > 12 || !p.isAlive() || !n.hasLineOfSight(p)) continue;
            long agora = m.getGameTime();
            if (p.getHealth() <= 10 && agora >= n.proximaCura && !p.isCreative()) {
                n.proximaCura = agora + 600;
                n.swing(InteractionHand.MAIN_HAND);
                m.levelEvent(2007, p.blockPosition(), 0xF82423); // estilhaco de pocao
                p.heal(8); // 4 coracoes
                n.falarPerto(p, "Aguenta, amor! Toma essa poção.");
            }
            if (p.getFoodData().getFoodLevel() <= 12 && agora >= n.proximaComida) {
                for (int i = 0; i < n.inventario.getContainerSize(); i++) {
                    ItemStack s = n.inventario.getItem(i);
                    var comida = s.getItem().getFoodProperties();
                    if (comida == null || !comida.getEffects().isEmpty()) continue;
                    ItemHandlerHelper.giveItemToPlayer(p, s.split(1));
                    n.proximaComida = agora + 1200;
                    n.falarPerto(p, "Você parece com fome. Come isso aqui.");
                    break;
                }
            }
            if (!n.emprestimo.isEmpty() && agora >= n.cobrarEm
                    && n.contarItem(n.emprestimo.getItem()) >= n.emprestimo.getCount()) {
                int falta = n.emprestimo.getCount();
                for (int i = 0; i < n.inventario.getContainerSize() && falta > 0; i++) {
                    ItemStack s = n.inventario.getItem(i);
                    if (!s.is(n.emprestimo.getItem())) continue;
                    int tira = Math.min(falta, s.getCount());
                    ItemHandlerHelper.giveItemToPlayer(p, s.split(tira));
                    falta -= tira;
                }
                n.emprestimo = ItemStack.EMPTY;
                n.falarPerto(p, "Aqui está o que eu te devia. Obrigado!");
            }
            // raro: a cada 5 minutos, 1 chance em 5
            if (n.tickCount % 6000 == 0 && n.getRandom().nextInt(5) == 0 && n.emprestimo.isEmpty()) {
                boolean diamante = n.getRandom().nextInt(3) == 0;
                var item = diamante ? Items.DIAMOND : Items.EMERALD;
                if (n.contarItem(item) > 0) continue;
                n.pedidoItem = new ItemStack(item, diamante ? 1 : 2 + n.getRandom().nextInt(3));
                n.pedidoEmprestimo = p.getUUID();
                n.falarPerto(p, "Amor, me empresta " + n.pedidoItem.getCount() + (diamante ? " diamante" : " esmeraldas")
                        + "? Clique em mim e responda sim ou não.");
            }
        }
    }

    /** Pega a melhor arma da mochila se nao estiver com uma na mao. */
    static void armar(Npc n) {
        if (arma(n.getMainHandItem())) return;
        for (int i = 0; i < n.inventario.getContainerSize(); i++) {
            ItemStack s = n.inventario.getItem(i);
            if (!arma(s)) continue;
            ItemStack antiga = n.getMainHandItem().copy();
            n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, s.copy());
            n.inventario.setItem(i, antiga);
            return;
        }
    }

    private static boolean arma(ItemStack s) {
        return s.getItem() instanceof net.minecraft.world.item.SwordItem
                || s.getItem() instanceof net.minecraft.world.item.AxeItem || s.is(Items.BOW);
    }

    static void contratar(Npc n, ServerPlayer p) {
        if (n.distanceTo(p) > 8 || p.getUUID().equals(n.inimigo)) return;
        boolean casado = n.casadoCom(p);
        if (n.protegendo() && p.getUUID().equals(n.guarda)) {
            if (n.esperandoAqui) n.esperandoAqui = false;
            else if (casado) { n.guarda = null; n.setTarget(null); n.falarPerto(p, "Tudo bem. Se precisar, é só chamar."); }
            return;
        }
        if (n.protegendo()) { n.falarPerto(p, "Já estou a serviço de outra pessoa."); return; }
        if (!casado && !cobrar(p, Items.EMERALD, 8)) { n.falarPerto(p, "Minha proteção custa 8 esmeraldas."); return; }
        if (!casado) n.inventario.addItem(new ItemStack(Items.EMERALD, 8));
        n.guarda = p.getUUID();
        n.guardaAte = casado ? Long.MAX_VALUE : n.level().getGameTime() + 12000;
        n.esperandoAqui = false; n.esperandoCom = null; n.tarefaTipo = null; n.sentado = 0;
        n.stopSleeping();
        armar(n);
        n.falarPerto(p, casado ? "Ninguém encosta em você enquanto eu estiver aqui!" : "Contrato fechado: 10 minutos protegendo você.");
    }

    private static boolean proteger(Npc n, ServerLevel m) {
        ServerPlayer dono = m.getServer().getPlayerList().getPlayer(n.guarda);
        boolean acabou = m.getGameTime() >= n.guardaAte
                || (n.guardaAte == Long.MAX_VALUE && dono != null && !n.casadoCom(dono));
        if (acabou) {
            n.guarda = null;
            n.setTarget(null);
            if (dono != null) n.falarPerto(dono, "Meu tempo de proteção acabou.");
            return false;
        }
        if (dono == null || dono.level() != m) return false;
        boolean alianca = n.guardaAte == Long.MAX_VALUE;
        if (alianca && n.distanceTo(dono) > 24) return false;
        var alvo = n.getTarget();
        if (alvo == null || !alvo.isAlive() || alvo.distanceTo(dono) > 20 || alvo instanceof net.minecraft.world.entity.player.Player) {
            alvo = dono.getLastHurtByMob();
            if (!ameaca(n, dono, alvo)) alvo = dono.getLastHurtMob();
            if (!ameaca(n, dono, alvo)) {
                alvo = m.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, dono.getBoundingBox().inflate(12),
                                e -> e.isAlive() && n.hasLineOfSight(e)).stream()
                        .min(Comparator.comparingDouble(e -> dono.distanceToSqr(e))).orElse(null);
            }
            n.setTarget(alvo);
        }
        if (alvo != null) armar(n);
        else if (alianca) return false; // casados: so defende; seguir so pelo botao
        else imitar(n, dono);
        return true;
    }

    private static boolean ameaca(Npc n, ServerPlayer dono, net.minecraft.world.entity.LivingEntity e) {
        return e != null && e != n && e.isAlive() && e.distanceTo(dono) < 16
                && !(e instanceof net.minecraft.world.entity.player.Player)
                && (e instanceof net.minecraft.world.entity.monster.Enemy || e == dono.getLastHurtByMob());
    }

    static void agredido(Npc n, ServerPlayer p) {
        if (n.feminino() && n.casadoCom(p)) {
            n.trabalhando(8, 240);
            n.getNavigation().stop();
            n.falarPerto(p, "Por que você fez isso comigo...?");
            som(n, SoundEvents.VILLAGER_HURT);
            for (Npc outro : n.level().getEntitiesOfClass(Npc.class, n.getBoundingBox().inflate(24), o -> o != n))
                inimizade(outro, p);
        } else if (!n.feminino() && !p.getUUID().equals(n.inimigo)) {
            inimizade(n, p);
            n.falarPerto(p, "Você me atacou? Então prepare-se, isso é um duelo!");
        }
    }

    private static void inimizade(Npc n, ServerPlayer p) {
        parar(n);
        n.inimigo = p.getUUID();
        n.guarda = null; n.seguindo = null; n.tarefaTipo = null; n.esperandoAqui = false; n.sentado = 0;
        n.stopSleeping();
        armar(n);
    }

    private static boolean duelar(Npc n, ServerLevel m) {
        ServerPlayer p = m.getServer().getPlayerList().getPlayer(n.inimigo);
        if (p == null || p.level() != m) return false;
        if (!p.isAlive()) { fazerAsPazes(n); return false; }
        if (p.isCreative() || p.isSpectator() || n.distanceTo(p) > 32) { n.setTarget(null); return false; }
        n.setTarget(p);
        return true;
    }

    private static void fazerAsPazes(Npc n) {
        n.inimigo = null;
        n.setTarget(null);
        n.setLastHurtByMob(null);
        n.getNavigation().stop();
    }

    static void tentarPerdao(Npc n, ServerPlayer p, ItemStack mao) {
        if (!(mao.is(Items.POPPY) || mao.is(Items.ROSE_BUSH) || mao.is(Items.APPLE) || mao.is(Items.GOLDEN_APPLE)
                || mao.is(Items.EMERALD) || mao.is(Items.DIAMOND))) {
            n.falarPerto(p, "Não quero conversa. Só aceito desculpas com uma rosa, maçã, esmeralda ou diamante.");
            return;
        }
        ItemStack presente = mao.copy();
        presente.setCount(1);
        if (!p.isCreative()) mao.shrink(1);
        n.inventario.addItem(presente);
        fazerAsPazes(n);
        n.falarPerto(p, "Está bem... eu te perdoo. Somos aliados de novo.");
        if (n.feminino() && n.casadoCom(p)) {
            n.trabalhando(0, 1);
            for (Npc outro : n.level().getEntitiesOfClass(Npc.class, n.getBoundingBox().inflate(48)))
                if (p.getUUID().equals(outro.inimigo)) fazerAsPazes(outro);
        }
    }

    private static void pedirComida(Npc n, ServerLevel m) {
        if (n.fome > 8 || n.tickCount % 2400 != 0) return;
        for (ServerPlayer p : m.players()) {
            if (n.distanceTo(p) < 10 && n.confiancaDe(p) >= 90) {
                n.falarPerto(p, "Desculpa pedir... estou com fome. Você teria um pouquinho de comida?");
                return;
            }
        }
    }

    private static boolean pedirAbrigo(Npc n, ServerLevel m) {
        if (!m.isNight() || n.casaFeita || m.getDayTime() / 24000 == n.noitePedido) {
            if (m.isDay()) n.pedidoAbrigo = null;
            n.porta = n.pedidoAbrigo == null ? null : n.porta;
            return false;
        }
        if (n.porta == null) {
            if (n.tickCount % 100 != 50) return false;
            var p = m.getNearestPlayer(n, 20);
            if (p == null || m.canSeeSky(p.blockPosition())) return false;
            for (BlockPos b : BlockPos.betweenClosed(p.blockPosition().offset(-7, -1, -7), p.blockPosition().offset(7, 1, 7))) {
                if (m.getBlockState(b).is(BlockTags.DOORS)) { n.porta = b.immutable(); n.tentativaPorta = 0; break; }
            }
            return n.porta != null;
        }
        if (n.blockPosition().distSqr(n.porta) > 5) {
            if (n.tickCount % 10 == 0) n.getNavigation().moveTo(n.porta.getX() + 0.5, n.porta.getY(), n.porta.getZ() + 0.5, 1.0);
            if (++n.tentativaPorta > 600) { n.porta = null; n.noitePedido = m.getDayTime() / 24000; }
            return true;
        }
        n.getNavigation().stop();
        n.noitePedido = m.getDayTime() / 24000;
        n.swing(InteractionHand.MAIN_HAND);
        som(n, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR);
        if (m.getNearestPlayer(n, 16) instanceof ServerPlayer p) {
            n.pedidoAbrigo = p.getUUID();
            n.falarPerto(p, "Toc toc! Posso passar a noite aí? Pago 3 esmeraldas. Clique em mim e responda sim ou não.");
        }
        return true;
    }

    /** Troca, conversa, discussao ou namoro entre dois NPCs. */
    static void social(Npc a, Npc b) {
        int sorte = a.getRandom().nextInt(10);
        int afinidade = a.afinidade.getOrDefault(b.getUUID(), 0);
        if (sorte < 2) {
            ItemStack x = primeiro(a), y = primeiro(b);
            if (!x.isEmpty() && !y.isEmpty() && !x.is(y.getItem())) {
                ItemStack dx = x.split(1), dy = y.split(1);
                Rede.balao(a, "Troco " + dx.getHoverName().getString() + " por " + dy.getHoverName().getString() + "?");
                Rede.balao(b, "Fechado!");
                sobra(a, a.inventario.addItem(dy));
                sobra(b, b.inventario.addItem(dx));
                return;
            }
        }
        if (sorte < 4) {
            Rede.balao(a, "Você pegou minha madeira de novo, " + b.nome + "?");
            Rede.balao(b, "Eu não! Olha direito antes de falar!");
            som(a, SoundEvents.VILLAGER_NO);
            a.afinidade.put(b.getUUID(), afinidade - 1);
            return;
        }
        a.afinidade.put(b.getUUID(), ++afinidade);
        b.afinidade.put(a.getUUID(), afinidade);
        boolean livres = a.conjuge == null && b.conjuge == null && a.estadoCivil.equals("Solteiro")
                && b.estadoCivil.equals("Solteiro") && a.feminino() != b.feminino();
        if (livres && afinidade >= 8) {
            a.conjuge = b.nome; b.conjuge = a.nome;
            a.estadoCivil = b.estadoCivil = "Casado";
            Rede.balao(a, b.nome + ", quer casar comigo?");
            Rede.balao(b, "Quero!");
        } else if (livres && afinidade >= 4) {
            Rede.balao(a, "Gosto de ficar perto de você, " + b.nome + "...");
            Rede.balao(b, "Eu também, " + a.nome + ".");
        } else {
            Rede.balao(a, "Sabe, " + b.nome + ", meu sonho é " + a.sonho + ".");
            Rede.balao(b, "Que bonito! O meu é " + b.sonho + ".");
        }
        if (livres && afinidade >= 4 && a.level() instanceof ServerLevel m)
            m.sendParticles(ParticleTypes.HEART, a.getX(), a.getY() + 2.2, a.getZ(), 4, 0.3, 0.2, 0.3, 0);
    }

    private static ItemStack primeiro(Npc n) {
        for (int i = 0; i < n.inventario.getContainerSize(); i++)
            if (!n.inventario.getItem(i).isEmpty()) return n.inventario.getItem(i);
        return ItemStack.EMPTY;
    }

    private static void sobra(Npc n, ItemStack s) { if (!s.isEmpty()) n.spawnAtLocation(s); }

    static void residencia(Npc n, ServerPlayer p) {
        if (!n.casadoCom(p)) return;
        n.casaPos = p.blockPosition();
        n.casaFeita = true;
        n.falarPerto(p, "Então essa é a nossa casa agora. Adorei!");
    }

    private static void som(Npc n, SoundEvent s) {
        n.level().playSound(null, n.blockPosition(), s, SoundSource.NEUTRAL, 1, 1);
    }
}
