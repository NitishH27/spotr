package com.spotr.trainer;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface TrainerInviteRepository extends JpaRepository<TrainerInvite, UUID> {

    // SELECT * FROM trainer_invites WHERE token_hash = ?   (uses ux_trainer_invites_token_hash)
    Optional<TrainerInvite> findByTokenHash(String tokenHash);

    // SELECT * FROM trainer_invites WHERE gym_id = ? AND accepted_at IS NULL AND expires_at > ? ORDER BY created_at DESC
    List<TrainerInvite> findAllByGymIdAndAcceptedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(UUID gymId, Instant now);
}
