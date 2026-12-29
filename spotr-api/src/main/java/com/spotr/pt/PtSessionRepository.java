package com.spotr.pt;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PtSessionRepository extends JpaRepository<PtSession, UUID> {

    // SELECT * FROM pt_sessions WHERE id = ? AND gym_id = ?
    Optional<PtSession> findByIdAndGymId(UUID id, UUID gymId);

    // SELECT COUNT(*) FROM pt_sessions WHERE gym_id = ? AND package_id = ?   (sessions used)
    long countByGymIdAndPackageId(UUID gymId, UUID packageId);

    // SELECT * FROM pt_sessions WHERE gym_id = ? AND package_id IN (…) ORDER BY session_on DESC
    List<PtSession> findAllByGymIdAndPackageIdInOrderBySessionOnDesc(UUID gymId, Collection<UUID> packageIds);
}
