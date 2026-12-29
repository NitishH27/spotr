package com.spotr.gym;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface GymRepository extends JpaRepository<Gym, UUID> {

    boolean existsBySlug(String slug);

    // SELECT * FROM gyms WHERE checkin_code = ?   (uses ux_gyms_checkin_code)
    java.util.Optional<Gym> findByCheckinCode(String checkinCode);

    // SELECT * FROM gyms WHERE slug = ?   (unique index on slug, PRD-007 public page)
    java.util.Optional<Gym> findBySlug(String slug);
}
