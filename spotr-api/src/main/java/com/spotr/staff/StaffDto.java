package com.spotr.staff;

import java.util.UUID;

/** What the web app sees about a staff member. Never includes the password hash. */
public record StaffDto(UUID id, String name, String email, String phone, String role) {

    public static StaffDto from(Staff staff) {
        return new StaffDto(staff.getId(), staff.getName(), staff.getEmail(), staff.getPhone(), staff.getRole().name());
    }
}
