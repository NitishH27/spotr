package com.spotr.staff;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.spotr.common.Colours;

/** A person who works at a gym and signs in with email + password. For now only owners (PRD-001). */
@Entity
@Table(name = "staff")
public class Staff {

    public enum Role { OWNER, TRAINER }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id")
    private UUID gymId;          // null until the owner finishes gym setup

    private String name;
    private String email;        // always lowercase
    private String phone;        // E.164, contact detail only

    @Column(name = "password_hash")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    private Role role;

    private boolean active = true;   // turned-off staff can't sign in (PRD-006 Q4)

    private String shifts;           // weekly shifts as OpeningHours JSON, trainers only (PRD-006 Q5)

    @jakarta.persistence.Embedded
    private Colours colours;         // personal colours (PRD-010), null = use the gym's

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Staff() {
        // for JPA
    }

    public Staff(String name, String email, String phone, String passwordHash, Role role) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public void joinGym(UUID gymId) {
        this.gymId = gymId;
    }

    /** A trainer who accepted an invite: already belongs to the inviting gym (PRD-006 §5.2). */
    public static Staff trainer(String name, String email, String phone, String passwordHash, UUID gymId) {
        Staff s = new Staff(name, email, phone, passwordHash, Role.TRAINER);
        s.gymId = gymId;
        return s;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void setShifts(String shiftsJson) {
        this.shifts = shiftsJson;
    }

    public UUID getId() { return id; }
    public UUID getGymId() { return gymId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public boolean isActive() { return active; }
    public String getShifts() { return shifts; }
    public Colours getColours() { return Colours.orNone(colours); }
    void setColours(Colours colours) { this.colours = colours; }
}
