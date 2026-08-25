package gg.fotia.cosmetic.util;

import java.util.concurrent.atomic.AtomicReference;

public final class RuntimeState {
    private final AtomicReference<State> state = new AtomicReference<>(State.STARTING);

    public State current() {
        return state.get();
    }

    public boolean ready() {
        return state.get() == State.READY;
    }

    public void readyState() {
        state.set(State.READY);
    }

    public void stopping() {
        state.set(State.STOPPING);
    }

    public void failed() {
        state.set(State.FAILED);
    }

    public enum State {
        STARTING,
        READY,
        STOPPING,
        FAILED
    }
}
