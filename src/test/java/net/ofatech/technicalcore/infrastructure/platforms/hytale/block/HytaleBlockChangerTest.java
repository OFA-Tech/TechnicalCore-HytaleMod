package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Claim;
import net.ofatech.controlcore.domain.model.claim.ClaimInfo;
import net.ofatech.controlcore.domain.model.claim.Trust;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.structure.Site;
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

    @Test
    void anUnreadableClaimsFileIsNoPermission() {
        UUID owner = UUID.randomUUID();
        for (ClaimsApi.Problem problem : ClaimsApi.Problem.values()) {
            ClaimsApi claims = asked(Map.of("problem", Optional.of(problem)));

            assertThat(HytaleBlockChanger.claimsReadable(claims)).isFalse();
            // Nothing else is asked, so the yes that mayBuild gives then cannot count.
            assertThat(HytaleBlockChanger.land(claims, PlayerId.of(owner), "world", 0, 0))
                    .isEqualTo(Site.Land.UNKNOWN);
        }
        assertThat(HytaleBlockChanger.claimsReadable(asked(Map.of("problem", Optional.empty()))))
                .isTrue();
    }

    @Test
    void aStructureStandsOnUnclaimedOwnedOrTrustedLand() {
        PlayerId owner = PlayerId.of(UUID.randomUUID());
        var them = net.ofatech.controlcore.domain.model.PlayerId.of(owner.value());
        var other = net.ofatech.controlcore.domain.model.PlayerId.of(UUID.randomUUID());
        Claim theirs = Claim.of("home", "Home", Optional.of(other), new ChunkSpot("world", 0, 0), Instant.EPOCH);

        assertThat(land(owner, Optional.empty())).isEqualTo(Site.Land.ALLOWED);
        assertThat(land(null, Optional.empty())).isEqualTo(Site.Land.ALLOWED);
        assertThat(land(owner, Optional.of(ClaimInfo.of(theirs, true)))).isEqualTo(Site.Land.FORBIDDEN);
        assertThat(land(owner, Optional.of(ClaimInfo.of(theirs.ownedBy(Optional.of(them)), true))))
                .isEqualTo(Site.Land.ALLOWED);
        assertThat(land(owner, Optional.of(ClaimInfo.of(theirs.trusting(them, Optional.of(Trust.BUILD)), true))))
                .isEqualTo(Site.Land.ALLOWED);
        assertThat(land(owner, Optional.of(ClaimInfo.of(theirs.trusting(them, Optional.of(Trust.USE)), true))))
                .isEqualTo(Site.Land.FORBIDDEN);
        assertThat(land(null, Optional.of(ClaimInfo.of(theirs.ownedBy(Optional.empty()), true))))
                .isEqualTo(Site.Land.FORBIDDEN);
    }

    @Test
    void aSwitchIsUsedOnUnclaimedOwnedTrustedOrOpenLand() {
        PlayerId player = PlayerId.of(UUID.randomUUID());
        var them = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
        var other = net.ofatech.controlcore.domain.model.PlayerId.of(UUID.randomUUID());
        Claim theirs = Claim.of("home", "Home", Optional.of(other), new ChunkSpot("world", 0, 0), Instant.EPOCH);

        assertThat(use(player, Optional.empty())).isEqualTo(Site.Land.ALLOWED);
        assertThat(use(player, Optional.of(ClaimInfo.of(theirs, true)))).isEqualTo(Site.Land.FORBIDDEN);
        // A stranger is not told the whole claim.
        assertThat(use(player, Optional.of(ClaimInfo.of(theirs, false)))).isEqualTo(Site.Land.FORBIDDEN);
        assertThat(use(player, Optional.of(ClaimInfo.of(theirs.open(true), false))))
                .isEqualTo(Site.Land.ALLOWED);
        assertThat(use(player, Optional.of(ClaimInfo.of(theirs.ownedBy(Optional.of(them)), true))))
                .isEqualTo(Site.Land.ALLOWED);
        for (Trust trust : Trust.values()) {
            assertThat(use(player, Optional.of(ClaimInfo.of(theirs.trusting(them, Optional.of(trust)), true))))
                    .isEqualTo(Site.Land.ALLOWED);
        }
        // Nothing else is asked, so admin mode cannot let anybody in.
        assertThat(HytaleBlockChanger.use(
                        asked(Map.of("problem", Optional.of(ClaimsApi.Problem.USING_COPY))), player, "world", 0, 0))
                .isEqualTo(Site.Land.UNKNOWN);
    }

    private static Site.Land use(PlayerId player, Optional<ClaimInfo> there) {
        return HytaleBlockChanger.use(asked(Map.of("problem", Optional.empty(), "at", there)), player, "world", 0, 0);
    }

    private static Site.Land land(PlayerId owner, Optional<ClaimInfo> there) {
        return HytaleBlockChanger.land(asked(Map.of("problem", Optional.empty(), "at", there)), owner, "world", 0, 0);
    }

    /** Fails on every question it has no answer for. */
    private static ClaimsApi asked(Map<String, Object> answers) {
        return (ClaimsApi) Proxy.newProxyInstance(
                ClaimsApi.class.getClassLoader(), new Class<?>[] {ClaimsApi.class}, (proxy, method, args) -> {
                    Object answer = answers.get(method.getName());
                    if (answer == null) {
                        throw new AssertionError("Asked " + method.getName());
                    }
                    return answer;
                });
    }
}
