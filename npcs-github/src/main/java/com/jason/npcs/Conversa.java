package com.jason.npcs;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Random;

/** Diálogos com personalidade, sentimento e observação do momento. */
public class Conversa {
    private static final Random R = new Random();
    private static final java.util.Map<Integer, String> ASSUNTO = new java.util.HashMap<>();
    private static final java.util.Map<Integer, String> ULTIMA_FALA = new java.util.HashMap<>();

    private static String escolher(String... opcoes) { return opcoes[R.nextInt(opcoes.length)]; }

    private static String tom(Npc npc, String base) {
        if (R.nextDouble() > 0.12) return base; // sem repetir bordao toda hora
        return switch (npc.personalidade()) {
            case "alegre" -> base + escolher(" Que dia bom, né?", " Adoro quando você aparece!");
            case "timida" -> escolher("E-eu... ", "Ah, hmm... ") + base;
            case "corajosa" -> base + escolher(" E se aparecer monstro, eu dou conta.", " Pode vir que eu aguento.");
            case "gananciosa" -> base + escolher(" Falando nisso, esmeraldas são sempre bem-vindas...", " Tudo tem seu preço, sabe?");
            case "gentil" -> base + escolher(" Se precisar de algo, é só pedir.", " Cuide-se, tá?");
            default -> base + escolher(" Enfim...", " Tá, tá, continua...");
        };
    }

    /** Sentidos: o que o NPC ve, ouve e sente agora. */
    private static String sentidos(Npc npc) {
        var perto = npc.level().getEntities(npc, npc.getBoundingBox().inflate(16));
        long animais = perto.stream().filter(e -> e instanceof net.minecraft.world.entity.animal.Animal).count();
        long monstros = perto.stream().filter(e -> e instanceof net.minecraft.world.entity.monster.Monster).count();
        long pessoas = perto.stream().filter(e -> e instanceof Npc).count();
        String bioma = npc.level().getBiome(npc.blockPosition()).unwrapKey()
                .map(k -> k.location().getPath()).orElse("desconhecido");
        if (monstros > 0) return "Consigo ouvir " + monstros + " monstro(s) por perto, tô de olho.";
        if (npc.level().isThundering()) return "Essa trovoada tá me deixando tensa, o céu tá bravo hoje.";
        if (npc.level().isRaining()) return "O cheiro de terra molhada tá forte com essa chuva.";
        if (animais > 0) return "Tem " + animais + " animal(is) pastando aqui perto, dá pra ouvir eles.";
        if (pessoas > 0) return "Tem mais " + pessoas + " pessoa(s) da vila aqui por perto.";
        return switch (bioma) {
            case "plains", "sunflower_plains" -> "Essa planície aberta me dá uma paz, dá pra ver longe.";
            case "forest", "birch_forest", "dark_forest" -> "O cheiro das árvores aqui é bom, mas a sombra esconde coisa.";
            case "desert" -> "Esse calor do deserto seca a garganta rapidinho.";
            case "snowy_plains", "snowy_taiga" -> "Tá um frio de rachar aqui, preciso de fogueira logo.";
            case "beach", "ocean", "river" -> "O barulho da água aqui perto acalma qualquer um.";
            default -> "O lugar aqui tem um cheiro próprio, já me acostumei.";
        };
    }

    private static String observacao(Npc npc, ServerPlayer p) {
        long hora = npc.level().getDayTime() % 24000;
        if (npc.level().isRaining()) return "Essa chuva tá molhando tudo, queria um teto agora.";
        if (hora > 12500 && hora < 23000) return "Já é noite... ouvi uns barulhos estranhos lá fora.";
        if (npc.fome <= 6) return "Meu estômago tá roncando, preciso comer alguma coisa.";
        if (npc.getHealth() < 10) return "Ainda tô me recuperando, não tô nos meus melhores dias.";
        if (hora < 1000) return "Acabei de acordar, o sol tá nascendo bonito hoje.";
        if (npc.confiancaDe(p) >= 60) return "Você já é praticamente da família pra mim.";
        if (npc.confiancaDe(p) < 0) return "Ainda não esqueci o que você fez comigo.";
        return escolher("O vento tá gostoso hoje.", "Vi umas flores novas por aqui mais cedo.",
                "A vila tá tranquila hoje, do jeito que eu gosto.", "Tava pensando na vida antes de você chegar.");
    }

    /** Minusculas, sem acento nem pontuacao, com espacos nas pontas: permite achar palavras inteiras. */
    static String limpar(String s) {
        String n = java.text.Normalizer.normalize(s.toLowerCase(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", " ").trim();
        return " " + n.replaceAll("\\bvc\\b", "voce").replaceAll("\\btbm?\\b", "tambem").replaceAll("\\bpq\\b", "por que") + " ";
    }

    private static final String[][] INTENCOES = {
        {"estado", "como voce esta", "como vc ta", "como voce ta", "tudo bem", "tudo bom", "como vai", "ta bem", "esta bem"},
        {"sonho", "sonho", "sonhos", "desejo"},
        {"oi", "oi", "ola", "eae", "opa", "salve", "bom dia", "boa tarde", "boa noite", "fala ai"},
        {"nome", "seu nome", "como se chama", "quem e voce", "qual o nome"},
        {"idade", "quantos anos", "sua idade", "idade"},
        {"amor", "casado", "casada", "solteiro", "solteira", "namora", "marido", "esposa", "casar", "namorado", "namorada"},
        {"fazendo", "fazendo o que", "o que esta fazendo", "o que ta fazendo", "ta fazendo", "esta fazendo"},
        {"fome", "fome", "comer", "comida", "comeu"},
        {"medo", "medo", "monstro", "monstros", "zumbi", "creeper", "perigo"},
        {"casa", "sua casa", "onde mora", "mora", "vila", "aldeia", "cabana"},
        {"trabalho", "trabalho", "trabalhar", "tarefa", "me ajuda", "ajudar", "madeira", "minerar", "plantar", "cacar", "construir"},
        {"pagar", "esmeralda", "esmeraldas", "preco", "quanto custa", "pagamento", "divida", "devo"},
        {"amizade", "confianca", "confia", "amigo", "amiga", "gosta de mim"},
        {"equip", "espada", "arco", "escudo", "armadura", "arma", "inventario", "mochila"},
        {"elogio", "bonita", "bonito", "linda", "lindo", "amo voce", "te amo", "gosto de voce", "legal voce"},
        {"ofensa", "burro", "burra", "feio", "feia", "idiota", "cala a boca", "odeio voce", "inutil"},
        {"obrigado", "obrigado", "obrigada", "valeu", "agradeco"},
        {"tchau", "tchau", "adeus", "ate mais", "ate logo", "falou"},
        {"clima", "tempo", "chuva", "chovendo", "sol", "noite", "dia"},
        {"gosto", "voce gosta", "gosta de", "favorito", "favorita", "prefere"},
    };

    static String responder(Npc npc, ServerPlayer p, String texto) {
        String t = limpar(texto);
        String assunto = ASSUNTO.getOrDefault(npc.getId(), "");
        String achado = "";
        int melhor = 0;
        for (String[] grupo : INTENCOES) {
            int pontos = 0;
            for (int i = 1; i < grupo.length; i++)
                if (t.contains(" " + grupo[i] + " ")) pontos += grupo[i].length();
            if (grupo[0].equals("oi")) pontos = Math.min(pontos, 1); // cumprimento nunca vence a pergunta
            if (pontos > melhor) { melhor = pontos; achado = grupo[0]; }
        }
        boolean porque = contem(t, " por que ", " porque ", " como assim ", " nao entendi ");
        boolean mais = contem(t, " continua ", " conta mais ", " e depois ", " serio ", " e voce ", " fala mais ");
        if ((porque || mais) && !assunto.isEmpty() && melhor < 4) return seguir(npc, p, assunto, porque);
        if (!achado.isEmpty() && !achado.equals("oi") && !achado.equals("obrigado")) ASSUNTO.put(npc.getId(), achado);
        String jogador = p.getName().getString();
        boolean f = npc.feminino();
        return switch (achado) {
            case "sonho" -> "Meu sonho é " + npc.sonho + ". E o seu?";
            case "estado" -> npc.fome <= 6 ? "Com fome, pra ser " + (f ? "sincera" : "sincero") + ". E você?"
                    : npc.getHealth() < 10 ? "Meio " + (f ? "machucada" : "machucado") + ", mas vou melhorar. E você?"
                    : "Estou bem! E você, " + jogador + "?";
            case "oi" -> escolher("Oi, " + jogador + "! Como você está?", "Opa, " + jogador + "! No que posso ajudar?");
            case "nome" -> "Meu nome é " + npc.nome + ".";
            case "idade" -> "Tenho " + npc.idade + " anos.";
            case "amor" -> npc.conjuge != null ? "Sou " + (f ? "casada" : "casado") + " com " + npc.conjuge + "."
                    : npc.estadoCivil.equals("Casado") ? "Sou " + (f ? "casada" : "casado") + "."
                    : "Ainda sou " + (f ? "solteira" : "solteiro") + ". Por que a pergunta?";
            case "fazendo" -> npc.tarefaTipo != null ? "Estou no serviço de " + npc.tarefaTipo + " (" + npc.tarefaDetalhe
                    + "), já fiz " + npc.progresso + " de " + npc.meta + "." : "Agora nada, estou conversando com você.";
            case "fome" -> npc.fome <= 6 ? "Estou com muita fome. Aceito um pão ou uma maçã!" : "Não, já comi. Obrigad" + (f ? "a" : "o") + " por perguntar.";
            case "medo" -> npc.personalidade().equals("corajosa") ? "Monstro não me assusta, é só eu estar com uma espada."
                    : "Tenho um pouco de medo, principalmente de creeper.";
            case "casa" -> npc.casaFeita ? "Tenho minha cabana, construí com a madeira que juntei." : "Ainda não tenho casa. Quero juntar madeira pra fazer uma cabana.";
            case "trabalho" -> "Posso sim. Feche a conversa, clique em Ações e escolha o serviço e a quantidade.";
            case "pagar" -> npc.divida > 0 ? "Você me deve " + npc.divida + " esmeraldas." : "Você não me deve nada.";
            case "amizade" -> "Minha confiança em você está em " + npc.confiancaDe(p) + " de 100. Presentes e conversa ajudam.";
            case "equip" -> "Pode equipar pelo botão Inventário, se eu já confiar em você.";
            case "elogio" -> { npc.ganharConfianca(p, 2); yield "Ah, obrigad" + (f ? "a" : "o") + "! Você também é uma boa companhia."; }
            case "ofensa" -> { npc.ganharConfianca(p, -5); yield "Não precisava falar assim."; }
            case "obrigado" -> "De nada, " + jogador + "!";
            case "tchau" -> "Até mais, " + jogador + ". Se cuida!";
            case "clima" -> observacao(npc, p);
            case "gosto" -> "Gosto de " + switch (npc.personalidade()) {
                case "alegre" -> "dia de sol e boa conversa";
                case "timida" -> "ficar num canto quieto vendo o pôr do sol";
                case "corajosa" -> "explorar caverna";
                case "gananciosa" -> "esmeraldas, claro";
                case "gentil" -> "ajudar quem precisa";
                default -> "quando não me fazem pergunta difícil";
            } + ". E você, do que gosta?";
            default -> t.contains(" eu ") || t.contains(" meu ") || t.contains(" minha ")
                    ? "Entendi. E como você se sente com isso?"
                    : "Essa eu não sei responder direito. Pode perguntar de outro jeito?";
        };
    }

    private static String seguir(Npc npc, ServerPlayer p, String assunto, boolean porque) {
        return switch (assunto) {
            case "medo" -> "Porque de noite eles aparecem do nada, e uma explosão acaba com tudo.";
            case "fome" -> "Porque trabalho o dia inteiro e nem sempre sobra comida na mochila.";
            case "casa" -> "Uma casa protege de noite. Sem ela eu monto acampamento.";
            case "trabalho" -> "É assim que vivo: faço o serviço, entrego e recebo esmeraldas.";
            case "amor" -> "Coisas do coração... com o tempo e um anel de prata, quem sabe.";
            case "estado" -> observacao(npc, p);
            default -> porque ? "Porque é assim que eu vejo, vivendo aqui." : "Não tenho muito mais pra contar sobre isso. Qual parte você quer saber?";
        };
    }

    private static boolean contem(String t, String... palavras) {
        for (String p : palavras) if (t.contains(p)) return true;
        return false;
    }

    public static String agradecer(Npc npc, Item item) {
        if (item == Items.GOLDEN_APPLE) return tom(npc, "Uma maçã dourada?! Você é incrível, obrigada!");
        if (item == Items.DIAMOND) return tom(npc, "Um diamante pra mim? Vou guardar com carinho!");
        if (item == Items.APPLE) return tom(npc, "Maçã! Adoro. Obrigada pelo presente.");
        if (item == Items.EMERALD) return tom(npc, "Esmeralda sempre cai bem. Obrigada!");
        return tom(npc, "Obrigada pelo presente, de verdade.");
    }

    public static String aoAceitarTarefa(Npc npc, String tipo, String detalhe) {
        String oque = switch (tipo) {
            case "plantar" -> "plantar " + detalhe;
            case "construir" -> detalhe.equals("cabana") ? "construir a cabana" : "montar o acampamento";
            case "cacar" -> "caçar " + detalhe;
            case "minerar" -> "minerar " + detalhe;
            case "madeira" -> "pegar madeira de " + detalhe;
            case "pescar" -> "pescar";
            default -> "fazer isso";
        };
        return tom(npc, escolher("Pode deixar, vou " + oque + " agora mesmo.",
                "Beleza, " + oque + " é comigo. Já volto com o serviço feito."));
    }

    public static String aoReceberPagamento(Npc npc) {
        return tom(npc, escolher("Recebido! Prazer fazer negócio com você.",
                "Perfeito, pagamento certinho. Quando precisar, é só chamar."));
    }

    public static String papoEntreNpcs(Npc a, Npc b) {
        return escolher(
                "Ei, " + b.nome + ", viu como o dia tá bonito?",
                b.nome + ", você também ouviu aquele barulho ontem à noite?",
                "Tô pensando em plantar mais trigo, " + b.nome + ". O que acha?",
                b.nome + ", se eu caçar um porco, a gente divide a carne?",
                "Cuidado com os creepers hoje, " + b.nome + ".",
                b.nome + ", sua fogueira de ontem tava ótima, dormi que nem pedra.");
    }
}
