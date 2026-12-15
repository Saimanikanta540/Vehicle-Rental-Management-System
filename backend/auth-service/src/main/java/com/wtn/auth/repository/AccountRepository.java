package com.wtn.auth.repository;

import com.wtn.auth.entity.Account;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByEmail(String email);
    Optional<Account> findByRegistrationKey(String registrationKey);
    boolean existsByEmail(String email);
}
