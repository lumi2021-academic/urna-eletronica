package com.ec_2025_1.urna.firebase.backend;

import java.util.List;

public record VotacaoRequest(String sessaoId, List<VotoRequest> votos) { }
