package com.zergatul.cheatutils.calculators;

import com.zergatul.cheatutils.common.Events;
import com.zergatul.cheatutils.common.events.BeforeAttackEvent;

public class AttackTracker {

    public static final AttackTracker INSTANCE = new AttackTracker();

    private boolean attacked;

    private AttackTracker() {
        Events.ClientTickStart.add(this::onClientTickStart);
        // should run last, so we don't catch attacks than are canceled by other modules
        Events.BeforeAttack.add(this::onBeforeAttack, 1000);
    }

    public boolean hasAttackedThisTick() {
        return attacked;
    }

    private void onClientTickStart() {
        attacked = false;
    }

    private void onBeforeAttack(BeforeAttackEvent event) {
        attacked = true;
    }
}