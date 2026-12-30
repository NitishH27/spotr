package com.spotr.member;

import java.time.Instant;
import java.time.LocalDate;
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
import jakarta.persistence.Version;

import com.spotr.common.Colours;

/** A person who trains at one gym (table `members`). Their plans live in `memberships`. */
@Entity
@Table(name = "members")
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "gym_id", updatable = false)
    private UUID gymId;

    private String name;
    private String phone;              // E.164

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "emergency_phone")
    private String emergencyPhone;     // E.164 or null

    private String notes;
    private boolean archived;

    @jakarta.persistence.Embedded
    private Colours colours;           // personal colours (PRD-010), null = use the gym's

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private int version;

    protected Member() {
        // for JPA
    }

    Member(UUID gymId) {
        this.gymId = gymId;
    }

    void setDetails(String name, String phone, Gender gender, LocalDate dateOfBirth, String emergencyPhone, String notes) {
        this.name = name;
        this.phone = phone;
        this.gender = gender;
        this.dateOfBirth = dateOfBirth;
        this.emergencyPhone = emergencyPhone;
        this.notes = notes;
    }

    public Colours getColours() { return Colours.orNone(colours); }

    void setColours(Colours colours) {
        this.colours = colours;
    }

    void setArchived(boolean archived) {
        this.archived = archived;
    }

    public UUID getId() { return id; }
    public UUID getGymId() { return gymId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public Gender getGender() { return gender; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getEmergencyPhone() { return emergencyPhone; }
    public String getNotes() { return notes; }
    public boolean isArchived() { return archived; }
}
