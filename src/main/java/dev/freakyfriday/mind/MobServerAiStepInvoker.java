package dev.freakyfriday.mind;

/** Invokes Mob's native server AI decision phase without running shared physics. */
public interface MobServerAiStepInvoker {
    void freakyfriday$invokeServerAiStep();
}
