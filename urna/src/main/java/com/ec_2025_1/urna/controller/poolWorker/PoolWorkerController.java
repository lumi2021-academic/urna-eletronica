package com.ec_2025_1.urna.controller.poolWorker;

import com.ec_2025_1.urna.platform.events.InputAction;
import com.ec_2025_1.urna.view.models.MesarioScreenModel;

import java.util.function.Consumer;

public interface PoolWorkerController {
    void handleInput(InputAction input);
    public void setViewStateListener(Consumer<MesarioScreenModel> listener);
}
