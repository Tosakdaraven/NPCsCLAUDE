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
        n.setPose(agachado ? Pose.CROUCHING : Pose.STANDING);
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
