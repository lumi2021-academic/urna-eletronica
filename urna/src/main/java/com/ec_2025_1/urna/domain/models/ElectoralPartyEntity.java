package com.ec_2025_1.urna.domain.models;

public record ElectoralPartyEntity(
        String id,
        String numero,
        String nome,
        String sigla,
        boolean ativo
) { }
