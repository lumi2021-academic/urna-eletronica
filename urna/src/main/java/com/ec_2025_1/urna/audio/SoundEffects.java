package com.ec_2025_1.urna.audio;

public interface SoundEffects {

    void play(UrnaSound sound);
    SoundEffects NONE = sound -> { };
}
