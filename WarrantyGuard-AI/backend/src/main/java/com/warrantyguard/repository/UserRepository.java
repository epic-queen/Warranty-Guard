package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Spring Data generates the SQL for these method names automatically. */
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<User> findByResetToken(String token);
    List<User> findByRoleAndEnabledTrue(Role role);
    List<User> findByCustomerId(Long customerId);
    List<User> findByRoleInAndEnabledTrue(Collection<Role> roles);
}
