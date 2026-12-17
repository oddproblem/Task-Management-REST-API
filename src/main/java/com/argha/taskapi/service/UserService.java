package com.argha.taskapi.service;

import com.argha.taskapi.dto.PageResponse;
import com.argha.taskapi.dto.UserResponse;
import com.argha.taskapi.exception.BadRequestException;
import com.argha.taskapi.exception.ResourceNotFoundException;
import com.argha.taskapi.model.Role;
import com.argha.taskapi.model.User;
import com.argha.taskapi.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service("userService")
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getUsers(Pageable pageable) {
        return PageResponse.from(userRepository.findAll(pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getByEmail(String email) {
        return toResponse(findByEmail(email));
    }

    public User findByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    /** Used in {@code @PreAuthorize} expressions: is user {@code id} the caller identified by {@code email}? */
    @Transactional(readOnly = true)
    public boolean isSelf(Long id, String email) {
        if (id == null || email == null) {
            return false;
        }
        return userRepository.findByEmail(email)
                .map(u -> id.equals(u.getId()))
                .orElse(false);
    }

    @Transactional
    public UserResponse updateRole(Long id, String role) {
        if (!Role.isValid(role)) {
            throw new BadRequestException("Role must be USER or ADMIN");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        user.setRole(role);
        return toResponse(userRepository.save(user));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
