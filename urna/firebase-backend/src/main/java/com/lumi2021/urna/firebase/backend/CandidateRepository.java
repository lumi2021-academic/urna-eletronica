package com.ec_2025_1.urna.firebase.backend;

import java.util.Optional;
import java.util.List;

public interface CandidateRepository {
    Optional<CandidateInfo> buscarPorNumero(String cargo, String numero) throws Exception;
    List<CandidateInfo> listarPorCargo(String cargo) throws Exception;
}
