package com.wtn.auth.repository;

import com.wtn.auth.entity.Account;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByEmail(String email);
    Optional<Account> findByRegistrationKey(String registrationKey);
    boolean existsByEmail(String email);
    List<Account> findByProfileStatusOrderByUserId(String profileStatus);

    @Modifying
    @Transactional
    @Query("update Account a set a.profileStatus = 'CREATED', a.version = a.version + 1 " +
           "where a.userId = :id and a.profileStatus = 'PENDING'")
    void markProfileCreated(long id);
}
