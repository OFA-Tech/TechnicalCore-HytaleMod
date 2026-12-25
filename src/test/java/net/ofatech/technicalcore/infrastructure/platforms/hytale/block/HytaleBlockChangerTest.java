package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Claim;
import net.ofatech.technicalcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class HytaleBlockChangerTest {

    /**
     * An admin in admin mode may build in any claim. This fake answers only which claims a player owns and fails on every
     * other question, so asking whether he may build there cannot pass.
     */
    @Test
    void onlyAClaimTheOwnerHoldsCounts() {
        UUID owner = UUID.randomUUID();
        ChunkSpot own = new ChunkSpot("world", 0, 0);
        ClaimsApi claims = (ClaimsApi) Proxy.newProxyInstance(
                ClaimsApi.class.getClassLoader(), new Class<?>[] {ClaimsApi.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("of")) {
                        throw new AssertionError("Asked " + method.getName());
                    }
                    return List.of(Claim.of(
                            "home",
                            "Home",
                            Optional.of(net.ofatech.controlcore.domain.model.PlayerId.of(owner)),
                            own,
                            Instant.EPOCH));
                });

        assertThat(HytaleBlockChanger.owns(claims, PlayerId.of(owner), own)).isTrue();
        assertThat(HytaleBlockChanger.owns(claims, PlayerId.of(owner), new ChunkSpot("world", 1, 0)))
                .isFalse();
    }
}
