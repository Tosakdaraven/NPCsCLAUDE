package com.jason.npcs;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Npc extends PathfinderMob implements net.minecraft.world.entity.monster.RangedAttackMob, MenuProvider {
    private static final EntityDataAccessor<Integer> GENERO =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PELE =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PERSONALIDADE =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> NOME =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Integer> ACAO =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> INTERACAO =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GESTO =
            SynchedEntityData.defineId(Npc.class, EntityDataSerializers.INT);

    static final String[] NOMES_F = {"Ana", "Beatriz", "Clara", "Diana", "Elisa", "Fernanda", "Gabi", "Helena",
            "Isabela", "Julia", "Larissa", "Mariana", "Natalia", "Olivia", "Paula", "Rafaela", "Sofia", "Valentina"};
    static final String[] NOMES_M = {"Andre", "Bruno", "Caio", "Diego", "Enzo", "Felipe", "Gabriel", "Henrique",
            "Igor", "Joao", "Kaique", "Lucas", "Mateus", "Nicolas", "Otavio", "Pedro", "Rafael", "Thiago"};
    static final String[] PERSONALIDADES = {"alegre", "timida", "corajosa", "gananciosa", "gentil", "sarcastica"};

    final SimpleContainer inventario = new SimpleContainer(27);
    final Container equipamentos = new Container() { // ligado direto ao corpo do NPC, sem copias
        public int getContainerSize() { return 6; }
        public boolean isEmpty() { for (EquipmentSlot e : ORDEM_EQUIP) if (!getItemBySlot(e).isEmpty()) return false; return true; }
        public ItemStack getItem(int i) { return getItemBySlot(ORDEM_EQUIP[i]); }
        public ItemStack removeItem(int i, int q) { return getItem(i).split(q); }
        public ItemStack removeItemNoUpdate(int i) { ItemStack s = getItem(i); setItemSlot(ORDEM_EQUIP[i], ItemStack.EMPTY); return s; }
        public void setItem(int i, ItemStack s) { setItemSlot(ORDEM_EQUIP[i], s); }
        public void setChanged() {}
        public boolean stillValid(Player p) { return isAlive() && distanceTo(p) < 8; }
        public void clearContent() { for (int i = 0; i < 6; i++) removeItemNoUpdate(i); }
    };
    int idade = 25;
    String estadoCivil = "Solteiro";
    UUID esperandoCom, seguindo;
    private BlockPos quebrandoPos;
    private int tempoQuebrando;
    String pendenteTipo, pendenteDetalhe;
    boolean casaFeita;
    BlockPos casaPos;
    private Vec3 ultimaPos;
    private int paradoTimer;
    private final java.util.Set<BlockPos> inalcançaveis = new java.util.HashSet<>();
    private int calmaTimer = 600;
    private int descansoTimer;
    private int fugindoTimer;
    private Vec3 fugirDe;
    boolean esperandoAqui;
    BlockPos pontoEspera;
    String conjuge;
    private String entregarTipo, entregarDetalhe;
    private static final java.util.Map<net.minecraft.core.GlobalPos, java.util.UUID> RESERVAS = new java.util.HashMap<>();
    private final Map<UUID, java.util.ArrayDeque<String[]>> historico = new HashMap<>();
    private boolean pensando, jaBuscouFerramenta, avisouIA;
    UUID parceiro, pedidoAbrigo;
    int tipoInteracao, inicioInteracao, sentado, tentativaPorta;
    float direcao;
    long hospedeAte, noitePedido = -1;
    BlockPos pontoHospede, porta;
    String sonho = "";
    final Map<UUID, Integer> afinidade = new HashMap<>();
    final Map<UUID, int[]> ofertas = new HashMap<>();
    private final List<BlockPos> andaimes = new ArrayList<>();
    BlockPos margem;
    UUID guarda, inimigo, pedidoEmprestimo;
    long guardaAte, proximaCura, proximaComida, cobrarEm;
    ItemStack emprestimo = ItemStack.EMPTY, pedidoItem = ItemStack.EMPTY;
    final java.util.Set<BlockPos> margensRuins = new java.util.HashSet<>();
    private final java.util.Set<Long> chunksPresos = new java.util.HashSet<>();
    private long chunkCentro = Long.MIN_VALUE;
    private int semProgresso, buscasFalhas, cacaTimer, acaoTimer;
    private double melhorDist = 1e9;
    private BlockPos destinoAtual;
    final Map<UUID, Integer> confianca = new HashMap<>();
    String nome = "";
    int fome = 16;
    int divida;
    UUID credor;
    // tarefa atual
    String tarefaTipo, tarefaDetalhe;
    BlockPos areaA, areaB, alvoBloco;
    UUID solicitante;
    int tarefaTimer, progresso, meta;
    boolean tarefaDoPlayer;
    private int cerebroTimer, fomeTimer, conversaTimer;
    private final List<BlockPos> filaConstrucao = new ArrayList<>();
    private final List<BlockState> filaEstados = new ArrayList<>();

    public Npc(EntityType<? extends PathfinderMob> tipo, Level mundo) {
        super(tipo, mundo);
        setPersistenceRequired();
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.LAVA, -1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.DANGER_FIRE, -1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.DAMAGE_FIRE, -1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.DAMAGE_OTHER, -1F);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes.DANGER_OTHER, 8F);
        if (!mundo.isClientSide) gerarIdentidade();
    }

    private void gerarIdentidade() {
        boolean feminino = random.nextBoolean();
        entityData.set(GENERO, feminino ? 0 : 1);
        entityData.set(PELE, random.nextInt(feminino ? Skins.FEMININAS : Skins.MASCULINAS));
        entityData.set(PERSONALIDADE, random.nextInt(PERSONALIDADES.length));
        nome = feminino ? NOMES_F[random.nextInt(NOMES_F.length)] : NOMES_M[random.nextInt(NOMES_M.length)];
        atualizarNome();
        idade = 18 + random.nextInt(28);
        estadoCivil = random.nextDouble() < 0.35 ? "Casado" : "Solteiro";
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.1F);
    }

    private void atualizarNome() {
        entityData.set(NOME, nome);
        setCustomName(Component.literal(nome + (feminino() ? " ♀" : " ♂")));
        setCustomNameVisible(true);
    }

    @Override public Component getDisplayName() {
        String n = entityData.get(NOME);
        return Component.literal((n == null || n.isEmpty() ? nome : n) + (feminino() ? " ♀" : " ♂"));
    }

    public boolean feminino() { return entityData.get(GENERO) == 0; }
    public int pele() { return entityData.get(PELE); }
    public String personalidade() { return PERSONALIDADES[entityData.get(PERSONALIDADE)]; }
    int confiancaDe(Player p) { return confianca.getOrDefault(p.getUUID(), 0); }
    void ganharConfianca(Player p, int qtd) {
        confianca.merge(p.getUUID(), qtd, (a, b) -> Math.max(-50, Math.min(100, a + b)));
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GENERO, 0);
        entityData.define(PELE, 0);
        entityData.define(PERSONALIDADE, 0);
        entityData.define(NOME, "");
        entityData.define(ACAO, 0);
        entityData.define(GESTO, 0);
        entityData.define(INTERACAO, 0);
    }

    public static AttributeSupplier.Builder atributos() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 4)
                .add(Attributes.FOLLOW_RANGE, 40);
    }

    public static boolean podeNascer(EntityType<Npc> tipo, LevelAccessor mundo, MobSpawnType motivo,
                                     BlockPos pos, net.minecraft.util.RandomSource r) {
        return mundo.getBlockState(pos.below()).isSolid() && mundo.getRawBrightness(pos, 0) > 7;
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor mundo, DifficultyInstance dif,
                                                  MobSpawnType motivo, @Nullable SpawnGroupData dados,
                                                  @Nullable CompoundTag tag) {
        if (nome.isEmpty()) gerarIdentidade();
        return super.finalizeSpawn(mundo, dif, motivo, dados, tag);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this) {
            @Override public boolean canUse() { return !mergulhando && super.canUse(); }
            @Override public boolean canContinueToUse() { return canUse(); }
        });
        goalSelector.addGoal(2, new RangedBowAttackGoal<>(this, 1.0, 20, 16F) {
            @Override public boolean canUse() {
                return getMainHandItem().is(Items.BOW) && super.canUse();
            }
        });
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, true) {
            @Override public boolean canUse() {
                return !getMainHandItem().is(Items.BOW) && super.canUse();
            }
        });
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.75) {
            @Override public boolean canUse() {
                return !esperandoAqui && seguindo == null && tarefaTipo == null && parceiro == null && sentado == 0
                        && hospedeAte == 0 && porta == null && guarda == null && inimigo == null && !isSleeping() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override public boolean canUse() {
                return !(getLastHurtByMob() instanceof Player) && equipadoParaLutar() && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, true) {
            @Override public boolean canUse() { return equipadoParaLutar() && super.canUse(); }
        });
    }

    boolean equipadoParaLutar() {
        String mao = getMainHandItem().getDescriptionId();
        boolean espada = mao.contains("sword");
        boolean armadura = !getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                && !getItemBySlot(EquipmentSlot.LEGS).isEmpty();
        return espada && armadura;
    }

    String movimento() {
        return esperandoAqui ? "esperando" : seguindo != null ? "seguindo" : protegendo() ? "protegendo" : "livre";
    }

    @Override public void performRangedAttack(LivingEntity alvo, float forca) {
        Arrow flecha = new Arrow(level(), this);
        double dx = alvo.getX() - getX(), dy = alvo.getY(0.6) - flecha.getY(), dz = alvo.getZ() - getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        flecha.shoot(dx, dy + dist * 0.2, dz, 1.6F, 8);
        level().playSound(null, blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.NEUTRAL, 1, 1);
        level().addFreshEntity(flecha);
    }

    @Override public InteractionResult mobInteract(Player jogador, InteractionHand mao) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(jogador instanceof ServerPlayer p)) return InteractionResult.PASS;
        ItemStack naMao = p.getItemInHand(mao);
        if (p.getUUID().equals(inimigo)) {
            if (mao == InteractionHand.MAIN_HAND) Vida.tentarPerdao(this, p, naMao);
            return InteractionResult.CONSUME;
        }
        if (naMao.is(NpcsMod.ANEL_PRATA.get()) && mao == InteractionHand.MAIN_HAND) {
            if (confiancaDe(p) >= 100 && conjuge == null) {
                if (!p.isCreative()) naMao.shrink(1);
                conjuge = p.getName().getString();
                estadoCivil = "Casado";
                Rede.balao(this, "Sim! Eu aceito, " + conjuge + "!");
                falarPerto(p, "Sim! Eu aceito! Agora somos casados, " + conjuge + ".");
                if (level() instanceof ServerLevel m)
                    m.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                            getX(), getY() + 2.2, getZ(), 12, 0.4, 0.3, 0.4, 0.05);
            } else if (conjuge != null) {
                falarPerto(p, "Eu já sou casado(a) com " + conjuge + ".");
            } else {
                falarPerto(p, "A gente ainda não chegou lá... confiança " + confiancaDe(p)
                        + "/100. Quando for 100, eu aceito o anel.");
            }
            return InteractionResult.CONSUME;
        }
        int presente = valorPresente(naMao.getItem());
        if (presente > 0 && mao == InteractionHand.MAIN_HAND) {
            if (!p.isCreative()) naMao.shrink(1);
            inventario.addItem(new ItemStack(naMao.getItem()));
            ganharConfianca(p, presente);
            falarPerto(p, Conversa.agradecer(this, naMao.getItem()));
            level().playSound(null, blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 1.1F);
            return InteractionResult.CONSUME;
        }
        esperandoCom = p.getUUID();
        gesticular(1);
        getNavigation().stop();
        getLookControl().setLookAt(p);
        Rede.abrir(p, new Rede.Abrir(getId(), nome, feminino() ? "Feminino" : "Masculino",
                personalidade(), confiancaDe(p), credor != null && credor.equals(p.getUUID()) ? divida : 0,
                idade, casadoCom(p) ? "Casado com você" : estadoCivil, movimento()));
        return InteractionResult.CONSUME;
    }

    private int valorPresente(Item item) {
        if (item == Items.ROSE_BUSH || item == Items.POPPY) return 10;
        if (item == Items.APPLE) return 3;
        if (item == Items.GOLDEN_APPLE) return 12;
        if (item == Items.EMERALD) return 5;
        if (item == Items.IRON_INGOT) return 4;
        if (item == Items.GOLD_INGOT) return 6;
        if (item == Items.DIAMOND) return 15;
        if (item == Items.BREAD || item == Items.COOKED_BEEF) return 2;
        return 0;
    }

    void falarPerto(ServerPlayer p, String texto) {
        Rede.balao(this, texto);
        p.displayClientMessage(Component.literal("§e" + nome + ":§r " + texto), false);
    }

    void conversar(ServerPlayer p, String texto) {
        getLookControl().setLookAt(p);
        String negocio = Vida.negociar(this, p, texto);
        if (negocio != null) { responder(p, negocio); return; }
        if (pensando) { responder(p, "Calma, ainda estou pensando na última..."); return; }
        var h = historico.computeIfAbsent(p.getUUID(), k -> new java.util.ArrayDeque<>());
        var msgs = new ArrayList<String[]>();
        msgs.add(new String[]{"system", "Voce e " + nome + ", " + (feminino() ? "mulher" : "homem") + " de " + idade
                + " anos, morador do mundo de Minecraft, personalidade " + personalidade() + ", " + estadoCivil
                + ". Fome " + fome + "/20, vida " + (int) getHealth() + "/20, confianca no jogador " + confiancaDe(p)
                + "/100, divida dele " + divida + " esmeraldas. Tarefa atual: " + (tarefaTipo == null ? "nenhuma" : tarefaTipo)
                + ". Seu sonho: " + sonho + ". Opine, conte historias e responda sobre qualquer assunto como uma pessoa"
                + ". O jogador se chama " + p.getName().getString() + ". Responda em portugues do Brasil, em 1 ou 2 frases curtas, "
                + "responda exatamente o que foi perguntado e mantenha o assunto. Voce nao executa tarefas pelo chat: "
                + "para isso o jogador usa o botao Acoes."});
        msgs.addAll(h);
        msgs.add(new String[]{"user", texto});
        pensando = true;
        gesticular(2);
        var servidor = p.server;
        IA.perguntar(msgs).thenAccept(r -> servidor.execute(() -> {
            pensando = false;
            if (isRemoved()) return;
            if (r == null && !avisouIA) {
                avisouIA = true;
                p.displayClientMessage(Component.literal("§7[NPCs] Nenhuma IA local encontrada: respostas limitadas. "
                        + "Abra o Ollama ou o LM Studio para conversar livremente."), false);
            }
            String resposta = r != null ? r : Conversa.responder(this, p, texto);
            h.add(new String[]{"user", texto});
            h.add(new String[]{"assistant", resposta});
            while (h.size() > 12) h.poll();
            ganharConfianca(p, 1);
            responder(p, resposta);
        }));
    }

    private void responder(ServerPlayer p, String resposta) {
        gesticular(2);
        Rede.balao(this, resposta);
        Rede.responder(p, new Rede.Resposta(getId(), nome, resposta, confiancaDe(p)));
    }

    void pagar(ServerPlayer p) {
        if (divida <= 0 || credor == null || !credor.equals(p.getUUID())) {
            falarPerto(p, "Você não me deve nada, relaxa.");
            return;
        }
        int tem = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(Items.EMERALD)) tem += s.getCount();
        if (!p.isCreative() && tem < divida) {
            falarPerto(p, "Faltam esmeraldas... são " + divida + ", você tem " + tem + ".");
            return;
        }
        int falta = divida;
        if (!p.isCreative()) for (ItemStack s : p.getInventory().items) {
            if (falta <= 0) break;
            if (s.is(Items.EMERALD)) { int tira = Math.min(falta, s.getCount()); s.shrink(tira); falta -= tira; }
        }
        inventario.addItem(new ItemStack(Items.EMERALD, divida));
        divida = 0; credor = null;
        ganharConfianca(p, 6);
        falarPerto(p, Conversa.aoReceberPagamento(this));
    }

    void abrirInventario(ServerPlayer p) {
        if (!p.isCreative() && confiancaDe(p) < 30) {
            falarPerto(p, "Ainda não confio em você pra mexer nas minhas coisas. Confiança: "
                    + confiancaDe(p) + "/30.");
            return;
        }
        NetworkHooks.openScreen(p, this);
    }

    void esperar(ServerPlayer p) {
        seguindo = null; esperandoCom = null; esperandoAqui = true;
        pontoEspera = blockPosition();
        tarefaTipo = null; setTarget(null); getNavigation().stop();
        falarPerto(p, "Tá bom, espero aqui mesmo, sem sair do lugar.");
    }

    void seguir(ServerPlayer p) {
        esperandoCom = null; esperandoAqui = false; seguindo = p.getUUID();
        tarefaTipo = null; setTarget(null);
        falarPerto(p, "Pode deixar, vou atrás de você.");
    }

    void andarLivre(ServerPlayer p) {
        esperandoAqui = false; seguindo = null; esperandoCom = null;
        falarPerto(p, "Beleza, vou andar livremente por aí.");
    }

    void liberar(ServerPlayer p) {
        // fechar o menu nao cancela esperar/seguir; so libera a pausa do menu
        if (!esperandoAqui && seguindo == null) esperandoCom = null;
    }

    @Nullable @Override
    public AbstractContainerMenu createMenu(int id, Inventory inv, Player jogador) {
        return new MenuEquip(id, inv, inventario, equipamentos);
    }

    private static final EquipmentSlot[] ORDEM_EQUIP = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // ---------------- tarefas pedidas pelo player ----------------

    void receberTarefa(ServerPlayer p, String tipo, String detalhe, BlockPos a, BlockPos b, int quantidade) {
        if (divida > 0 && credor != null && credor.equals(p.getUUID())) {
            falarPerto(p, "Primeiro acerta as " + divida + " esmeraldas que você me deve, aí eu trabalho de novo.");
            return;
        }
        esperandoCom = null; esperandoAqui = false; seguindo = null; entregarTipo = null; pendenteTipo = null;
        setTarget(null); getNavigation().stop(); liberarReservas(); inalcançaveis.clear();
        jaBuscouFerramenta = false; buscasFalhas = 0; semProgresso = 0;
        stopSleeping(); sentado = 0; hospedeAte = 0; porta = null; pedidoAbrigo = null;
        if (parceiro != null) Vida.parar(this);
        alvoBloco = null; margem = null; margensRuins.clear();
        tarefaTipo = tipo; tarefaDetalhe = detalhe; areaA = a; areaB = b;
        solicitante = p.getUUID(); tarefaDoPlayer = true;
        progresso = 0; tarefaTimer = 0; alvoBloco = null;
        filaConstrucao.clear(); filaEstados.clear();
        meta = Math.max(1, Math.min(16, quantidade));
        if (tipo.equals("construir")) prepararConstrucao(detalhe, a != null ? a : p.blockPosition());
        falarPerto(p, Conversa.aoAceitarTarefa(this, tipo, detalhe));
    }

    private void prepararConstrucao(String detalhe, BlockPos base) {
        int x = base.getX(), y = base.getY(), z = base.getZ();
        if (detalhe.equals("acampamento")) {
            addBloco(new BlockPos(x, y, z), Blocks.CAMPFIRE.defaultBlockState()
                    .setValue(CampfireBlock.LIT, true));
            addBloco(new BlockPos(x + 2, y, z), Blocks.OAK_LOG.defaultBlockState());
            addBloco(new BlockPos(x - 2, y, z), Blocks.OAK_LOG.defaultBlockState());
            addBloco(new BlockPos(x, y, z + 2), Blocks.OAK_LOG.defaultBlockState());
            addBloco(new BlockPos(x + 1, y, z + 1), Blocks.TORCH.defaultBlockState());
        } else { // cabana 5x5
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                boolean borda = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                addBloco(new BlockPos(x + dx, y - 1, z + dz), Blocks.OAK_PLANKS.defaultBlockState());
                if (borda) for (int dy = 0; dy < 3; dy++) {
                    if (dx == 0 && dz == 2 && dy < 2) continue; // porta
                    addBloco(new BlockPos(x + dx, y + dy, z + dz),
                            (dy == 1 && (Math.abs(dx) == 2) != (Math.abs(dz) == 2))
                                    ? Blocks.GLASS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
                }
                addBloco(new BlockPos(x + dx, y + 3, z + dz), Blocks.OAK_PLANKS.defaultBlockState());
            }
            addBloco(new BlockPos(x, y + 2, z), Blocks.TORCH.defaultBlockState());
            addBloco(new BlockPos(x + 1, y, z - 1), Blocks.CRAFTING_TABLE.defaultBlockState());
            addBloco(new BlockPos(x - 1, y, z), Blocks.RED_BED.defaultBlockState());
        }
        meta = filaConstrucao.size();
    }

    private void addBloco(BlockPos pos, BlockState estado) {
        filaConstrucao.add(pos); filaEstados.add(estado);
    }

    void concluirTarefa() {
        RESERVAS.values().removeIf(u -> u.equals(getUUID()));
        String tipo = tarefaTipo;
        tarefaTipo = null; alvoBloco = null; setTarget(null);
        fabricarEQuipar();
        if (!tarefaDoPlayer) descansoTimer = 200 + random.nextInt(400);
        if (pendenteTipo != null) {
            tarefaTipo = pendenteTipo; tarefaDetalhe = pendenteDetalhe;
            pendenteTipo = pendenteDetalhe = null;
            progresso = 0; meta = tarefaTipo.equals("minerar") ? 6 : 4;
            return;
        }
        if (tipo != null && tipo.equals("construir") && tarefaDetalhe != null
                && tarefaDetalhe.equals("cabana") && !tarefaDoPlayer) {
            casaFeita = true; casaPos = blockPosition();
        }
        if (!tarefaDoPlayer || solicitante == null) return;
        tarefaDoPlayer = false;
        if (tipo != null && (tipo.equals("cacar") || tipo.equals("minerar")
                || tipo.equals("madeira") || tipo.equals("plantar") || tipo.equals("pescar"))) {
            entregarTipo = tipo; entregarDetalhe = tarefaDetalhe;
        }
        ServerPlayer p = level() instanceof ServerLevel m ? m.getServer().getPlayerList().getPlayer(solicitante) : null;
        if (p == null) return;
        int preco = switch (tipo == null ? "" : tipo) {
            case "plantar" -> 3;
            case "cacar" -> 4;
            case "minerar" -> 6;
            case "madeira" -> 3;
            case "construir" -> 10;
            default -> 2;
        };
        boolean gratis = confiancaDe(p) >= 60 || (personalidade().equals("gentil") && random.nextBoolean());
        if (personalidade().equals("gananciosa")) preco += 3;
        if (gratis) {
            ganharConfianca(p, 2);
            falarPerto(p, "Prontinho! Pra você eu não cobro dessa vez.");
        } else {
            divida = preco; credor = p.getUUID();
            falarPerto(p, "Trabalho feito! São " + preco + " esmeraldas. É só falar comigo e clicar em Pagar.");
        }
    }

    private void pegarDropsPerto() {
        for (net.minecraft.world.entity.item.ItemEntity item : level().getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, getBoundingBox().inflate(2.5))) {
            if (item.hasPickUpDelay()) continue;
            ItemStack resto = inventario.addItem(item.getItem().copy());
            if (resto.isEmpty()) item.discard();
            else item.setItem(resto);
        }
    }

    private boolean itemDaEntrega(Item item) {
        if (entregarTipo == null) return false;
        String id = item.getDescriptionId();
        return switch (entregarTipo) {
            case "cacar" -> id.contains("mutton") || id.contains("wool") || id.contains("beef")
                    || id.contains("leather") || id.contains("porkchop") || id.contains("chicken")
                    || id.contains("feather") || id.contains("egg");
            case "minerar" -> id.contains("coal") || id.contains("raw_iron") || id.contains("raw_gold")
                    || id.contains("diamond") || id.contains("cobblestone") || id.contains("iron_ingot");
            case "madeira" -> id.contains("_log");
            case "pescar" -> id.contains(".cod") || id.contains(".salmon");
            case "plantar" -> id.contains("wheat") || id.contains("carrot") || id.contains("potato")
                    || id.contains("beetroot");
            default -> false;
        };
    }

    private void entregarAoPlayer() {
        if (!(level() instanceof ServerLevel m) || solicitante == null) { entregarTipo = null; return; }
        ServerPlayer p = m.getServer().getPlayerList().getPlayer(solicitante);
        if (p == null || p.level() != level()) return; // espera o player voltar
        if (distanceTo(p) > 2.5) {
            if (distanceTo(p) > 48 && tickCount % 100 == 0) teleportTo(p.getX() + 2, p.getY(), p.getZ());
            if (tickCount % 10 == 0) getNavigation().moveTo(p, 1.15);
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(p);
        int entregues = 0;
        for (int i = 0; i < inventario.getContainerSize(); i++) {
            ItemStack s = inventario.getItem(i);
            if (!s.isEmpty() && itemDaEntrega(s.getItem())) {
                net.minecraft.world.entity.item.ItemEntity drop = new net.minecraft.world.entity.item.ItemEntity(
                        level(), getX(), getY() + 1.2, getZ(), s.copy());
                drop.setDeltaMovement(p.position().subtract(position()).normalize().scale(0.25).add(0, 0.18, 0));
                drop.setPickUpDelay(5);
                level().addFreshEntity(drop);
                entregues += s.getCount();
                s.setCount(0);
            }
        }
        entregarTipo = entregarDetalhe = null;
        falarPerto(p, entregues > 0 ? "Pronto, trouxe tudo que você pediu. Tá aí na sua frente."
                : "Voltei, mas não consegui trazer item dessa vez.");
    }

    // ---------------- cérebro ----------------

    @Override public boolean isPushable() { return interacao() == 0 && super.isPushable(); }

    @Override protected void doPush(Entity outro) {
        if (interacao() == 0) super.doPush(outro);
    }

    @Override public float getPathfindingMalus(net.minecraft.world.level.pathfinder.BlockPathTypes tipo) {
        if (tipo == net.minecraft.world.level.pathfinder.BlockPathTypes.DAMAGE_FIRE) return -1;
        if (tipo == net.minecraft.world.level.pathfinder.BlockPathTypes.DANGER_FIRE) return 16;
        if (tipo == net.minecraft.world.level.pathfinder.BlockPathTypes.WATER) return 0;
        return super.getPathfindingMalus(tipo);
    }

    @Override public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide) nadar();
    }

    boolean protegendo() { return guarda != null && level().getGameTime() < guardaAte; }

    private boolean mergulhando;

    /** Nada de verdade: vai atras do alvo, de quem segue ou do destino, mergulhando se preciso. */
    private void nadar() {
        mergulhando = false;
        Entity guia = getTarget();
        if (guia == null && seguindo != null && level() instanceof ServerLevel m)
            guia = m.getServer().getPlayerList().getPlayer(seguindo);
        Vec3 destino = guia != null && guia.level() == level() ? guia.position()
                : !getNavigation().isDone() && getNavigation().getTargetPos() != null
                ? Vec3.atBottomCenterOf(getNavigation().getTargetPos()) : null;
        if (isInWater()) setAirSupply(getMaxAirSupply()); // NPC nao se afoga
        Vec3 d = destino == null ? Vec3.ZERO : destino.subtract(position());
        double plano = Math.sqrt(d.x * d.x + d.z * d.z);
        if (!isInWater() || destino == null || parceiro != null || (plano < 2 && Math.abs(d.y) < 1.5)) {
            if (getPose() == net.minecraft.world.entity.Pose.SWIMMING) setPose(net.minecraft.world.entity.Pose.STANDING);
            return;
        }
        mergulhando = guia != null && guia.isUnderWater();
        double vy = mergulhando ? Math.max(-0.16, Math.min(0.16, d.y * 0.1)) : isUnderWater() ? 0.12 : getDeltaMovement().y;
        if (horizontalCollision) vy = 0.32; // sair pela margem
        double passo = guia != null && guia.isSprinting() ? 0.24 : 0.15;
        double k = plano < 0.01 ? 0 : passo / plano;
        setDeltaMovement(d.x * k, vy, d.z * k);
        float yaw = (float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        boolean fundo = level().getFluidState(blockPosition().below()).is(net.minecraft.tags.FluidTags.WATER);
        setPose(fundo ? net.minecraft.world.entity.Pose.SWIMMING : net.minecraft.world.entity.Pose.STANDING);
    }

    public int interacao() { return entityData.get(INTERACAO); }
    void sincronizarInteracao(int v) { entityData.set(INTERACAO, v); }
    boolean casadoCom(Player p) { return p.getName().getString().equals(conjuge); }

    public int acao() { return entityData.get(ACAO); }
    public int gesto() { return entityData.get(GESTO); }
    void gesticular(int tipo) { entityData.set(GESTO, (entityData.get(GESTO) / 10 + 1) * 10 + tipo); }
    void trabalhando(int tipo, int ticks) { entityData.set(ACAO, tipo); acaoTimer = ticks; }

    /** Mantem os chunks ativos enquanto trabalha para o player, senao o NPC congela longe dele. */
    private void prenderChunks(boolean ativo) {
        if (!(level() instanceof ServerLevel m)) return;
        long centro = ativo ? chunkPosition().toLong() : Long.MIN_VALUE;
        if (centro == chunkCentro) return;
        chunkCentro = centro;
        java.util.Set<Long> novos = new java.util.HashSet<>();
        if (ativo) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            novos.add(net.minecraft.world.level.ChunkPos.asLong(chunkPosition().x + x, chunkPosition().z + z));
        for (long c : novos) if (!chunksPresos.contains(c)) forcar(m, c, true);
        for (long c : chunksPresos) if (!novos.contains(c)) forcar(m, c, false);
        chunksPresos.clear();
        chunksPresos.addAll(novos);
    }

    private void forcar(ServerLevel m, long c, boolean sim) {
        net.minecraftforge.common.world.ForgeChunkManager.forceChunk(m, NpcsMod.ID, this,
                net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), sim, true);
    }

    private void liberarReservas() { RESERVAS.values().removeIf(u -> u.equals(getUUID())); }

    @Override public void remove(Entity.RemovalReason motivo) {
        if (!level().isClientSide) {
            liberarReservas();
            if (motivo.shouldDestroy()) prenderChunks(false);
        }
        super.remove(motivo);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (++fomeTimer >= 1200) { // 1 min
            fomeTimer = 0;
            if (fome > 0) fome--;
        }
        if (fugindoTimer > 0) {
            fugindoTimer--;
            if (fugirDe != null) {
                Vec3 longe = position().add(position().subtract(fugirDe).normalize().scale(12));
                getNavigation().moveTo(longe.x, longe.y, longe.z, 1.35);
            }
        }
        evitarPerigo();
        evitarAbismo();
        pegarDropsPerto();
        if (acaoTimer > 0 && --acaoTimer == 0) entityData.set(ACAO, 0);
        if (getTarget() != null && getTarget().isAlive()) entityData.set(ACAO, 1);
        else if (acao() == 1) entityData.set(ACAO, 0);
        prenderChunks((tarefaTipo != null && tarefaDoPlayer) || entregarTipo != null);
        if (tarefaTipo == null || !(tarefaTipo.equals("madeira") || tarefaTipo.equals("minerar"))) {
            if (tickCount % 20 == 0) liberarReservas();
        }
        // cacada presa: desiste do animal depois de 20 s
        if ("cacar".equals(tarefaTipo) && getTarget() != null && getTarget().isAlive()) {
            if (++cacaTimer > 400) { setTarget(null); cacaTimer = 0; }
        } else cacaTimer = 0;
        if (!andaimes.isEmpty() && !"construir".equals(tarefaTipo)) desmontarAndaimes();
        if (sonho.isEmpty()) sonho = Vida.SONHOS[random.nextInt(Vida.SONHOS.length)];
        if (entregarTipo != null && parceiro == null) { entregarAoPlayer(); return; }
        if (Vida.tick(this, (ServerLevel) level())) return;
        if (getPose() == net.minecraft.world.entity.Pose.CROUCHING) setPose(net.minecraft.world.entity.Pose.STANDING);
        if (fome <= 6) comer();
        if (getTarget() != null && !getTarget().isAlive()) {
            if ("cacar".equals(tarefaTipo) && ++progresso >= meta) concluirTarefa();
            setTarget(null);
        }
        if (seguindo != null && level() instanceof ServerLevel m) {
            ServerPlayer dono = m.getServer().getPlayerList().getPlayer(seguindo);
            if (dono == null || dono.level() != level()) seguindo = null;
            else if (distanceTo(dono) > 3) getNavigation().moveTo(dono, 1.15);
            else getNavigation().stop();
        } else if (esperandoCom != null && level() instanceof ServerLevel m) {
            ServerPlayer dono = m.getServer().getPlayerList().getPlayer(esperandoCom);
            if (dono != null && dono.level() == level()) {
                getLookControl().setLookAt(dono);
                if (distanceTo(dono) > 8 && !esperandoAqui) esperandoCom = null;
                if (distanceTo(dono) > 4) getNavigation().moveTo(dono, 1.0);
                else getNavigation().stop();
            }
        } else if (tarefaTipo != null) executarTarefa();
        else if (--cerebroTimer <= 0) {
            cerebroTimer = 200 + random.nextInt(300);
            if (calmaTimer == 0 && descansoTimer == 0 && fugindoTimer == 0) rotina();
        }
        if (calmaTimer > 0) calmaTimer--;
        if (descansoTimer > 0) descansoTimer--;
        if (--conversaTimer <= 0) {
            conversaTimer = 400 + random.nextInt(600);
            conversarComVizinho();
        }
    }

    private void comer() {
        for (int i = 0; i < inventario.getContainerSize(); i++) {
            ItemStack s = inventario.getItem(i);
            if (s.is(Items.BREAD) || s.is(Items.APPLE) || s.is(Items.COOKED_BEEF)
                    || s.is(Items.COOKED_PORKCHOP) || s.is(Items.COOKED_CHICKEN) || s.is(Items.BAKED_POTATO)) {
                s.shrink(1);
                fome = Math.min(20, fome + 8);
                gesticular(3);
                heal(4);
                swing(InteractionHand.MAIN_HAND);
                level().playSound(null, blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.8F, 1);
                return;
            }
        }
    }

    private void evitarPerigo() {
        BlockPos aqui = blockPosition();
        boolean perigo = isInLava() || isOnFire()
                || level().getBlockState(aqui).is(Blocks.CACTUS)
                || level().getBlockState(aqui).is(Blocks.CAMPFIRE)
                || level().getBlockState(aqui).is(Blocks.SOUL_CAMPFIRE)
                || level().getBlockState(aqui).is(Blocks.MAGMA_BLOCK)
                || level().getBlockState(aqui.below()).is(Blocks.CACTUS)
                || level().getBlockState(aqui.below()).is(Blocks.CAMPFIRE);
        if (!perigo) return;
        if (onGround()) {
            setDeltaMovement(getDeltaMovement().x, 0.45, getDeltaMovement().z);
            hasImpulse = true;
        }
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos lado = aqui.relative(dir, 2);
            if (level().getBlockState(lado).isAir() && level().getBlockState(lado.below()).isSolid()) {
                getNavigation().moveTo(lado.getX(), lado.getY(), lado.getZ(), 1.4);
                return;
            }
        }
    }

    private void evitarAbismo() {
        if (!onGround() || getNavigation().isDone()) return;
        Vec3 vel = getDeltaMovement();
        if (Math.abs(vel.x) + Math.abs(vel.z) < 0.01) return;
        BlockPos frente = BlockPos.containing(position().add(vel.x * 3, 0, vel.z * 3));
        boolean chao = false;
        for (int dy = 0; dy >= -2; dy--)
            if (level().getBlockState(frente.offset(0, dy - 1, 0)).isSolid()) { chao = true; break; }
        if (!chao && level().getBlockState(frente).isAir()) {
            getNavigation().stop();
            if (alvoBloco != null) { inalcançaveis.add(alvoBloco); alvoBloco = null; }
            Vec3 tras = position().subtract(vel.x * 6, 0, vel.z * 6);
            getNavigation().moveTo(tras.x, tras.y, tras.z, 0.9);
        }
    }

    private void rotina() {
        long hora = level().getDayTime() % 24000;
        if (hora > 13000 && hora < 23000) { // noite: volta pra casa ou acampa e dorme
            if (casaFeita && casaPos != null && blockPosition().distSqr(casaPos) > 9) {
                getNavigation().moveTo(casaPos.getX(), casaPos.getY(), casaPos.getZ(), 0.9);
                return;
            }
            if (random.nextDouble() < 0.6) {
                acampar();
                return;
            }
        }
        if (hora > 11000 && hora <= 13000 && random.nextDouble() < 0.5) { // entardecer: socializa
            for (Npc outro : level().getEntitiesOfClass(Npc.class, getBoundingBox().inflate(24))) {
                if (outro != this) { getNavigation().moveTo(outro, 0.8); return; }
            }
        }
        vidaPropria();
    }

    private void acampar() {
        if (!onGround()) return;
        for (BlockPos p : BlockPos.betweenClosed(blockPosition().offset(-16, -4, -16), blockPosition().offset(16, 4, 16))) {
            if (!level().getBlockState(p).is(net.minecraft.tags.BlockTags.CAMPFIRES)) continue;
            if (p.distSqr(blockPosition()) > 12) getNavigation().moveTo(p.getX() + 2.5, p.getY(), p.getZ() + 0.5, 0.8);
            return;
        }
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos base = blockPosition().relative(d, 3);
            if (!level().getBlockState(base).canBeReplaced() || !level().getFluidState(base).isEmpty()
                    || !level().getBlockState(base.below()).isSolidRender(level(), base.below())) continue;
            tarefaTipo = "construir"; tarefaDetalhe = "acampamento"; tarefaDoPlayer = false; progresso = 0;
            prepararConstrucao("acampamento", base);
            return;
        }
    }

    private void vidaPropria() {
        fabricarEQuipar();
        long hora = level().getDayTime() % 24000;
        double r = random.nextDouble();
        int troncos = contarItem(Items.OAK_LOG) + contarItem(Items.SPRUCE_LOG) + contarItem(Items.BIRCH_LOG);
        if (!casaFeita && troncos >= 10) {
            tarefaTipo = "construir"; tarefaDetalhe = "cabana"; tarefaDoPlayer = false; progresso = 0;
            prepararConstrucao("cabana", blockPosition());
        } else if (hora > 12500 && hora < 23000 && casaFeita && casaPos != null) {
            getNavigation().moveTo(casaPos.getX(), casaPos.getY(), casaPos.getZ(), 1.0);
        } else if (hora > 12500 && hora < 23000 && r < 0.5) {
            acampar();
        } else if (troncos < (casaFeita ? 6 : 12)) comecarSozinho("madeira", "carvalho");
        else if (fome <= 10 || r < 0.3) comecarSozinho("cacar", "porco");
        else if (r < 0.5) comecarSozinho("minerar", getMainHandItem().is(Items.WOODEN_PICKAXE)
                || getMainHandItem().is(Items.STONE_PICKAXE) ? "ferro" : "carvao");
        else if (r < 0.65) comecarSozinho("plantar", "trigo");
        else if (r < 0.72) comecarSozinho("pescar", "peixe");
        else if (r < 0.75) {
            setDeltaMovement(getDeltaMovement().x, 0.42, getDeltaMovement().z);
            hasImpulse = true;
        }
    }

    int contarItem(Item item) {
        int total = 0;
        for (int i = 0; i < inventario.getContainerSize(); i++)
            if (inventario.getItem(i).is(item)) total += inventario.getItem(i).getCount();
        return total;
    }

    private boolean consumir(Item item, int qtd) {
        if (contarItem(item) < qtd) return false;
        for (int i = 0; i < inventario.getContainerSize() && qtd > 0; i++) {
            ItemStack s = inventario.getItem(i);
            if (s.is(item)) { int tira = Math.min(qtd, s.getCount()); s.shrink(tira); qtd -= tira; }
        }
        return true;
    }

    /** Progressão igual player: tronco vira tábua, tábua vira ferramenta, pedra melhora a ferramenta. */
    private void fabricarEQuipar() {
        if (contarItem(Items.OAK_PLANKS) < 8 && consumir(Items.OAK_LOG, 2))
            inventario.addItem(new ItemStack(Items.OAK_PLANKS, 8));
        if (contarItem(Items.STICK) < 4 && consumir(Items.OAK_PLANKS, 2))
            inventario.addItem(new ItemStack(Items.STICK, 4));
        if (contarItem(Items.CRAFTING_TABLE) == 0 && consumir(Items.OAK_PLANKS, 4)) {
            inventario.addItem(new ItemStack(Items.CRAFTING_TABLE));
            BlockPos frente = blockPosition().relative(getDirection());
            if (level().getBlockState(frente).isAir()) {
                level().setBlock(frente, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
                swing(InteractionHand.MAIN_HAND);
            }
        }
        if (!temPicaretaPara("carvao") && consumir(Items.OAK_PLANKS, 3) && consumir(Items.STICK, 2))
            equiparMao(Items.WOODEN_PICKAXE);
        if (contarItem(Items.COBBLESTONE) >= 3 && !temPicaretaPara("ferro")
                && consumir(Items.COBBLESTONE, 3) && consumir(Items.STICK, 2))
            equiparMao(Items.STONE_PICKAXE);
        if (contarItem(Items.IRON_INGOT) >= 3 && !temPicaretaPara("diamante")
                && consumir(Items.IRON_INGOT, 3) && consumir(Items.STICK, 2))
            equiparMao(Items.IRON_PICKAXE);
        if (contarItem(Items.RAW_IRON) > 0 && consumir(Items.RAW_IRON, 1))
            inventario.addItem(new ItemStack(Items.IRON_INGOT)); // funde na fogueira/fornalha dele
        if (getOffhandItem().isEmpty() && consumir(Items.OAK_PLANKS, 6) && consumir(Items.IRON_INGOT, 1))
            setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        // equipa a melhor arma/armadura que estiver na mochila
        for (int i = 0; i < inventario.getContainerSize(); i++) {
            ItemStack s = inventario.getItem(i);
            if (s.isEmpty()) continue;
            EquipmentSlot slot = getEquipmentSlotForItem(s);
            if (slot.getType() == EquipmentSlot.Type.ARMOR && getItemBySlot(slot).isEmpty()) {
                setItemSlot(slot, s.copy()); s.setCount(0);
            }
        }
    }

    void equiparMao(Item item) {
        ItemStack antigo = getMainHandItem().copy();
        if (!antigo.isEmpty()) {
            ItemStack resto = inventario.addItem(antigo);
            if (!resto.isEmpty()) spawnAtLocation(resto);
        }
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
    }

    private void comecarSozinho(String tipo, String detalhe) {
        tarefaTipo = tipo; tarefaDetalhe = detalhe; tarefaDoPlayer = false;
        progresso = 0; meta = 4; alvoBloco = null; areaA = areaB = null;
        jaBuscouFerramenta = false; buscasFalhas = 0;
    }

    private void conversarComVizinho() {
        if (parceiro != null || isSleeping()) return;
        for (Npc outro : level().getEntitiesOfClass(Npc.class, getBoundingBox().inflate(10))) {
            if (outro == this || outro.isSleeping() || outro.parceiro != null) continue;
            getLookControl().setLookAt(outro);
            outro.getLookControl().setLookAt(this);
            Vida.social(this, outro);
            return;
        }
    }

    private boolean temPicaretaPara(String minerio) {
        Item mao = getMainHandItem().getItem();
        return switch (minerio) {
            case "ferro", "ouro" -> mao == Items.STONE_PICKAXE || mao == Items.IRON_PICKAXE
                    || mao == Items.DIAMOND_PICKAXE || mao == Items.NETHERITE_PICKAXE;
            case "diamante" -> mao == Items.IRON_PICKAXE || mao == Items.DIAMOND_PICKAXE
                    || mao == Items.NETHERITE_PICKAXE;
            default -> mao == Items.WOODEN_PICKAXE || mao == Items.STONE_PICKAXE || mao == Items.IRON_PICKAXE
                    || mao == Items.DIAMOND_PICKAXE || mao == Items.NETHERITE_PICKAXE;
        };
    }

    private void executarTarefa() {
        if (tarefaTipo.equals("minerar") && !temPicaretaPara(tarefaDetalhe)) {
            // sem picareta: pega madeira, faz mesa de trabalho e a picareta certa antes
            if (jaBuscouFerramenta) { desistir("Não consegui fazer a picareta certa. Coloca uma no meu inventário ou na minha mão."); return; }
            jaBuscouFerramenta = true;
            pendenteTipo = tarefaTipo; pendenteDetalhe = tarefaDetalhe;
            tarefaTipo = "madeira"; tarefaDetalhe = "carvalho"; meta = 6; progresso = 0; alvoBloco = null;
            if (tarefaDoPlayer && solicitante != null && level() instanceof ServerLevel m) {
                ServerPlayer dono = m.getServer().getPlayerList().getPlayer(solicitante);
                if (dono != null) falarPerto(dono, "Sem picareta não dá. Vou pegar madeira, fazer uma mesa de trabalho e a picareta primeiro.");
            }
            return;
        }
        if (--tarefaTimer > 0) return;
        tarefaTimer = 10;
        switch (tarefaTipo) {
            case "plantar" -> plantar();
            case "construir" -> construir();
            case "cacar" -> cacar();
            case "pescar" -> Vida.pescar(this);
            case "minerar", "madeira" -> coletarBloco();
            default -> concluirTarefa();
        }
    }

    /** Anda ate o alvo. Alcance medido no plano, com folga na altura (troncos altos, telhado). */
    boolean irAte(BlockPos pos, double perto) {
        getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        double dx = pos.getX() + 0.5 - getX(), dz = pos.getZ() + 0.5 - getZ(), dy = pos.getY() - getY();
        double plano = Math.sqrt(dx * dx + dz * dz);
        if (plano <= perto && dy <= 7 && dy >= -3) {
            getNavigation().stop();
            semProgresso = 0;
            return true;
        }
        double dist = plano + Math.abs(dy) * 0.5;
        if (!pos.equals(destinoAtual) || dist < melhorDist - 0.5) { destinoAtual = pos; melhorDist = dist; semProgresso = 0; }
        else semProgresso += 10;
        BlockPos pe = pos;
        for (int i = 0; i < 8 && (level().getBlockState(pe.below()).isAir()
                || level().getBlockState(pe.below()).is(BlockTags.LEAVES)
                || level().getBlockState(pe.below()).is(BlockTags.LOGS)); i++) pe = pe.below();
        if (semProgresso == 60) { getNavigation().stop(); getJumpControl().jump(); }
        getNavigation().moveTo(pe.getX() + 0.5, pe.getY(), pe.getZ() + 0.5, 1.0);
        if (semProgresso >= 160) { // caminho impossivel: troca de alvo
            semProgresso = 0; destinoAtual = null;
            if (pos.equals(alvoBloco)) { inalcançaveis.add(pos); alvoBloco = null; liberarReservas(); }
            else return true; // construcao: coloca mesmo de longe
        }
        return false;
    }

    private void plantar() {
        if (alvoBloco == null || !level().getBlockState(alvoBloco).is(Blocks.FARMLAND)
                || !level().getBlockState(alvoBloco.above()).isAir()) {
            alvoBloco = procurarBloco(Blocks.FARMLAND, 24, true);
            if (alvoBloco == null) { desistir("Não achei terra arada pronta pra plantar por perto."); return; }
        }
        if (!irAte(alvoBloco, 2.2)) return;
        swing(InteractionHand.MAIN_HAND);
        trabalhando(4, 16);
        BlockState cultura = switch (tarefaDetalhe) {
            case "cenoura" -> Blocks.CARROTS.defaultBlockState();
            case "batata" -> Blocks.POTATOES.defaultBlockState();
            case "beterraba" -> Blocks.BEETROOTS.defaultBlockState();
            default -> Blocks.WHEAT.defaultBlockState();
        };
        level().setBlock(alvoBloco.above(), cultura, 3);
        alvoBloco = null;
        if (++progresso >= meta) concluirTarefa();
    }

    private void construir() {
        if (filaConstrucao.isEmpty()) { concluirTarefa(); return; }
        BlockPos pos = filaConstrucao.get(0);
        if (!irAte(pos, 3.2)) return;
        if (pos.getY() - getY() >= 3 && onGround() && andaimes.size() < 4) {
            BlockPos pe = blockPosition();
            if (level().getBlockState(pe).canBeReplaced() && level().getBlockState(pe.above(2)).isAir()) {
                setPos(getX(), pe.getY() + 1.05, getZ());
                level().setBlock(pe, Blocks.OAK_PLANKS.defaultBlockState(), 3);
                andaimes.add(pe);
                swing(InteractionHand.MAIN_HAND);
                tarefaTimer = 8;
                return;
            }
        }
        tarefaTimer = 24; // progresso lento, bloco a bloco igual player
        trabalhando(5, 30);
        swing(InteractionHand.MAIN_HAND);
        if (filaEstados.get(0).is(Blocks.OAK_PLANKS)) consumir(Items.OAK_PLANKS, 1);
        BlockState atual = level().getBlockState(pos);
        BlockState novo = filaEstados.get(0);
        if ((novo.is(Blocks.CAMPFIRE) || novo.is(Blocks.OAK_LOG) || novo.is(Blocks.TORCH))
                && "acampamento".equals(tarefaDetalhe)
                && !level().getBlockState(pos.below()).isSolidRender(level(), pos.below())) {
            filaConstrucao.remove(0); filaEstados.remove(0);
            return;
        }
        if (novo.is(Blocks.RED_BED)) {
            BlockPos cabeceira = pos.north();
            if (atual.canBeReplaced() && level().getBlockState(cabeceira).canBeReplaced()) {
                level().setBlock(pos, novo, 18);
                level().setBlock(cabeceira, novo.setValue(net.minecraft.world.level.block.BedBlock.PART,
                        net.minecraft.world.level.block.state.properties.BedPart.HEAD), 18);
            }
        } else if (atual.canBeReplaced()) level().setBlock(pos, novo, 3);
        filaConstrucao.remove(0); filaEstados.remove(0);
        progresso++;
        if (filaConstrucao.isEmpty()) concluirTarefa();
    }

    private void desmontarAndaimes() {
        for (BlockPos p : andaimes)
            if (level().getBlockState(p).is(Blocks.OAK_PLANKS)) level().removeBlock(p, false);
        andaimes.clear();
    }

    private void cacar() {
        if (getTarget() != null && getTarget().isAlive()) return;
        Class<? extends Animal> classe = switch (tarefaDetalhe) {
            case "vaca" -> Cow.class;
            case "galinha" -> Chicken.class;
            case "ovelha" -> Sheep.class;
            default -> Pig.class;
        };
        Animal presa = null; double melhor = 1e9;
        for (Animal a : level().getEntitiesOfClass(classe, getBoundingBox().inflate(96))) {
            double d = distanceToSqr(a);
            if (d < melhor) { melhor = d; presa = a; }
        }
        if (presa == null) {
            double ang = random.nextDouble() * Math.PI * 2;
            getNavigation().moveTo(getX() + Math.cos(ang) * 48, getY(), getZ() + Math.sin(ang) * 48, 1.0);
            tarefaTimer = 100;
            return;
        }
        setTarget(presa);
    }

    private void coletarBloco() {
        if (alvoBloco == null || !ehAlvo(level().getBlockState(alvoBloco))) {
            alvoBloco = procurarAlvo(28);
            if (alvoBloco == null) alvoBloco = procurarAlvo(48);
            if (alvoBloco == null) {
                if (++buscasFalhas > 8) { desistir("Procurei bastante e não achei. Me leva pra mais perto do que você quer."); return; }
                double ang = random.nextDouble() * Math.PI * 2;
                getNavigation().moveTo(getX() + Math.cos(ang) * 48, getY(), getZ() + Math.sin(ang) * 48, 1.0);
                tarefaTimer = 100;
                return;
            }
        }
        if (!irAte(alvoBloco, 2.4)) { quebrandoPos = null; return; }
        swing(InteractionHand.MAIN_HAND);
        if (!alvoBloco.equals(quebrandoPos)) {
            quebrandoPos = alvoBloco;
            float dureza = level().getBlockState(alvoBloco).getDestroySpeed(level(), alvoBloco);
            float ferramenta = getMainHandItem().getDestroySpeed(level().getBlockState(alvoBloco));
            tempoQuebrando = Math.max(10, (int) (dureza * 30 / Math.max(1, ferramenta)));
        }
        tarefaTimer = 5;
        trabalhando(tarefaTipo.equals("madeira") ? 2 : 3, 8);
        if ((tempoQuebrando -= 5) > 0) return;
        quebrandoPos = null;
        if (level() instanceof ServerLevel m) {
            BlockState estado = m.getBlockState(alvoBloco);
            for (ItemStack drop : Block.getDrops(estado, m, alvoBloco, null, this, getMainHandItem()))
                inventario.addItem(drop);
            m.destroyBlock(alvoBloco, false, this);
        }
        alvoBloco = null;
        if (++progresso >= meta) concluirTarefa();
    }

    private boolean ehAlvo(BlockState e) {
        if (tarefaTipo.equals("madeira")) {
            return switch (tarefaDetalhe) {
                case "pinheiro" -> e.is(Blocks.SPRUCE_LOG);
                case "betula" -> e.is(Blocks.BIRCH_LOG);
                case "selva" -> e.is(Blocks.JUNGLE_LOG);
                default -> e.is(Blocks.OAK_LOG);
            };
        }
        return switch (tarefaDetalhe) {
            case "ferro" -> e.is(Blocks.IRON_ORE) || e.is(Blocks.DEEPSLATE_IRON_ORE);
            case "ouro" -> e.is(Blocks.GOLD_ORE) || e.is(Blocks.DEEPSLATE_GOLD_ORE);
            case "diamante" -> e.is(Blocks.DIAMOND_ORE) || e.is(Blocks.DEEPSLATE_DIAMOND_ORE);
            case "pedra" -> e.is(Blocks.STONE);
            default -> e.is(Blocks.COAL_ORE) || e.is(Blocks.DEEPSLATE_COAL_ORE);
        };
    }

    private net.minecraft.core.GlobalPos chave(BlockPos p) {
        return net.minecraft.core.GlobalPos.of(level().dimension(), p.immutable());
    }

    private boolean deOutro(BlockPos p) {
        UUID dono = RESERVAS.get(chave(p));
        return dono != null && !dono.equals(getUUID());
    }

    private BlockPos procurarAlvo(int raio) {
        liberarReservas();
        BlockPos melhor = null; double dist = 1e18;
        BlockPos centro = areaA != null ? areaA : blockPosition();
        boolean madeira = tarefaTipo.equals("madeira");
        for (BlockPos pos : BlockPos.betweenClosed(centro.offset(-raio, -8, -raio), centro.offset(raio, 12, raio))) {
            double d = pos.distSqr(blockPosition());
            if (d >= dist || !level().hasChunkAt(pos) || !ehAlvo(level().getBlockState(pos))) continue;
            if (inalcançaveis.contains(pos) || deOutro(pos)) continue;
            if (madeira && arvore(pos).stream().anyMatch(this::deOutro)) continue;
            if (!madeira && !exposto(pos)) continue;
            dist = d; melhor = pos.immutable();
        }
        if (melhor != null) {
            if (madeira) for (BlockPos t : arvore(melhor)) RESERVAS.put(chave(t), getUUID());
            else RESERVAS.put(chave(melhor), getUUID());
        }
        return melhor;
    }

    /** Todos os troncos ligados, inclusive na diagonal. */
    private java.util.Set<BlockPos> arvore(BlockPos inicio) {
        java.util.ArrayDeque<BlockPos> fila = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> vistos = new java.util.HashSet<>();
        fila.add(inicio.immutable());
        vistos.add(inicio.immutable());
        while (!fila.isEmpty() && vistos.size() < 120) {
            BlockPos a = fila.poll();
            for (BlockPos v : BlockPos.betweenClosed(a.offset(-1, -1, -1), a.offset(1, 1, 1))) {
                if (!vistos.contains(v) && ehAlvo(level().getBlockState(v))) {
                    BlockPos fixo = v.immutable();
                    vistos.add(fixo);
                    fila.add(fixo);
                }
            }
        }
        return vistos;
    }

    private boolean exposto(BlockPos pos) {
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values())
            if (level().getBlockState(pos.relative(dir)).isAir()) return true;
        return false;
    }

    private BlockPos procurarBloco(Block bloco, int raio, boolean livreEmCima) {
        BlockPos melhor = null; double dist = 1e18;
        BlockPos centro = areaA == null ? blockPosition() : areaB == null ? areaA
                : new BlockPos((areaA.getX() + areaB.getX()) / 2, areaA.getY(), (areaA.getZ() + areaB.getZ()) / 2);
        int r = areaA != null && areaB != null
                ? Math.max(Math.abs(areaB.getX() - areaA.getX()), Math.abs(areaB.getZ() - areaA.getZ())) / 2 + 2 : raio;
        for (BlockPos pos : BlockPos.betweenClosed(centro.offset(-r, -4, -r), centro.offset(r, 4, r))) {
            if (!level().getBlockState(pos).is(bloco)) continue;
            if (livreEmCima && !level().getBlockState(pos.above()).isAir()) continue;
            double d = pos.distSqr(blockPosition());
            if (d < dist) { dist = d; melhor = pos.immutable(); }
        }
        return melhor;
    }

    void desistir(String motivo) {
        if (tarefaDoPlayer && solicitante != null && level() instanceof ServerLevel m) {
            ServerPlayer p = m.getServer().getPlayerList().getPlayer(solicitante);
            if (p != null) falarPerto(p, motivo);
        }
        tarefaTipo = null; tarefaDoPlayer = false; alvoBloco = null;
    }

    @Override public boolean hurt(DamageSource fonte, float qtd) {
        boolean ok = super.hurt(fonte, qtd);
        if (ok && !level().isClientSide && onGround() && random.nextFloat() < 0.3F
                && fonte.getDirectEntity() instanceof LivingEntity atacante && !getMainHandItem().isEmpty()) {
            Vec3 fuga = position().subtract(atacante.position()).multiply(1, 0, 1).normalize().scale(0.6);
            setDeltaMovement(fuga.x, 0.2, fuga.z);
            hurtMarked = true;
            gesticular(4);
        }
        if (ok && !level().isClientSide && fonte.getEntity() instanceof LivingEntity agressor
                && !(agressor instanceof Player) && getHealth() < 10 && !protegendo()) {
            fugindoTimer = 100; fugirDe = agressor.position(); tarefaTipo = null; setTarget(null);
        }
        if (ok && fonte.getEntity() instanceof ServerPlayer p) {
            ganharConfianca(p, -8);
            if (!p.isCreative() && !p.isSpectator()) Vida.agredido(this, p);
        }
        return ok;
    }

    @Override public void die(DamageSource fonte) {
        if (!level().isClientSide) {
            for (int i = 0; i < inventario.getContainerSize(); i++) {
                ItemStack s = inventario.getItem(i);
                if (!s.isEmpty()) spawnAtLocation(s);
            }
            inventario.clearContent();
        }
        super.die(fonte);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("nome", nome);
        tag.putString("sonho", sonho);
        tag.putBoolean("skinNova", true);
        if (guarda != null) { tag.putUUID("guarda", guarda); tag.putLong("guardaAte", guardaAte); }
        if (inimigo != null) tag.putUUID("inimigo", inimigo);
        if (!emprestimo.isEmpty()) tag.put("emprestimo", emprestimo.save(new CompoundTag()));
        if (pontoEspera != null) tag.putLong("pontoEspera", pontoEspera.asLong());
        tag.putInt("genero", entityData.get(GENERO));
        tag.putInt("pele", entityData.get(PELE));
        tag.putInt("personalidade", entityData.get(PERSONALIDADE));
        tag.putInt("fome", fome);
        tag.putInt("idade", idade);
        tag.putString("estadoCivil", estadoCivil);
        tag.putBoolean("casaFeita", casaFeita);
        tag.putBoolean("esperandoAqui", esperandoAqui);
        if (conjuge != null) tag.putString("conjuge", conjuge);
        if (casaPos != null) tag.putLong("casaPos", casaPos.asLong());
        tag.putInt("divida", divida);
        if (credor != null) tag.putUUID("credor", credor);
        ListTag itens = new ListTag();
        for (int i = 0; i < inventario.getContainerSize(); i++) {
            ItemStack s = inventario.getItem(i);
            if (!s.isEmpty()) { CompoundTag t = s.save(new CompoundTag()); t.putByte("slot", (byte) i); itens.add(t); }
        }
        tag.put("mochila", itens);
        CompoundTag conf = new CompoundTag();
        confianca.forEach((uuid, v) -> conf.putInt(uuid.toString(), v));
        tag.put("confianca", conf);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        nome = tag.getString("nome");
        sonho = tag.getString("sonho");
        if (tag.hasUUID("guarda")) { guarda = tag.getUUID("guarda"); guardaAte = tag.getLong("guardaAte"); }
        if (tag.hasUUID("inimigo")) inimigo = tag.getUUID("inimigo");
        if (tag.contains("emprestimo")) emprestimo = ItemStack.of(tag.getCompound("emprestimo"));
        if (tag.contains("pontoEspera")) pontoEspera = BlockPos.of(tag.getLong("pontoEspera"));
        entityData.set(GENERO, tag.getInt("genero"));
        entityData.set(PELE, tag.getInt("pele"));
        entityData.set(PERSONALIDADE, tag.getInt("personalidade"));
        fome = tag.getInt("fome");
        idade = tag.contains("idade") ? tag.getInt("idade") : 25;
        estadoCivil = tag.getString("estadoCivil").isEmpty() ? "Solteiro" : tag.getString("estadoCivil");
        casaFeita = tag.getBoolean("casaFeita");
        esperandoAqui = tag.getBoolean("esperandoAqui");
        conjuge = tag.getString("conjuge").isEmpty() ? null : tag.getString("conjuge");
        if (tag.contains("casaPos")) casaPos = BlockPos.of(tag.getLong("casaPos"));
        divida = tag.getInt("divida");
        if (tag.hasUUID("credor")) credor = tag.getUUID("credor");
        ListTag itens = tag.getList("mochila", 10);
        for (int i = 0; i < itens.size(); i++) {
            CompoundTag t = itens.getCompound(i);
            inventario.setItem(t.getByte("slot"), ItemStack.of(t));
        }
        CompoundTag conf = tag.getCompound("confianca");
        for (String chave : conf.getAllKeys()) {
            try { confianca.put(UUID.fromString(chave), conf.getInt(chave)); } catch (Exception ignored) {}
        }
        if (!nome.isEmpty()) atualizarNome();
        if (!tag.contains("skinNova"))
            entityData.set(PELE, random.nextInt(feminino() ? Skins.FEMININAS : Skins.MASCULINAS));
    }
}
