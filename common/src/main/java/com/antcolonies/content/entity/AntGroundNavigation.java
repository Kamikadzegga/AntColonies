package com.antcolonies.content.entity;

import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Ground navigation with the newer loaders' waypoint check: a node is reached round the spot the path sends the mob to,
 * node + (int) (width + 1) / 2. Forge 47 checks round node + (width + 1) / 2, so a mob 0.75 to 1 wide stops short or
 * never leaves a node.
 */
public class AntGroundNavigation extends GroundPathNavigation {
    public AntGroundNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected void followThePath() {
        Vec3 at = getTempMobPos();
        float width = mob.getBbWidth();
        maxDistanceToWaypoint = width > 0.75F ? width / 2.0F : 0.75F - width / 2.0F;
        Vec3i next = path.getNextNodePos();
        double center = (int) (width + 1.0F) / 2.0;
        boolean close = Math.abs(mob.getX() - (next.getX() + center)) <= maxDistanceToWaypoint
                && Math.abs(mob.getZ() - (next.getZ() + center)) <= maxDistanceToWaypoint && Math.abs(mob.getY() - next.getY()) < 1.0;
        if (close || canCutCorner(path.getNextNode().type) && towardsNextNode(at)) {
            path.advance();
        }
        doStuckDetection(at);
    }

    /** The game's own (private) test for going on to the node after the next one: it lies ahead, not back. */
    private boolean towardsNextNode(Vec3 at) {
        if (path.getNextNodeIndex() + 1 >= path.getNodeCount()) {
            return false;
        }
        Vec3 next = Vec3.atBottomCenterOf(path.getNextNodePos());
        if (!at.closerThan(next, 2.0)) {
            return false;
        }
        if (canMoveDirectly(at, path.getNextEntityPos(mob))) {
            return true;
        }
        Vec3 after = Vec3.atBottomCenterOf(path.getNodePos(path.getNextNodeIndex() + 1));
        Vec3 toNext = next.subtract(at);
        Vec3 toAfter = after.subtract(at);
        if (toAfter.lengthSqr() >= toNext.lengthSqr() && toNext.lengthSqr() >= 0.5) {
            return false;
        }
        return toAfter.normalize().dot(toNext.normalize()) < 0.0;
    }
}
