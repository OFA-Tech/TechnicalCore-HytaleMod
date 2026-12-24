package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.rule.Share;

/** How much of its power a block may use now. */
interface GivenShare {

    Share last();

    void step(int millis);
}
