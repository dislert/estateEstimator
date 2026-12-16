package com.example.estateestimator.admin.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.admin.dto.AdminUserResponse;
import com.example.estateestimator.admin.exception.InvalidAdminOperationException;
import com.example.estateestimator.security.AuthUser;
import com.example.estateestimator.user.entity.User;
import com.example.estateestimator.user.exception.UserNotFoundException;
import com.example.estateestimator.user.repository.UserRepository;

@Service
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository users;

    public AdminUserService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public AdminUserResponse block(UUID userId, AuthUser admin) {
        if (userId.equals(admin.id())) {
            throw new InvalidAdminOperationException("You cannot block your own account");
        }
        User user = users.findByIdWithRoles(userId).orElseThrow(UserNotFoundException::new);
        user.block();
        users.saveAndFlush(user);
        log.info("Admin {} blocked user {}", admin.id(), userId);
        return AdminUserResponse.from(user);
    }

    @Transactional
    public AdminUserResponse unblock(UUID userId) {
        User user = users.findByIdWithRoles(userId).orElseThrow(UserNotFoundException::new);
        user.unblock();
        users.saveAndFlush(user);
        log.info("User {} unblocked", userId);
        return AdminUserResponse.from(user);
    }

    /** Список пользователей для админки с необязательным поиском по email/имени/фамилии. */
    @Transactional(readOnly = true)
    public List<AdminUserResponse> list(String query) {
        String q = query == null ? null : query.trim().toLowerCase(Locale.ROOT);
        return users.findAllWithRoles().stream()
                .filter(user -> q == null || q.isEmpty() || matches(user, q))
                .map(AdminUserResponse::from)
                .toList();
    }

    private static boolean matches(User user, String q) {
        return contains(user.getEmail(), q)
                || contains(user.getFirstName(), q)
                || contains(user.getLastName(), q)
                || contains(user.getFirstName() + " " + user.getLastName(), q);
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }
}
