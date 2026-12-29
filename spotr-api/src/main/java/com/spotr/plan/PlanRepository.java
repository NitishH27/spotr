package com.spotr.plan;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Every method takes gymId: a plan is only ever looked up inside the caller's own gym (tenancy). */
interface PlanRepository extends JpaRepository<Plan, UUID> {

    // SELECT * FROM plans WHERE id = ? AND gym_id = ?
    Optional<Plan> findByIdAndGymId(UUID id, UUID gymId);

    // SELECT * FROM plans WHERE gym_id = ? AND archived = ? ORDER BY name
    List<Plan> findAllByGymIdAndArchivedOrderByNameAsc(UUID gymId, boolean archived);

    // SELECT 1 FROM plans WHERE gym_id = ? AND name = ? AND archived = 0  (name compare is case-insensitive: the collation is CI)
    boolean existsByGymIdAndNameAndArchivedFalse(UUID gymId, String name);

    // same, but ignoring the plan being edited
    boolean existsByGymIdAndNameAndArchivedFalseAndIdNot(UUID gymId, String name, UUID id);
}
