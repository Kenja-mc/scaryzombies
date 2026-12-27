package net.scaryzombies.entity.ai;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import net.scaryzombies.ScaryZombiesConfig;
import net.scaryzombies.entity.ScaryZombie;

/** Goes to the zombie's current lead, searches around it for a while, then gives up. */
public class InvestigateGoal extends Goal {
    private static final double ARRIVED = 2.0;
    /** A new lead this close to the current one is not worth a new path. */
    private static final double SAME_PLACE = 3.0;
    /** A path that ends early is only extended if it got the zombie this much closer. This stops endless retries at walls. */
    private static final double MIN_PROGRESS = 4.0;
    /** How long the zombie sticks to a lead before it turns to a newer one. A running player makes a noise with every step. */
    private static final int MIN_TICKS_PER_LEAD = 20;
    /** While searching, the zombie looks for somewhere to drift to on one check in fifteen (about every 30 ticks). */
    private static final int STROLL_INTERVAL = 15;

    private final ScaryZombie zombie;
    private final double travelSpeed;
    private final double searchSpeed;
    private Vec3 destination = Vec3.ZERO;
    private double distanceAtLastPath;
    private int nextLeadTick;
    private boolean waitingToLand;
    private boolean searching;
    private int searchTicks;

    public InvestigateGoal(ScaryZombie zombie, double travelSpeed, double searchSpeed) {
        this.zombie = zombie;
        this.travelSpeed = travelSpeed;
        this.searchSpeed = searchSpeed;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return zombie.getTarget() == null && zombie.getLead() != null;
    }

    @Override
    public void start() {
        travelTo(zombie.getLead());
    }

    @Override
    public void stop() {
        zombie.getNavigation().stop();
    }

    @Override
    public void tick() {
        Vec3 lead = zombie.getLead();
        if (!lead.closerThan(destination, SAME_PLACE) && zombie.tickCount >= nextLeadTick) {
            travelTo(lead);
        } else if (searching) {
            search();
        } else {
            travel();
        }
    }

    private void travelTo(Vec3 position) {
        destination = position;
        nextLeadTick = zombie.tickCount + MIN_TICKS_PER_LEAD;
        searching = false;
        startPath();
    }

    private void startPath() {
        distanceAtLastPath = zombie.position().distanceTo(destination);
        boolean started = zombie.getNavigation().moveTo(destination.x, destination.y, destination.z, travelSpeed);
        // Mobs cannot plan a path in mid-air, which is where a zombie often is when a hit gives it a lead.
        waitingToLand = !started && !zombie.onGround() && !zombie.isInWater();
    }

    private void travel() {
        if (waitingToLand || zombie.isPathPostponed()) {
            startPath();
            return;
        }
        double distance = zombie.position().distanceTo(destination);
        if (distance > ARRIVED && !zombie.getNavigation().isDone()) {
            return;
        }
        if (distance > ARRIVED && distance <= distanceAtLastPath - MIN_PROGRESS) {
            startPath();
            return;
        }
        searching = true;
        // Goals of a mob are checked every other tick, so this counts half ticks to last searchTicks.
        searchTicks = reducedTickDelay(ScaryZombiesConfig.SEARCH_TICKS.get());
        zombie.getNavigation().stop();
    }

    private void search() {
        if (--searchTicks <= 0) {
            zombie.forgetLead();
            return;
        }
        if (zombie.getNavigation().isDone() && zombie.getRandom().nextInt(STROLL_INTERVAL) == 0) {
            // Drift back to the lead now and then, so the search stays around it.
            Vec3 next = zombie.position().closerThan(destination, 6.0)
                    ? LandRandomPos.getPos(zombie, 6, 3)
                    : LandRandomPos.getPosTowards(zombie, 6, 3, destination);
            if (next != null) {
                zombie.getNavigation().moveTo(next.x, next.y, next.z, searchSpeed);
                zombie.getLookControl().setLookAt(next.x, next.y + zombie.getEyeHeight(), next.z);
            }
        }
    }
}
