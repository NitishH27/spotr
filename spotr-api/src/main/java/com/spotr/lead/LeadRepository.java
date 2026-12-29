package com.spotr.lead;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface LeadRepository extends JpaRepository<Lead, UUID> {

    // SELECT * FROM leads WHERE id = ? AND gym_id = ?
    Optional<Lead> findByIdAndGymId(UUID id, UUID gymId);

    // SELECT TOP 200 * FROM leads WHERE gym_id = ? AND status IN (…) ORDER BY created_at DESC
    List<Lead> findTop200ByGymIdAndStatusInOrderByCreatedAtDesc(UUID gymId, Collection<LeadStatus> statuses);

    // SELECT COUNT(*) FROM leads WHERE gym_id = ? AND status = ?   (dashboard card)
    long countByGymIdAndStatus(UUID gymId, LeadStatus status);

    // SELECT COUNT(*) FROM leads WHERE gym_id = ? AND phone = ? AND created_at >= ?   (per-phone daily limit)
    long countByGymIdAndPhoneAndCreatedAtGreaterThanEqual(UUID gymId, String phone, Instant since);

    // SELECT COUNT(*) FROM leads WHERE request_ip = ? AND created_at >= ?   (per-IP daily limit, all gyms)
    long countByRequestIpAndCreatedAtGreaterThanEqual(String requestIp, Instant since);
}
