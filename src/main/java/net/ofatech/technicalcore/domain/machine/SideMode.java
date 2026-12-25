package net.ofatech.technicalcore.domain.machine;

/** What one face of a machine lets through on one channel. Saved by name. */
public enum SideMode {
    OFF,
    IN,
    OUT,
    BOTH;

    /** @return what one more press of the face's button gives */
    public SideMode next(boolean oneWay) {
        if (oneWay) {
            return this == OFF ? BOTH : OFF;
        }
        return switch (this) {
            case BOTH -> IN;
            case IN -> OUT;
            case OUT -> OFF;
            case OFF -> BOTH;
        };
    }

    public boolean in() {
        return this == IN || this == BOTH;
    }

    public boolean out() {
        return this == OUT || this == BOTH;
    }
}
