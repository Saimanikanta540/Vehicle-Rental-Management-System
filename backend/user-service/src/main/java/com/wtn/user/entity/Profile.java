package com.wtn.user.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "profiles")
public class Profile {
    @Id
    private Long userId;
    private String name;
    private String phone;
    @Version
    private long version;
    private LocalDateTime updatedAt;

    protected Profile() {}

    public Profile(long userId, String name, String phone) {
        this.userId = userId;
        edit(name, phone);
    }

    public void edit(String name, String phone) {
        this.name = name;
        this.phone = phone;
        updatedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public Long getUserId() { return userId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public long getVersion() { return version; }
}
