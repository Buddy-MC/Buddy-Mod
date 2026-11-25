package com.buddymc.buddy.task.inventory;

import com.buddymc.buddy.gear.Wardrobe;
import com.buddymc.buddy.task.base.AbstractCompanionTask;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.task.TaskState;


/**
 * {@code gear wear} and {@code gear hold} on the player body: runs {@link Wardrobe#wear} in the body's task slot. The
 * wearing, the auto-choosing of a slot and the refusals all live there; this task only carries the
 * outcome into the result envelope. One-tick (all work in {@link #onStart()}).
 *
 * <p>Nothing is "used" (right-clicked) here: equipping moves an item between the backpack and the
 * body, so it never pours a bucket or throws a snowball.
 */
public final class EquipCompanionTask extends AbstractCompanionTask<EquipTaskRecord, com.buddymc.buddy.gear.Wardrobe.Change> {

    private Wardrobe.Outcome outcome;

    public EquipCompanionTask(BuddyPlayer player, EquipTaskRecord record) {
        super(player, record);
    }

    @Override
    protected void onStart() {
        outcome = Wardrobe.wear(player, r.which, r.slot);
        if (outcome.ok()) {
            succeed();
        } else {
            fail(outcome.message(), outcome.failure());
        }
    }

    @Override
    protected TaskState onTick() {
        return TaskState.FAILED;   // onStart always parks a terminal first
    }

    /** No nav / overlay to release. */
    @Override
    protected void cleanup() {}

    @Override
    protected com.buddymc.buddy.gear.Wardrobe.Change value() {
        return outcome == null ? null : outcome.change();
    }

    @Override
    protected String successMessage() {
        return outcome.message();
    }

    @Override
    protected String cancelledMessage() {
        return "equip interrupted";
    }
}
