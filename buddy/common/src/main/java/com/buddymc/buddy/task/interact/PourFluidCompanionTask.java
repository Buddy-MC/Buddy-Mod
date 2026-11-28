package com.buddymc.buddy.task.interact;

import com.buddymc.buddy.FailureType;
import com.buddymc.buddy.act.Interaction;
import com.buddymc.buddy.api.entity.BuddyPlayer;
import com.buddymc.buddy.api.entity.Faces;
import com.buddymc.buddy.api.permission.Action;
import com.buddymc.buddy.api.permission.GatedAct.Permit;
import com.buddymc.buddy.api.permission.GatedAct.PermitState;
import com.buddymc.buddy.api.sdk.BlockAt;
import com.buddymc.buddy.api.task.TaskState;
import com.buddymc.buddy.nav.NavText;
import com.buddymc.buddy.task.base.InReachTask;
import com.buddymc.buddy.task.base.Precondition;
import com.buddymc.buddy.task.move.Arrival;
import com.buddymc.buddy.tools.Poured;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * {@code buddy.use.fluid}:把一桶水或岩浆精确倒进点名的这一格。
 *
 * <p>桶不是"点哪格就倒哪格"的东西:它在服务端自己沿她的视线打一条线,倒在那条线第一个碰上的方块面朝前的那一格
 * ({@code BucketItem.use})。点名的空气格里一旦看不到井底、或者站在坡上,水就落在上一层——这正是
 * {@code buddy.use.block} 用桶时"总是差一格"的来由。
 *
 * <p>这件活把落点变成确定的事:先找目标格的一个邻面,让她的眼睛正对这个面的面心,用物品自己那条线
 * ({@link com.buddymc.buddy.api.entity.Mouse#itemRayOn})验过它确实落在那个面上,再按。按的那一下仍然是对准目标格的一次原生
 * 右键(空气格吃掉就落到物品自用),水于是正好落在目标格。没有这样一个面(井沿、屋檐挡住)就不按,并说清挡住的是哪一块、
 * 水本来会落到哪一格。倒完再读一次那一格:被接受不等于留下来了({@link Poured#placed})。
 *
 * <p>目标格可以是空气或被那种流体顶替的方块;水还可以灌进可盛水的方块(台阶、楼梯……),那种情况下要对着方块自己的
 * 一个面按,原版会把水灌进它(水logged)。
 */
public final class PourFluidCompanionTask extends InReachTask<PourFluidTaskRecord, Poured> {

    /**
     * 一个能把液体正好倒进目标格的面。
     *
     * @param support     物品那条线必须碰上的方块(邻格,或可盛水的目标格本身)
     * @param supportFace 碰上的那一面
     * @param clicked     这一下原生右键点哪一格
     * @param clickFace   点的那一面
     * @param lookAt      眼睛要对准的点(那个面的面心)
     */
    private record Aim(BlockPos support, Direction supportFace, BlockPos clicked, Direction clickFace, Vec3 lookAt) {}

    /** 先试脚下(最自然的倒法),再试四面墙,最后才是天花板。 */
    private static final Direction[] SUPPORT_ORDER = {
            Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP
    };

    private Interaction interaction;
    private String successMsg = "done";
    private boolean placed;

    public PourFluidCompanionTask(BuddyPlayer player, PourFluidTaskRecord record) {
        super(player, record);
    }

    @Override
    protected List<Precondition> preconditions() {
        return List.of(this::bucketRefusal, this::inventoryRefusal, this::targetRefusal);
    }

    /** 手里(或点名的)必须是一桶水或岩浆;空桶是舀,不是倒。 */
    private Precondition.Failure bucketRefusal() {
        if (kind() != null) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        String what = held.isEmpty() ? "nothing" : BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        return new Precondition.Failure("I need a full water or lava bucket to pour, not " + what
                + ": hold one, or name it with item = \"minecraft:water_bucket\"",
                FailureType.NO_MATERIAL, "buddy.inv.items()");
    }

    /** 点名的那一叠此刻得在背包里。 */
    private Precondition.Failure inventoryRefusal() {
        if (r.which == null || player.hotbar().count(r.which) > 0) {
            return null;
        }
        return new Precondition.Failure("don't have "
                + BuiltInRegistries.ITEM.getKey(r.which.item()).getPath() + " to pour", FailureType.NO_MATERIAL);
    }

    /** 目标格现在得接得住这种液体:空的/可顶替的,或(水)可盛水的方块。 */
    private Precondition.Failure targetRefusal() {
        PourFluidTaskRecord.Kind kind = kind();
        if (kind == null) {
            return null;
        }
        ServerLevel level = player.serverLevel();
        BlockState now = level.getBlockState(r.cell);
        if (now.getFluidState().isSource() && now.getFluidState().getType().isSame(kind.fluid)) {
            return new Precondition.Failure("there is already a " + kind.word + " source at " + cellLabel(),
                    FailureType.NOT_KEPT);
        }
        if (canWaterlog(kind, now)) {
            return null;
        }
        if (now.getShape(level, r.cell).isEmpty() && (now.isAir() || now.canBeReplaced(kind.fluid))) {
            return null;
        }
        return new Precondition.Failure("cannot pour " + kind.word + " into " + cellLabel() + ": it holds "
                + NavText.name(now) + " — the cell must be empty, replaceable by that fluid, or (for water) "
                + "waterloggable", FailureType.NOT_KEPT);
    }

    private boolean canWaterlog(PourFluidTaskRecord.Kind kind, BlockState state) {
        return kind == PourFluidTaskRecord.Kind.WATER
                && state.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, player.serverLevel(), r.cell, state, kind.fluid);
    }

    /** 走到手够得着目标格的地方。 */
    @Override
    protected Arrival approach() {
        return Arrival.use(r.cell);
    }

    @Override
    protected boolean reached() {
        return interaction != null || (bodySettled() && player.mouse().reaches(r.cell));
    }

    @Override
    protected TaskState act() {
        PourFluidTaskRecord.Kind kind = kind();
        if (kind == null) {
            fail("I am no longer holding a full water or lava bucket", FailureType.NO_MATERIAL);
            return TaskState.FAILED;
        }
        if (interaction == null) {
            if (r.which != null) {
                player.hotbar().grip(r.which);
            }
            Precondition.Failure bad = targetRefusal();
            if (bad != null) {
                fail(bad.message(), bad.type(), bad.hint());
                return TaskState.FAILED;
            }
            Aim aim = findAim(kind);
            if (aim == null) {
                fail(noLineMessage(kind), FailureType.OUT_OF_REACH);
                return TaskState.FAILED;
            }
            // 先转过去:桶自己那条线是照眼睛的朝向打的,权限层预问的也是同一条线
            player.look().at(aim.lookAt());
            BlockHitResult ray = player.mouse().itemRayOn(ClipContext.Fluid.NONE, aim.support());
            if (ray == null || ray.getDirection() != aim.supportFace()) {
                fail("the bucket's own line of sight does not land on the face that pours into " + cellLabel()
                        + " from here; nothing was clicked. Stand where that face is in view.",
                        FailureType.OUT_OF_REACH);
                return TaskState.FAILED;
            }
            List<Action> proposed = player.mouse().intents(player.mouse().aim(aim.clicked(), aim.clickFace()), false);
            if (!proposed.isEmpty()) {
                List<Permit> permits = gate().permitAll(proposed);
                for (int i = 0; i < permits.size(); i++) {
                    if (permits.get(i).state() == PermitState.REFUSED) {
                        fail("cannot " + proposed.get(i).describe() + ": " + permits.get(i).refusal(),
                                FailureType.REFUSED);
                        return TaskState.FAILED;
                    }
                }
                if (permits.stream().anyMatch(p -> p.state() == PermitState.WAITING)) {
                    player.controls().stop();
                    return TaskState.RUNNING;
                }
            }
            // 点的仍是目标格(空气/可盛水的方块),但这一下的 lookAt 是那个邻面的面心:
            // Interaction 按之前会朝 lookAt 转过去,桶自己那条线这才落在我们要它落的面上
            BlockHitResult hit = new BlockHitResult(aim.lookAt(), aim.clickFace(), aim.clicked(), false);
            interaction = Interaction.forHit(player, hit, Interaction.Button.USE, 0, true, false);
        }
        return switch (interaction.tick()) {
            case DONE -> {
                ServerLevel level = player.serverLevel();
                BlockState now = level.getBlockState(r.cell);
                placed = now.getFluidState().isSource() && now.getFluidState().getType().isSame(kind.fluid);
                if (!placed) {
                    fail(notPlacedMessage(kind, now), FailureType.NOT_KEPT);
                    yield TaskState.FAILED;
                }
                successMsg = now.getBlock() instanceof LiquidBlock
                        ? "poured " + kind.word + " into " + cellLabel()
                        : "waterlogged the block at " + cellLabel();
                yield TaskState.SUCCESS;
            }
            case FAILED -> {
                fail(interaction.failReason(), interaction.failType());
                yield TaskState.FAILED;
            }
            case RUNNING -> TaskState.RUNNING;
        };
    }

    /** 找一个能把液体正好倒进目标格的面;没有为 null。 */
    private Aim findAim(PourFluidTaskRecord.Kind kind) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();
        BlockState target = level.getBlockState(r.cell);

        // 可盛水的方块:对着它自己的一个可见面按,原版会把水灌进它
        if (canWaterlog(kind, target)) {
            for (Direction face : SUPPORT_ORDER) {
                Vec3 point = Faces.point(level, r.cell, face);
                if (eye.distanceToSqr(point) > reach * reach || !lineHits(level, eye, point, reach, r.cell, face)) {
                    continue;
                }
                return new Aim(r.cell, face, r.cell, face, point);
            }
        }

        // 空的/可顶替的格子:对着目标格另一侧邻块朝着它的一面,视线穿过目标格落到那个面上
        for (Direction d : SUPPORT_ORDER) {
            BlockPos support = r.cell.relative(d);
            BlockState state = level.getBlockState(support);
            if (state.getShape(level, support).isEmpty()) {
                continue;
            }
            Direction face = d.getOpposite();
            Vec3 point = Faces.point(level, support, face);
            if (eye.distanceToSqr(point) > reach * reach || !lineHits(level, eye, point, reach, support, face)) {
                continue;
            }
            return new Aim(support, face, r.cell, d, point);
        }
        return null;
    }

    /** 从眼睛到 {@code point} 的一条线,第一个碰上的是 {@code block} 的 {@code face} 面。 */
    private boolean lineHits(ServerLevel level, Vec3 eye, Vec3 point, double reach, BlockPos block, Direction face) {
        Vec3 delta = point.subtract(eye);
        double length = delta.length();
        if (length < 1e-6) {
            return false;
        }
        double end = Math.min(reach, length + 0.01);
        Vec3 to = eye.add(delta.scale(end / length));
        BlockHitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(block)
                && hit.getDirection() == face;
    }

    /** 没有能把水倒进目标格的面:说清挡路的是哪一块、水本来会落到哪一格。 */
    private String noLineMessage(PourFluidTaskRecord.Kind kind) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 center = Vec3.atCenterOf(r.cell);
        Vec3 delta = center.subtract(eye);
        if (delta.lengthSqr() < 1e-6) {
            return "I am standing in " + cellLabel() + " — step out of it, then pour";
        }
        double reach = player.blockInteractionRange();
        BlockHitResult probe = level.clip(new ClipContext(eye, eye.add(delta.normalize().scale(reach)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (probe.getType() == HitResult.Type.BLOCK) {
            BlockPos hit = probe.getBlockPos();
            BlockPos would = hit.relative(probe.getDirection());
            return "I have no line to pour " + kind.word + " into " + cellLabel() + " from here: looking straight at "
                    + "it, the first block hit is " + NavText.name(level.getBlockState(hit)) + " at "
                    + hit.getX() + "," + hit.getY() + "," + hit.getZ() + ", so the water would land at "
                    + would.getX() + "," + would.getY() + "," + would.getZ()
                    + ". Stand where the cell is the first thing the ray reaches, or clear what is in the way.";
        }
        return "I have no line to pour " + kind.word + " into " + cellLabel() + " from where I stand: nothing solid "
                + "is within reach along my sight line to it. Stand closer, or clear what is in the way.";
    }

    private String notPlacedMessage(PourFluidTaskRecord.Kind kind, BlockState now) {
        if (kind == PourFluidTaskRecord.Kind.WATER && player.level().dimensionType().ultraWarm()) {
            return "the water evaporated the moment it left the bucket (this dimension is ultra-warm), so "
                    + cellLabel() + " is still " + NavText.name(now);
        }
        return "the game accepted the click but " + cellLabel() + " holds " + NavText.name(now) + ", not "
                + kind.word + " — the bucket's line of sight fell elsewhere";
    }

    /** 这一桶装的是什么;手里/点名的那一样不是满桶为 null。两只手都问:原版右键两只手依次试。 */
    private PourFluidTaskRecord.Kind kind() {
        if (r.which != null) {
            return PourFluidTaskRecord.Kind.of(r.which.item());
        }
        PourFluidTaskRecord.Kind main = PourFluidTaskRecord.Kind.of(player.getMainHandItem().getItem());
        return main != null ? main : PourFluidTaskRecord.Kind.of(player.getOffhandItem().getItem());
    }

    private String cellLabel() {
        return r.cell.getX() + "," + r.cell.getY() + "," + r.cell.getZ();
    }

    @Override
    protected Poured value() {
        BlockState now = player.level().getBlockState(r.cell);
        return new Poured(r.cell, BlockAt.of(r.cell, now), placed,
                interaction != null && interaction.accepted());
    }

    @Override
    protected void cleanup() {
        if (interaction != null) {
            interaction.stop();
        }
        super.cleanup();
    }

    @Override
    protected String successMessage() {
        return successMsg;
    }

    @Override
    protected String timeoutMessage() {
        return "timed out before pouring into " + cellLabel();
    }

    @Override
    protected String cancelledMessage() {
        return r.getToolName() + " interrupted";
    }
}
