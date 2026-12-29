package com.spotr.staff;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, UUID> {

    Optional<Staff> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    // SELECT * FROM staff WHERE id = ? AND gym_id = ?
    Optional<Staff> findByIdAndGymId(UUID id, UUID gymId);

    // SELECT * FROM staff WHERE gym_id = ? AND role = ? ORDER BY name
    java.util.List<Staff> findAllByGymIdAndRoleOrderByNameAsc(UUID gymId, Staff.Role role);
}
