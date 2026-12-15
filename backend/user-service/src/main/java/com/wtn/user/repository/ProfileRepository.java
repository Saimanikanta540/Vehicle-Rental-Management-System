package com.wtn.user.repository;

import com.wtn.user.entity.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ProfileRepository extends JpaRepository<Profile, Long> {
    // The primary key serializes concurrent retries. Never replace a customer's edited details.
    @Transactional
    @Modifying
    @Query(value = """
        INSERT INTO profiles (user_id, name, phone, updated_at)
        VALUES (:id, :name, :phone, UTC_TIMESTAMP(6))
        ON DUPLICATE KEY UPDATE user_id = user_id
        """, nativeQuery = true)
    void createIfMissing(long id, String name, String phone);
}
