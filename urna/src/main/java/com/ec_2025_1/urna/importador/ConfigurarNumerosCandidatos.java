
package com.ec_2025_1.urna.importador;

import com.google.auth.oauth2.GoogleCredentials;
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

public final class ConfigurarNumerosCandidatos {

    private static final String ELEICAO_PADRAO = "eleicao-001";
    private static final long TIMEOUT = 30;

    private record Reserva(
            String id,
            String pokemonId,
            String cargo,
            String numero
    ) {}

    private ConfigurarNumerosCandidatos() {}

    public static void main(String[] args) throws Exception {

        boolean gravar = false;

        for (String arg : args) {
            if ("--gravar".equals(arg)) {
                gravar = true;
            } else {
                throw new IllegalArgumentException(
                        "Uso: configurarNumerosCandidatos [--gravar]"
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
                "configuracao-numeros-candidatos"
        );

        Firestore db = FirestoreClient.getFirestore(app);

        try {
            var eleicaoRef = db.collection("eleicoes")
                    .document(eleicaoId);

            DocumentSnapshot eleicao = eleicaoRef.get()
                    .get(TIMEOUT, TimeUnit.SECONDS);

            if (!eleicao.exists()
                    || !"MUNICIPAL".equals(
                            eleicao.getString("modalidade"))
                    || !"CONFIGURACAO".equals(
                            eleicao.getString("status"))
                    || Boolean.TRUE.equals(
                            eleicao.getBoolean("ativa"))) {

                throw new IllegalStateException(
                        "Eleicao inexistente ou fora da fase CONFIGURACAO."
                );
            }

            var candidatos = eleicaoRef.collection("candidatos")
                    .get()
                    .get(TIMEOUT, TimeUnit.SECONDS)
                    .getDocuments();

            if (candidatos.size() != 30) {
                throw new IllegalStateException(
                        "Esperados 30 candidatos, encontrados: "
                                + candidatos.size()
                );
            }

            List<Reserva> reservas = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            Set<String> pokemons = new HashSet<>();

            int vereadores = 0;
            int prefeitos = 0;

            for (QueryDocumentSnapshot candidato : candidatos) {

                String pokemonId = candidato.getId();
                String pokemonCampo = candidato.getString("pokemonId");
                String cargo = candidato.getString("cargo");
                String numero = candidato.getString("numero");

                if (!pokemonId.matches("[0-9]{3}")
                        || !pokemonId.equals(pokemonCampo)
                        || numero == null
                        || !Set.of("VEREADOR", "PREFEITO")
                                .contains(cargo)) {

                    throw new IllegalStateException(
                            "Candidato invalido: " + pokemonId
                    );
                }

                if (!pokemons.add(pokemonId)) {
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

                if (!ids.add(idReserva)) {
                    throw new IllegalStateException(
                            "Reserva duplicada: " + idReserva
                    );
                }

                reservas.add(new Reserva(
                        idReserva,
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

            var numerosRef = eleicaoRef.collection("numerosCandidatos");

            List<Reserva> faltantes = new ArrayList<>();
            List<String> existentes = new ArrayList<>();

            for (Reserva reserva : reservas) {

                DocumentSnapshot atual = numerosRef
                        .document(reserva.id())
                        .get()
                        .get(TIMEOUT, TimeUnit.SECONDS);

                if (atual.exists()) {

                    boolean correto =
                            reserva.pokemonId().equals(
                                    atual.getString("pokemonId"))
                            && reserva.cargo().equals(
                                    atual.getString("cargo"))
                            && reserva.numero().equals(
                                    atual.getString("numero"));

                    if (!correto) {
                        throw new IllegalStateException(
                                "Reserva inconsistente: "
                                        + reserva.id()
                                        + ". Nenhuma gravacao foi realizada."
                        );
                    }

                    existentes.add(reserva.id());

                } else {
                    faltantes.add(reserva);
                }
            }

            System.out.println("\nELEICAO: " + eleicaoId);
            System.out.println("Candidatos: " + reservas.size());
            System.out.println("Vereadores: " + vereadores);
            System.out.println("Prefeitos: " + prefeitos);

            System.out.println("\nRESERVAS JA CORRETAS:");

            for (String id : existentes) {
                System.out.println("OK: " + id);
            }

            System.out.println("\nRESERVAS QUE SERAO CRIADAS:");

            for (Reserva reserva : faltantes) {
                System.out.printf(
                        "CRIAR: %s -> Pokemon %s%n",
                        reserva.id(),
                        reserva.pokemonId()
                );
            }

            System.out.printf(
                    "\nResumo: %d existentes, %d faltantes.%n",
                    existentes.size(),
                    faltantes.size()
            );

            if (!gravar) {
                System.out.println(
                        "\nSIMULACAO: nenhuma alteracao realizada."
                );
                System.out.println(
                        "Revise os dados antes de usar --gravar."
                );
                return;
            }

            WriteBatch lote = db.batch();

            for (Reserva reserva : faltantes) {

                lote.create(
                        numerosRef.document(reserva.id()),
                        Map.of(
                                "pokemonId", reserva.pokemonId(),
                                "cargo", reserva.cargo(),
                                "numero", reserva.numero()
                        )
                );
            }

            if (!faltantes.isEmpty()) {
                lote.commit().get(TIMEOUT, TimeUnit.SECONDS);
            }

            System.out.printf(
                    "\nCONCLUIDO: %d reservas existentes preservadas "
                            + "e %d novas reservas criadas.%n",
                    existentes.size(),
                    faltantes.size()
            );

        } finally {
            db.close();
            app.delete();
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
