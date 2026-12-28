package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.structure.Wrong;

/**
 * What can be shown about one block. Screens, commands and later goggles all use this.
 *
 * @param type id of its entry in the addon lists
 * @param closed the faces that connect to no cable
 * @param energy joules in it; for a cable, in its whole line
 * @param watts the power it works with; for a cable, the limit of its line
 * @param paidJoules how much of the current job is done
 * @param jobJoules what the current job costs, or 0 without a job
 * @param tier from 1, or 0 if it has no tiers
 * @param nextPrice what the next tier costs by item id, empty at the highest tier
 * @param upgrades item ids of the upgrades inside
 * @param mode which way a converter works, or null if it is none
 * @param turning how it turns, or null if it is not on a shaft
 * @param pipe the faces of a pipe that differ from {@link PipeFace#CONNECT}, empty for every other block
 * @param contents what is in a tank, or null for every other block
 * @param reason key of the text that says why an addon's block gives nothing, or empty
 * @param celsius how warm the heat line is that this is, or that it is beside, or null
 * @param topCelsius the highest a block that makes heat can bring its line to, or null for every other block
 * @param facesChange whether its faces can be closed and opened
 * @param losesContents whether breaking it loses liquids or gases it can hold
 * @param chances of the results that are not certain in the running jobs, in thousandths by item id
 * @param tanks of a machine, inputs first, empty for every other block
 * @param heatGiven the most joules of heat the running jobs give off
 * @param sides of a machine, what each face lets through, empty for every other block
 * @param jobs of a machine in no fixed order, empty for every other block; {@code paidJoules} and
 *     {@code jobJoules} are their sums
 * @param wrong why a machine of many blocks is not complete, empty otherwise
 * @param missing what an idle machine waits for beside what is in its inputs, or null
 */
public record Readout(
        BlockKind kind,
        String type,
        Access access,
        Set<Face> closed,
        State state,
        long energy,
        long capacity,
        long watts,
        long paidJoules,
        long jobJoules,
        int tier,
        Map<String, Integer> nextPrice,
        List<String> upgrades,
        int upgradeSlots,
        Mode mode,
        Turning turning,
        Map<Face, PipeFace> pipe,
        Contents contents,
        String reason,
        Integer celsius,
        Integer topCelsius,
        Contents made,
        boolean facesChange,
        Map<String, Integer> chances,
        boolean losesContents,
        List<TankLine> tanks,
        long heatGiven,
        List<Channel> sides,
        List<JobLine> jobs,
        Missing missing,
        List<Wrong> wrong) {

    /** An item or a content; exactly one is set. */
    public record Missing(ItemMatch item, ContentAmount content) {

        public static Missing of(ItemMatch item) {
            return new Missing(item, null);
        }

        public static Missing of(ContentAmount content) {
            return new Missing(null, content);
        }
    }

    /**
     * A started job of a machine.
     *
     * @param results how many of each item it makes, by item id; until the work is done, {@code chances} says which
     *     of them are not certain
     * @param pours what it puts into the output tanks
     */
    public record JobLine(Map<String, Integer> results, List<ContentAmount> pours, long paidJoules, long jobJoules) {}

    /**
     * Something that can cross a side of a machine.
     *
     * @param id a content kind or a power kind
     * @param oneWay whether it only ever goes one way, so a side is just on or off
     */
    public record Channel(String id, boolean oneWay, Map<Face, SideMode> faces) {}

    /** Which way a converter works. */
    public enum Mode {
        /** Rotation becomes electricity. */
        TO_CABLE,
        /** Electricity becomes rotation. */
        TO_SHAFT
    }

    public enum State {
        READY,
        IDLE,
        WORKING,
        NO_POWER,
        OUTPUT_FULL,
        BURNING,
        NO_FUEL,
        FULL,
        /** A source whose sun, wind or other cause is missing now. */
        NOT_NOW,
        /** Machines on the line want more than its weakest cable carries, so they run slower. */
        AT_LIMIT,
        TURNING,
        /** No engine of the line runs. */
        NO_FORCE,
        /** The engines of the line cannot carry its load at any speed. */
        OVERLOADED,
        /** Engines of exactly the same force turn against each other. */
        TIED,
        /** Every speed would turn a part of the line faster than allowed. */
        TOO_FAST,
        /** This fuse cut its line off and waits to be reset by hand. */
        FUSE_OPEN,
        /** Gears in a loop would have to turn at two speeds at once. */
        GEARS_CONTRADICT,
        /** The gears of the line are too many doublings apart. */
        GEARS_TOO_FAR,
        /** This engine turns the other way than its line, so it gives nothing. */
        TURNS_AGAINST,
        /** This engine is too slow for its line, so it gives nothing. */
        TOO_SLOW,
        /** The addon that adds this block is not installed. */
        TYPE_MISSING,
        /** What it saved cannot be read, so it is kept untouched. */
        UNREADABLE,
        /** Its addon now names another kind of power than what it holds, which it keeps untouched. */
        OTHER_KIND,
        /** An error stopped it. It can be resumed. */
        FAILED;

        public boolean isProblem() {
            return switch (this) {
                case AT_LIMIT,
                        OVERLOADED,
                        TIED,
                        TOO_FAST,
                        GEARS_CONTRADICT,
                        GEARS_TOO_FAR,
                        TYPE_MISSING,
                        UNREADABLE,
                        OTHER_KIND,
                        FAILED -> true;
                default -> false;
            };
        }
    }

    public static Readout simple(
            BlockKind kind,
            String type,
            Access access,
            Set<Face> closed,
            State state,
            long energy,
            long capacity,
            long watts) {
        return new Readout(
                kind, type, access, closed, state, energy, capacity, watts, 0, 0, 0, Map.of(), List.of(), 0, null, null,
                Map.of(), null, "", null, null, null, false, Map.of(), false, List.of(), 0, List.of(), List.of(), null,
                List.of());
    }

    public Readout withState(State other) {
        return with(other, mode, turning, pipe, contents, reason);
    }

    public Readout withEnergy(long joules, long most) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                joules,
                most,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    /**
     * @param degrees of the heat line beside it, or null if there is none
     * @param top the highest it can bring a line to
     */
    public Readout withHeat(Integer degrees, int top) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                degrees,
                top,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    /** A warm pipe is never full, so it has no capacity to show. */
    public Readout withCelsius(int degrees) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                0,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                degrees,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withMode(Mode other) {
        return with(state, other, turning, pipe, contents, reason);
    }

    public Readout withTurning(State other, Turning turns) {
        return with(other, mode, turns, pipe, contents, reason);
    }

    public Readout withPipe(Map<Face, PipeFace> faces) {
        return with(state, mode, turning, faces, contents, reason);
    }

    public Readout withTanks(List<TankLine> lines) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                lines,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withContents(Contents inside) {
        return with(state, mode, turning, pipe, inside, reason);
    }

    public Readout withMade(Contents output) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                output,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withFacesChange(boolean can) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                can,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withHeatGiven(long joules) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                joules,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withChances(Map<String, Integer> odds) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                odds,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }

    public Readout withMissing(Missing what) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                what,
                wrong);
    }

    public Readout withWrong(List<Wrong> places) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                state,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                mode,
                turning,
                pipe,
                contents,
                reason,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                places);
    }

    public boolean showsEnergyBar() {
        return kind != BlockKind.TANK && !(kind == BlockKind.LINE && celsius != null);
    }

    public boolean showsBuckets() {
        return contents != null && ContentKind.LIQUIDS.equals(contents.kind());
    }

    public Readout withReason(String why) {
        return with(state, mode, turning, pipe, contents, why);
    }

    private Readout with(
            State other, Mode works, Turning turns, Map<Face, PipeFace> faces, Contents inside, String why) {
        return new Readout(
                kind,
                type,
                access,
                closed,
                other,
                energy,
                capacity,
                watts,
                paidJoules,
                jobJoules,
                tier,
                nextPrice,
                upgrades,
                upgradeSlots,
                works,
                turns,
                faces,
                inside,
                why,
                celsius,
                topCelsius,
                made,
                facesChange,
                chances,
                losesContents,
                tanks,
                heatGiven,
                sides,
                jobs,
                missing,
                wrong);
    }
}
