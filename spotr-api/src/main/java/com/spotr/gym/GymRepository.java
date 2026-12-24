package com.spotr.gym;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface GymRepository extends JpaRepository<Gym, UUID> {

    boolean existsBySlug(String slug);
}
