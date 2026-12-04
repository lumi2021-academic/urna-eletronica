
package com.lumi2021.urna.importador;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class LimparDadosVotacao {

    private static final String ELEICAO_PADRAO = "eleicao-001";
    private static final long TIMEOUT = 30;

    private record Candidato(
            DocumentReference referencia,
            String pokemonId,
            String cargo,
            String numero
    ) {}

    private LimparDadosVotacao() {}

    public static void main(String[] args) throws Exception {

        boolean gravar = false;

        for (String arg : args) {
            if ("--gravar".equals(arg)) {
                gravar = true;
            } else {
                throw new IllegalArgumentException(
                        "Uso: limparDadosVotacao [--gravar]"
                );
            }
        }

        String projeto = obrigatoria("FIREBASE_PROJECT_ID");

        String eleicaoId = System.getenv()
                .getOrDefault("ELEICAO_ID", ELEICAO_PADRAO);

        FirebaseOptions options = FirebaseOptions.builder()
                .setCredentials(
                        GoogleCredentials.getApplicationDefault()
                )
                .setProjectId(projeto)
                .build();

        FirebaseApp app = FirebaseApp.initializeApp(
                options,
                "limpeza-dados-votacao"
        );

        Firestore db = FirestoreClient.getFirestore(app);

        try {
            var eleicaoRef = db.collection("eleicoes")
                    .document(eleicaoId);

            DocumentSnapshot eleicao = eleicaoRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            validarEleicao(eleicao);

            // 1. Validar candidatos.
            var candidatosSnapshot = eleicaoRef
                    .collection("candidatos")
                    .get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            if (candidatosSnapshot.size() != 30) {
                throw new IllegalStateException(
                        "Esperados 30 candidatos, encontrados: "
                                + candidatosSnapshot.size()
                );
            }

            List<Candidato> candidatos = new ArrayList<>();
            Set<String> idsPokemon = new HashSet<>();
            Set<String> idsReservas = new HashSet<>();

            int vereadores = 0;
            int prefeitos = 0;

            for (QueryDocumentSnapshot doc :
                    candidatosSnapshot.getDocuments()) {

                String pokemonId = doc.getId();
                String pokemonCampo = doc.getString("pokemonId");
                String cargo = doc.getString("cargo");
                String numero = doc.getString("numero");
                Long votos = doc.getLong("votos");

                if (!pokemonId.matches("[0-9]{3}")
                        || !pokemonId.equals(pokemonCampo)
                        || !Boolean.TRUE.equals(doc.getBoolean("ativo"))
                        || numero == null
                        || votos == null
                        || votos < 0
                        || !Set.of("VEREADOR", "PREFEITO")
                                .contains(cargo)) {

                    throw new IllegalStateException(
                            "Candidato inconsistente: " + pokemonId
                    );
                }

                if (!idsPokemon.add(pokemonId)) {
                    throw new IllegalStateException(
                            "Pokemon duplicado: " + pokemonId
                    );
                }

                if ("VEREADOR".equals(cargo)) {
                    vereadores++;

                    if (!numero.matches("[0-9]{5}")) {
                        throw new IllegalStateException(
                                "Numero de vereador invalido: " + numero
                        );
                    }
                } else {
                    prefeitos++;

                    if (!numero.matches("[0-9]{2}")) {
                        throw new IllegalStateException(
                                "Numero de prefeito invalido: " + numero
                        );
                    }
                }

                String idReserva = cargo + "_" + numero;

                if (!idsReservas.add(idReserva)) {
                    throw new IllegalStateException(
                            "Numero duplicado: " + idReserva
                    );
                }

                candidatos.add(new Candidato(
                        doc.getReference(),
                        pokemonId,
                        cargo,
                        numero
                ));
            }

            if (vereadores != 15 || prefeitos != 15) {
                throw new IllegalStateException(
                        "Esperados 15 vereadores e 15 prefeitos. "
                                + "Encontrados: " + vereadores
                                + " vereadores e " + prefeitos + " prefeitos."
                );
            }

            // 2. Conferir as 30 reservas.
            var numerosRef = eleicaoRef.collection("numerosCandidatos");

            var reservasSnapshot = numerosRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            if (reservasSnapshot.size() != 30) {
                throw new IllegalStateException(
                        "Esperadas 30 reservas, encontradas: "
                                + reservasSnapshot.size()
                );
            }

            for (Candidato candidato : candidatos) {

                String idReserva =
                        candidato.cargo() + "_" + candidato.numero();

                DocumentSnapshot reserva = numerosRef
                        .document(idReserva)
                        .get()
                        .get(TIMEOUT, TimeUnit.SECONDS);

                boolean correta = reserva.exists()
                        && candidato.pokemonId().equals(
                                reserva.getString("pokemonId"))
                        && candidato.cargo().equals(
                                reserva.getString("cargo"))
                        && candidato.numero().equals(
                                reserva.getString("numero"));

                if (!correta) {
                    throw new IllegalStateException(
                            "Reserva ausente ou inconsistente: "
                                    + idReserva
                    );
                }
            }

            // 3. Conferir os dois documentos de apuracao.
            var apuracaoRef = eleicaoRef.collection("apuracao");

            DocumentReference apPrefeitoRef =
                    apuracaoRef.document("PREFEITO");

            DocumentReference apVereadorRef =
                    apuracaoRef.document("VEREADOR");

            DocumentSnapshot apPrefeito = apPrefeitoRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            DocumentSnapshot apVereador = apVereadorRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            validarApuracao(apPrefeito);
            validarApuracao(apVereador);

            // 4. Identificar as sessoes.
            var votacoesRef = eleicaoRef.collection("votacoes");

            var votacoesSnapshot = votacoesRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            List<DocumentReference> sessoes = new ArrayList<>();

            int pendentes = 0;
            int concluidas = 0;
            int canceladas = 0;

            for (QueryDocumentSnapshot sessao :
                    votacoesSnapshot.getDocuments()) {

                String status = sessao.getString("status");

                if ("PENDENTE".equals(status)) {
                    pendentes++;
                } else if ("CONCLUIDA".equals(status)) {
                    concluidas++;
                } else if ("CANCELADA".equals(status)) {
                    canceladas++;
                } else {
                    throw new IllegalStateException(
                            "Status de sessao desconhecido: "
                                    + sessao.getId() + " -> " + status
                    );
                }

                // Nao excluir documentos que tenham subcolecoes.
                if (sessao.getReference()
                        .listCollections()
                        .iterator()
                        .hasNext()) {

                    throw new IllegalStateException(
                            "A sessao " + sessao.getId()
                                    + " possui subcolecoes. "
                                    + "Limpeza interrompida."
                    );
                }

                sessoes.add(sessao.getReference());
            }

            // 5. Apresentar o plano.
            System.out.println("\n================================");
            System.out.println("SIMULACAO DA LIMPEZA");
            System.out.println("================================");

            System.out.println("Projeto: " + projeto);
            System.out.println("Eleicao: " + eleicaoId);
            System.out.println("Status: CONFIGURACAO");
            System.out.println("Ativa: false");

            System.out.println("\nCANDIDATOS");
            System.out.println("Total: " + candidatos.size());
            System.out.println("Vereadores: " + vereadores);
            System.out.println("Prefeitos: " + prefeitos);
            System.out.println("Acao: zerar campo votos");

            System.out.println("\nRESERVAS");
            System.out.println("Total: " + reservasSnapshot.size());
            System.out.println("Acao: preservar todas");

            System.out.println("\nVOTACOES");
            System.out.println("Total: " + sessoes.size());
            System.out.println("Pendentes: " + pendentes);
            System.out.println("Concluidas: " + concluidas);
            System.out.println("Canceladas: " + canceladas);
            System.out.println("Acao: excluir todas as sessoes");

            System.out.println("\nAPURACAO");
            System.out.println("Documentos: 2");
            System.out.println("PREFEITO: validos, brancos, nulos e total -> 0");
            System.out.println("VEREADOR: validos, brancos, nulos e total -> 0");

            System.out.println("\nPRESERVADOS");
            System.out.println("Eleitores: nenhuma alteracao");
            System.out.println("Partidos: nenhuma alteracao");
            System.out.println("Pokemons: nenhuma alteracao");
            System.out.println("Numeros de candidatos: nenhuma alteracao");
            System.out.println("Configuracao da eleicao: nenhuma alteracao");

            int totalOperacoes =
                    sessoes.size() + candidatos.size() + 2;

            System.out.println("\nTOTAL DE DOCUMENTOS AFETADOS: "
                    + totalOperacoes);

            if (!gravar) {
                System.out.println(
                        "\nSIMULACAO: nenhuma alteracao realizada."
                );
                return;
            }

            // 6. Revalidar a eleicao imediatamente antes da gravacao.
            DocumentSnapshot eleicaoAtual = eleicaoRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            validarEleicao(eleicaoAtual);

            // 7. Preparar lote atomico.
            WriteBatch lote = db.batch();

            for (DocumentReference sessao : sessoes) {
                lote.delete(sessao);
            }

            for (Candidato candidato : candidatos) {
                lote.update(candidato.referencia(), "votos", 0L);
            }

            Map<String, Object> contadoresZero = Map.of(
                    "validos", 0L,
                    "brancos", 0L,
                    "nulos", 0L,
                    "total", 0L
            );

            lote.update(apPrefeitoRef, contadoresZero);
            lote.update(apVereadorRef, contadoresZero);

            lote.commit().get(TIMEOUT, TimeUnit.SECONDS);

            System.out.println(
                    "\nLIMPEZA CONCLUIDA COM SUCESSO."
            );

            System.out.println("Sessoes excluidas: " + sessoes.size());
            System.out.println("Candidatos zerados: " + candidatos.size());
            System.out.println("Documentos de apuracao zerados: 2");
            System.out.println("Eleitores preservados.");

        } finally {
            db.close();
            app.delete();
        }
    }

    private static void validarEleicao(DocumentSnapshot eleicao) {

        if (!eleicao.exists()
                || !"MUNICIPAL".equals(
                        eleicao.getString("modalidade"))
                || !"CONFIGURACAO".equals(
                        eleicao.getString("status"))
                || !Boolean.FALSE.equals(
                        eleicao.getBoolean("ativa"))) {

            throw new IllegalStateException(
                    "Eleicao inexistente ou fora da fase CONFIGURACAO, "
                            + "ou com ativa diferente de false."
            );
        }
    }

    private static void validarApuracao(DocumentSnapshot doc) {

        if (!doc.exists()) {
            throw new IllegalStateException(
                    "Documento de apuracao inexistente: " + doc.getId()
            );
        }

        for (String campo :
                new String[]{"validos", "brancos", "nulos", "total"}) {

            Long valor = doc.getLong(campo);

            if (valor == null || valor < 0L) {
                throw new IllegalStateException(
                        "Contador invalido: "
                                + doc.getId() + "/" + campo
                );
            }
        }
    }

    private static String obrigatoria(String nome) {

        String valor = System.getenv(nome);

        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(
                    "Defina a variavel " + nome
            );
        }

        return valor;
    }
}
