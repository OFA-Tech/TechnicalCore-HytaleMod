package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.rule.Share;

/** An engine without a buffer, such as wind or water: it gives a share of its force and what nobody uses is gone. */
public final class ShareMotor implements Motor {

    private final long ratedForce;
    private long force;

    /** It stands still until {@link #share}. */
    public ShareMotor(long ratedForce) {
        this.ratedForce = ratedForce;
    }

    public void share(Share share) {
        force = share.part(ratedForce);
    }

    @Override
    public long force() {
        return force;
    }

    /** Its line already limits it to its force times its turns. */
    @Override
    public long offer() {
        return force == 0 ? 0 : Long.MAX_VALUE;
    }
}
