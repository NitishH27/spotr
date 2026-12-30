package com.spotr.gym;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import com.spotr.common.Colours;

@Entity
@Table(name = "gyms")
public class Gym {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String name;
    private String slug;           // locked after setup (grill Q14): no setter on purpose

    @Column(name = "address_line")
    private String addressLine;
    private String area;
    private String city;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 6)
    private String pincode;

    @Column(name = "upi_id")
    private String upiId;

    @Column(name = "contact_phone")
    private String contactPhone;

    private String timezone = "Asia/Kolkata";

    // secret code inside the check-in QR poster (PRD-005 Q5); never sent to members
    @Column(name = "checkin_code")
    private String checkinCode;

    @Column(name = "opening_hours")
    private String openingHoursJson;

    @jakarta.persistence.Embedded
    private Colours colours;          // the gym's brand colours (PRD-010), null = default

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private int version;

    protected Gym() {
        // for JPA
    }

    Gym(String slug, String checkinCode) {
        this.slug = slug;
        this.checkinCode = checkinCode;
    }

    void setCheckinCode(String code) {
        this.checkinCode = code;
    }

    void setDetails(String name, String addressLine, String area, String city, String pincode,
                    String upiId, String contactPhone, String openingHoursJson) {
        this.name = name;
        this.addressLine = addressLine;
        this.area = area;
        this.city = city;
        this.pincode = pincode;
        this.upiId = upiId;
        this.contactPhone = contactPhone;
        this.openingHoursJson = openingHoursJson;
    }

    public UUID getId() { return id; }
    public Colours getColours() { return Colours.orNone(colours); }
    void setColours(Colours colours) { this.colours = colours; }
    public String getName() { return name; }
    public String getSlug() { return slug; }
    public String getAddressLine() { return addressLine; }
    public String getArea() { return area; }
    public String getCity() { return city; }
    public String getPincode() { return pincode; }
    public String getUpiId() { return upiId; }
    public String getContactPhone() { return contactPhone; }
    public String getTimezone() { return timezone; }
    String getOpeningHoursJson() { return openingHoursJson; }
    public String getCheckinCode() { return checkinCode; }
}
