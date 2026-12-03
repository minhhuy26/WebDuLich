package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class UserAccountService {
    private final UserRepository users;
    private final PasswordEncoder passwords;

    public UserAccountService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    public List<User> findAll() {
        return users.findAll();
    }

    public List<User> activeOperators() {
        return users.findByRole(UserRole.ROLE_OPERATOR).stream()
                .filter(user -> Boolean.TRUE.equals(user.getStatus())).toList();
    }

    public RegistrationErrors registrationErrors(User form, String confirmation, boolean agreedToTerms) {
        String confirmationError = null;
        if (confirmation == null || confirmation.isBlank()) {
            confirmationError = "Vui lòng nhập lại mật khẩu để xác nhận!";
        } else if (!confirmation.equals(form.getPassword())) {
            confirmationError = "Mật khẩu xác nhận không trùng khớp!";
        }
        return new RegistrationErrors(
                users.existsByUsername(form.getUsername()) ? "Tên đăng nhập này đã có người sử dụng!" : null,
                users.existsByEmail(form.getEmail()) ? "Email này đã được đăng ký tài khoản!" : null,
                confirmationError,
                agreedToTerms ? null : "Bạn cần đồng ý với Điều khoản sử dụng và Chính sách bảo mật!");
    }

    public record RegistrationErrors(String username, String email, String confirmation, String terms) {}

    @Transactional
    public void registerTraveler(User form) {
        saveNewAccount(form.getUsername(), form.getPassword(), form.getFullName(), form.getEmail(), form.getPhone(),
                UserRole.ROLE_TRAVELER);
    }

    @Transactional
    public void createAccount(String username, String password, String fullName, String email, String phone, UserRole role) {
        String cleanUsername = username == null ? "" : username.trim();
        String cleanEmail = email == null ? "" : email.trim();
        if (cleanUsername.isEmpty() || cleanEmail.isEmpty()) {
            throw new BusinessException("Tên đăng nhập và email không được để trống!");
        }
        if (password == null || password.trim().length() < 6) {
            throw new BusinessException("Mật khẩu phải có độ dài từ 6 ký tự trở lên!");
        }
        if (users.existsByUsername(cleanUsername)) {
            throw new BusinessException("Tên đăng nhập đã tồn tại!");
        }
        if (users.existsByEmail(cleanEmail)) {
            throw new BusinessException("Email này đã được sử dụng cho tài khoản khác!");
        }
        saveNewAccount(cleanUsername, password, fullName.trim(), cleanEmail, phone == null ? null : phone.trim(), role);
    }

    private void saveNewAccount(String username, String password, String fullName, String email, String phone, UserRole role) {
        users.save(new User(username, passwords.encode(password), fullName, email, phone, role));
    }

    @Transactional
    public void changePassword(String username, String current, String replacement, String confirmation) {
        User user = users.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản!"));
        if (current == null || current.isBlank()) {
            throw new BusinessException("Vui lòng nhập mật khẩu hiện tại!");
        }
        if (!passwords.matches(current, user.getPassword())) {
            throw new BusinessException("Mật khẩu hiện tại không chính xác!");
        }
        if (replacement == null || replacement.trim().length() < 6) {
            throw new BusinessException("Mật khẩu mới phải có độ dài từ 6 ký tự trở lên!");
        }
        if (!replacement.equals(confirmation)) {
            throw new BusinessException("Mật khẩu xác nhận không trùng khớp với mật khẩu mới!");
        }
        if (passwords.matches(replacement, user.getPassword())) {
            throw new BusinessException("Mật khẩu mới không được trùng với mật khẩu hiện tại!");
        }
        user.setPassword(passwords.encode(replacement));
        users.save(user);
    }

    @Transactional
    public User toggleStatus(Long id, String signedInUsername) {
        User user = users.findById(id).orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản!"));
        if (user.getUsername().equals(signedInUsername)) {
            throw new BusinessException("Không thể tự khóa tài khoản quản trị đang đăng nhập!");
        }
        user.setStatus(!Boolean.TRUE.equals(user.getStatus()));
        return users.save(user);
    }
}
