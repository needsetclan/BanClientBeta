package thunder.hack.events.impl;

import thunder.hack.events.Event;

public class EventKeyboardInput extends Event {
    private Boolean sneakingOverride;

    public void setSneaking(boolean sneaking) {
        this.sneakingOverride = sneaking;
    }

    public Boolean getSneakingOverride() {
        return sneakingOverride;
    }
}