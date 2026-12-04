package com.ec_2025_1.urna.application;

import com.ec_2025_1.urna.domain.CandidateRepository;
import com.ec_2025_1.urna.domain.models.ApuracaoResult;
import com.ec_2025_1.urna.domain.models.ApuracaoResult.CargoResult;
import com.ec_2025_1.urna.domain.models.VoteEntry;
import com.ec_2025_1.urna.domain.models.bulletinDocument.*;
import com.ec_2025_1.urna.utils.QrCode;
import com.ec_2025_1.urna.utils.Security;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class BallotBox {

    // Atributos
    private List<VoteEntry> voteEntries;
    private String municipality; // Municipio em que a Urna será utilizada.
    private int municipalityCode; // Código do municipio no qual a urna será usada.
    private LocalDateTime openingDateTime; // Data e hora do inicio da votação.
    private LocalDateTime closingDataTime; // Data e hora do encerramento da votação.
    private int electoralZone; // Zona eleitoral em que a urna será usada.
    private int section; // Seção eleitoral onde a urna será usada.
    private int eligibleVoters; // Quantidade total de votos elegiveis.
    private int copy;

    // Inicializa todos os atributos quando a urna for ativada
    public void initialize(
        String municipality,
        int municipalityCode,
        LocalDateTime openingDateTime,
        int electoralZon,
        int section,
        int eligibleVoters
    ) {
        this.municipality = municipality;
        this.municipalityCode = municipalityCode;
        this.openingDateTime = openingDateTime;
        this.closingDataTime = LocalDateTime.MIN;
        this.electoralZone = electoralZon;
        this.section = section;
        this.eligibleVoters = eligibleVoters;
        this.copy = 0;
    }

    public String getMunicipality(){
        return municipality;
    }

    public int getMunicipalityCode(){
        return municipalityCode;
    }

    public LocalDateTime getOpeningDateTime() {
        return openingDateTime;
    }

    public int getElectoralZone(){
        return electoralZone;
    }

    public int getSection(){
        return section;
    }

    public int getEligibleVoters(){
        return eligibleVoters;
    }


    public BulletinDocument emitBulletin(ApuracaoResult result, CandidateRepository candidates, LocalDateTime closing) {
        return emitBulletin(result, candidates, closing, false);
    }

    public BulletinDocument emitBulletin(
            ApuracaoResult result,
            CandidateRepository candidates,
            LocalDateTime closing, boolean partial
    ) {
        copy++;

        var builder = new BulletinBuilder();
        DateTimeFormatter date = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm:ss");

        builder.center(copy + "a. VIA", BulletinTextMode.Bold);
        builder.space();

        builder.center("Justiça Eleitoral Pokemon", BulletinTextMode.Bold);
        if (municipality != null && !municipality.isBlank()) builder.center(municipality);
        builder.space();

        builder.center(partial ? "Boletim de Urna - PARCIAL" : "Boletim de Urna");
        if (partial) builder.center("(votação em andamento)");
        builder.space();

        builder.center("Eleições municipais " + closing.getYear());
        builder.center("(" + closing.format(date) + ")");

        builder.row(new int[] { 28, 12 }, "Município", builder.padLeft(String.valueOf(municipalityCode), 12));
        builder.center(municipality);
        builder.row(new int[] { 28, 12 }, "Zona Eleitoral", builder.padLeft(String.valueOf(electoralZone), 12));
        builder.row(new int[] { 28, 12 }, "Sessão Eleitoral", builder.padLeft(String.valueOf(section), 12));
        builder.space();

        builder.row(new int[] { 28, 12 }, "Eleitores aptos", builder.padLeft(String.valueOf(eligibleVoters), 12));
        builder.row(new int[] { 20, 20 }, "Abertura", builder.padLeft(openingDateTime.format(time), 20));

        builder.row(new int[] { 20, 20 }, partial ? "Emitido em" : "Encerramento", builder.padLeft(closing.format(time), 20));
        builder.left("");

        builder.fillLine('=');

        for (Map.Entry<String, CargoResult> entry : result.porCargo().entrySet()) {
            CargoResult cargo = entry.getValue();
            builder.left("");
            builder.centerFill(entry.getKey(), '-', BulletinTextMode.Bold);

            builder.row(new int[] { 23, 1, 8, 1, 7 },
                    "Nome do candidato", "",
                    builder.padLeft("Num cand", 8), "",
                    builder.padLeft("Votos", 7));
            builder.space();

            List<Map.Entry<String, Long>> ranking = new ArrayList<>(cargo.votosPorNumero().entrySet());
            ranking.sort(Map.Entry.<String, Long>comparingByValue().reversed()
                    .thenComparing(Map.Entry.comparingByKey()));

            for (var candidate : ranking) {
                String name = candidates.buscarPorNumero(entry.getKey(), candidate.getKey())
                        .map(c -> c.nome().toUpperCase())
                        .orElse("(INATIVO)");
                builder.row(new int[] { 23, 1, 8, 1, 7 },
                        name, "",
                        builder.padLeft(candidate.getKey(), 8), "",
                        builder.padLeft(String.valueOf(candidate.getValue()), 7));
            }

            builder.fillLine('-');
            builder.row(new int[] { 28, 12 }, "Votos válidos", builder.padLeft(String.valueOf(cargo.validos()), 12));
            builder.row(new int[] { 28, 12 }, "Votos em branco", builder.padLeft(String.valueOf(cargo.brancos()), 12));
            builder.row(new int[] { 28, 12 }, "Votos nulos", builder.padLeft(String.valueOf(cargo.nulos()), 12));
            builder.row(BulletinTextMode.Bold, new int[] { 28, 12 }, "Total", builder.padLeft(String.valueOf(cargo.total()), 12));
        }

        builder.space();
        builder.centerFill(" BU DIGITAL ", '=');
        builder.space();

        builder.centerFill(" 01 / 02 ", '-');
        builder.space();
        builder.qrCode("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        builder.space();

        builder.centerFill(" 02 / 02 ", '-');
        builder.space();
        builder.qrCode("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        builder.space();

        builder.centerFill(" CERTIFICADO DIGITAL ", '=');

        builder.centerFill(" 01 / 01 ", '-');
        builder.space();
        builder.qrCode("https://www.youtube.com/watch?v=EddX9hnhDS4");
        builder.space();

        builder.left("ASSINATURA DIGITAL:");
        builder.left(Security.generateToken(128));

        return builder.toDocument();
    }

    private final class BulletinBuilder {
        private static final int BULLETIN_WIDTH = 40;

        private final List<BulletinElement> elements = new ArrayList<>();

        public void space() {
            elements.add(new BulletinEmptyLine());
        }

        public void left(String text) { left(text, BulletinTextMode.Normal); }
        public void left(String text, BulletinTextMode textMode) {
            if (text == null || text.isEmpty()) {
                elements.add(new BulletinLine(padRight("", BULLETIN_WIDTH), textMode));
                return;
            }

            for (int i = 0; i < text.length(); i += BULLETIN_WIDTH) {
                int end = Math.min(i + BULLETIN_WIDTH, text.length());
                String chunk = text.substring(i, end);
                elements.add(new BulletinLine(padRight(chunk, BULLETIN_WIDTH), textMode));
            }
        }

        public void right(String text) { right(text, BulletinTextMode.Normal); }
        public void right(String text, BulletinTextMode textMode) {
            elements.add(new BulletinLine(padLeft(text, BULLETIN_WIDTH), textMode));
        }

        public void center(String text) { centerFill(text, ' ', BulletinTextMode.Normal); }
        public void center(String text, BulletinTextMode textMode) { centerFill(text, ' ', textMode); }
        public void centerFill(String text, char fill) { centerFill(text, fill, BulletinTextMode.Normal); }
        public void centerFill(String text, char fill, BulletinTextMode textMode) {
            String value = truncate(text, BULLETIN_WIDTH);

            int totalPadding = BULLETIN_WIDTH - value.length();
            int leftPadding = totalPadding / 2;
            int rightPadding = totalPadding - leftPadding;

            var v = new StringBuilder()
                    .repeat(fill, leftPadding)
                    .append(value)
                    .repeat(fill, rightPadding)
                    .toString();

            elements.add(new BulletinLine(v, textMode));
        }

        public void fillLine(char c) {
            elements.add(new BulletinLine(Character.toString(c).repeat(BULLETIN_WIDTH), BulletinTextMode.Normal));
        }

        public void row(int[] widths, String... values) { row(BulletinTextMode.Normal, widths, values); }
        public void row(BulletinTextMode textMode, int[] widths, String... values) {
            if (widths.length != values.length) {
                throw new IllegalArgumentException("A quantidade de larguras deve corresponder à quantidade de valores.");
            }

            int totalWidth = 0;
            for (int width : widths) {
                if (width < 0) throw new IllegalArgumentException("A largura de uma coluna não pode ser negativa.");
                totalWidth += width;
            }

            if (totalWidth > BULLETIN_WIDTH) {
                throw new IllegalArgumentException("A largura total das colunas excede o boletim.");
            }

            var buffer = new StringBuilder();

            for (int i = 0; i < values.length; i++) {
                buffer.append(padRight(values[i], widths[i]));
            }

            elements.add(new BulletinLine(buffer.toString(), textMode));
        }

        public void qrCode(String url) {
            elements.add(new BulletinQrCode(QrCode.encode(url)));
        }

        public String padLeft(String text, int width) {
            String value = truncate(text, width);
            return " ".repeat(width - value.length()) + value;
        }

        public String padRight(String text, int width) {
            String value = truncate(text, width);
            return value + " ".repeat(width - value.length());
        }

        public String truncate(String text, int width) {
            String value = text == null ? "null" : text;

            if (width <= 0) return "";
            if (value.length() <= width) return value;
            return value.substring(0, width);
        }

        public BulletinDocument toDocument() {
            return new BulletinDocument(List.copyOf(elements));
        }
    }
}
