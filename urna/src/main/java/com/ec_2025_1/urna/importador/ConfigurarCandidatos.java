package com.ec_2025_1.urna.importador;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.WriteBatch;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class ConfigurarCandidatos {
    private static final String ELEICAO_PADRAO = "eleicao-001";
    private static final String CSV_PADRAO = "dados/candidatos_exemplo.csv";
    private static final long TIMEOUT = 20;

    private record Linha(String pokemonId, String cargo, String numero) {}
    private record Pendencia(Linha linha, String partidoId) {}

    private ConfigurarCandidatos() {}

    public static void main(String[] args) throws Exception {
        boolean gravar = false;
        String arquivo = CSV_PADRAO;
        for (String arg : args) {
            if ("--gravar".equals(arg)) gravar = true;
            else if (arg.startsWith("--arquivo=")) arquivo = arg.substring("--arquivo=".length());
            else throw new IllegalArgumentException("Uso: configurarCandidatos [--arquivo=arquivo.csv] [--gravar]");
        }
        List<Linha> linhas = lerArquivo(Path.of(arquivo));
        String projeto = obrigatoria("FIREBASE_PROJECT_ID");
        String eleicaoId = System.getenv().getOrDefault("ELEICAO_ID", ELEICAO_PADRAO);
        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(GoogleCredentials.getApplicationDefault())
                .setProjectId(projeto)
                .build();
        FirebaseApp app = FirebaseApp.initializeApp(options, "configuracao-candidatos");
        Firestore db = FirestoreClient.getFirestore(app);
        try {
            var eleicao = db.collection("eleicoes").document(eleicaoId);
            var eleicaoAtual = eleicao.get().get(TIMEOUT, TimeUnit.SECONDS);
            if (!eleicaoAtual.exists() || !"MUNICIPAL".equals(eleicaoAtual.getString("modalidade"))
                    || !"CONFIGURACAO".equals(eleicaoAtual.getString("status"))
                    || Boolean.TRUE.equals(eleicaoAtual.getBoolean("ativa"))) {
                throw new IllegalStateException("Eleicao inexistente, nao municipal, ou fora da fase CONFIGURACAO.");
            }

            var candidatosRef = eleicao.collection("candidatos");
            var existentes = candidatosRef.get().get(TIMEOUT, TimeUnit.SECONDS).getDocuments();
            
            Map<String, DocumentSnapshot> existentesPorPokemon = new HashMap<>();

            for (DocumentSnapshot doc : existentes) {
                existentesPorPokemon.put(doc.getId(), doc);
            }

            List<Pendencia> pendentes = new ArrayList<>();
            Set<String> pokemonsDoCsv = new HashSet<>();
            Set<String> numerosDoCsv = new HashSet<>();

            for (Linha linha : linhas) {
                DocumentSnapshot pokemon = db.collection("pokemons")
                        .document(linha.pokemonId())
                        .get().get(TIMEOUT, TimeUnit.SECONDS);

                if (!pokemon.exists()
                        || !Boolean.TRUE.equals(pokemon.getBoolean("disponivel"))) {
                    throw new IllegalStateException(
                            "Pokemon inexistente ou indisponivel: " + linha.pokemonId());
                }

                String partidoId = pokemon.getString("partidoId");
                String tipoPrimario = pokemon.getString("tipoPrimario");

                if (partidoId == null || !partidoId.equals(tipoPrimario)) {
                    throw new IllegalStateException(
                            "Partido inconsistente no Pokemon " + linha.pokemonId());
                }

                DocumentSnapshot partido = db.collection("partidos")
                        .document(partidoId)
                        .get().get(TIMEOUT, TimeUnit.SECONDS);

                if (!partido.exists()
                        || !Boolean.TRUE.equals(partido.getBoolean("ativo"))) {
                    throw new IllegalStateException(
                            "Partido inexistente ou inativo: " + partidoId);
                }

                String numeroPartido = partido.getString("numero");

                String numeroEsperado = linha.cargo().equals("PREFEITO")
                        ? numeroPartido
                        : numeroPartido + linha.pokemonId();

                if (numeroPartido == null
                        || !linha.numero().equals(numeroEsperado)) {
                    throw new IllegalStateException(
                            "Numero eleitoral incorreto para Pokemon "
                            + linha.pokemonId()
                            + ". Esperado: " + numeroEsperado
                            + ", recebido: " + linha.numero());
                }

                if (!pokemonsDoCsv.add(linha.pokemonId())) {
                    throw new IllegalStateException(
                            "Pokemon duplicado no CSV: " + linha.pokemonId());
                }

                String chaveNumero = linha.cargo() + ":" + linha.numero();

                if (!numerosDoCsv.add(chaveNumero)) {
                    throw new IllegalStateException(
                            "Numero duplicado no CSV: " + linha.numero());
                }

                pendentes.add(new Pendencia(linha, partidoId));
            }

            System.out.printf(
                    "Projeto %s, eleicao %s. %d candidatos validados.%n",
                    projeto, eleicaoId, pendentes.size());

            System.out.println("\nCANDIDATOS QUE SERAO CADASTRADOS:");

            for (Pendencia item : pendentes) {
                System.out.printf(
                        "Pokemon %s -> %s (%s), partido %s%n",
                        item.linha().pokemonId(),
                        item.linha().cargo(),
                        item.linha().numero(),
                        item.partidoId());
            }

            List<String> removidos = existentes.stream()
                    .map(DocumentSnapshot::getId)
                    .filter(id -> !pokemonsDoCsv.contains(id))
                    .toList();

            System.out.println("\nDOCUMENTOS ANTIGOS QUE SERAO REMOVIDOS:");

            for (String id : removidos) {
                System.out.println("REMOVER: " + id);
            }

            System.out.printf(
                    "\nResumo: %d candidatos novos/atualizados, %d documentos removidos.%n",
                    pendentes.size(), removidos.size());

            if (!gravar) {
                System.out.println(
                        "\nSIMULACAO: nenhuma alteracao foi realizada no Firebase.");
                System.out.println("Revise os dados antes de usar --gravar.");
                return;
            }

            WriteBatch lote = db.batch();

            for (Pendencia item : pendentes) {
                Linha c = item.linha();

                Map<String, Object> dados = new HashMap<>();
                dados.put("pokemonId", c.pokemonId());
                dados.put("partidoId", item.partidoId());
                dados.put("cargo", c.cargo());
                dados.put("numero", c.numero());
                dados.put("ativo", true);
                dados.put("votos", 0L);

                lote.set(candidatosRef.document(c.pokemonId()), dados);
            }

            for (String id : removidos) {
                lote.delete(candidatosRef.document(id));
            }

            lote.commit().get(TIMEOUT, TimeUnit.SECONDS);

            System.out.printf(
                    "\nSUBSTITUICAO CONCLUIDA: %d candidatos gravados e %d documentos antigos removidos.%n",
                    pendentes.size(), removidos.size());
        } finally {
            db.close();
            app.delete();
        }
    }
    private static List<Linha> lerArquivo(Path arquivo) throws Exception {
        List<String> linhas = Files.readAllLines(arquivo, StandardCharsets.UTF_8);
        if (linhas.isEmpty() || !"pokemonId,cargo,numero".equals(linhas.get(0).strip())) {
            throw new IllegalArgumentException("Cabecalho esperado: pokemonId,cargo,numero");
        }
        var saida = new ArrayList<Linha>();
        Set<String> pokemons = new HashSet<>();
        Set<String> numeros = new HashSet<>();
        for (int i = 1; i < linhas.size(); i++) {
            if (linhas.get(i).isBlank()) continue;
            String[] c = linhas.get(i).trim().split(",", -1);
            if (c.length != 3) throw new IllegalArgumentException("CSV invalido na linha " + (i + 1));
            Linha item = new Linha(c[0].trim(), c[1].trim(), c[2].trim());
            if (!item.pokemonId().matches("[0-9]{3}")
                    || !(item.cargo().equals("VEREADOR") && item.numero().matches("[0-9]{5}")
                      || item.cargo().equals("PREFEITO") && item.numero().matches("[0-9]{2}"))) {
                throw new IllegalArgumentException("Pokemon, cargo ou numero invalido na linha " + (i + 1));
            }
            if (!pokemons.add(item.pokemonId()) || !numeros.add(item.cargo() + ":" + item.numero())) {
                throw new IllegalArgumentException("Pokemon ou numero duplicado na linha " + (i + 1));
            }
            saida.add(item);
        }
        if (saida.isEmpty() || saida.size() > 151) throw new IllegalArgumentException("Informe de 1 a 151 candidatos.");
        return saida;
    }

    private static String obrigatoria(String nome) {
        String v = System.getenv(nome);
        if (v == null || v.isBlank()) throw new IllegalStateException("Defina " + nome);
        return v;
    }
}
