package com.ec_2025_1.urna.integration;

import java.util.List;

public record VotacaoData(
        String sessaoId,
        List<VotoData> votos
) {
}
