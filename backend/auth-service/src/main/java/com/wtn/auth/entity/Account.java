package com.wtn.auth.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userId;
    private String email;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Role role = Role.CUSTOMER;
    private boolean enabled = true;
    @Version
    private long version;
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);
    private String registrationKey;
    private String pendingName;
    private String pendingPhone;
    private String profileStatus = "PENDING";

    protected Account() {}

    public Account(String email, String passwordHash, String registrationKey, String name, String phone) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.registrationKey = registrationKey;
        this.pendingName = name;
        this.pendingPhone = phone;
    }

    public boolean matchesRegistration(String email, String name, String phone) {
        return this.email.equals(email) && pendingName.equals(name) && pendingPhone.equals(phone);
    }

    public Long getUserId() { return userId; }
    public String getPendingName() { return pendingName; }
    public String getPendingPhone() { return pendingPhone; }
    public String getProfileStatus() { return profileStatus; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public boolean isEnabled() { return enabled; }
}
