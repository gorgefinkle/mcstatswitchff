package dev.freakyfriday.mind;

/** Narrow access to JumpControl's pending command so exchanges do not replay an outgoing mind's jump. */
public interface JumpControlStateAccess {
    void freakyfriday$setPendingJump(boolean pending);
}
