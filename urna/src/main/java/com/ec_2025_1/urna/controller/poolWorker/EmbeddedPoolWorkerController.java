package com.ec_2025_1.urna.controller.poolWorker;

import com.ec_2025_1.urna.application.VotingServer;
import com.ec_2025_1.urna.platform.events.InputAction;
import com.ec_2025_1.urna.view.models.MesarioScreenModel;

import java.util.function.Consumer;

public class EmbeddedPoolWorkerController implements PoolWorkerController {

    private final VotingServer server;

    public EmbeddedPoolWorkerController(VotingServer server) {
        this.server = server;
    }

    public void handleInput(InputAction input) {
        server.handleMesarioInput(input);
    }
    public void setViewStateListener(Consumer<MesarioScreenModel> listener) {
        server.setMesarioStateListener(listener);
    }
}
