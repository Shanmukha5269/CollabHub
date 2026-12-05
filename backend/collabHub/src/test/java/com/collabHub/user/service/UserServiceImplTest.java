package com.collabHub.user.service;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.user.dto.UserRequestDTO;
import com.collabHub.user.dto.UserUpdateDTO;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void registrationValidationAllowsOmittedRoleAndRejectsOversizedName() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            UserRequestDTO requestWithoutRole = UserRequestDTO.builder()
                    .name("New user")
                    .email("new@example.com")
                    .password("password")
                    .build();

            assertTrue(validator.validate(requestWithoutRole).isEmpty());

            UserRequestDTO requestWithOversizedName = UserRequestDTO.builder()
                    .name("a".repeat(101))
                    .email("new@example.com")
                    .password("password")
                    .build();
            assertTrue(validator.validate(requestWithOversizedName).stream()
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("name")));

            UserRequestDTO requestWithOversizedEmail = UserRequestDTO.builder()
                    .name("New user")
                    .email("a".repeat(243) + "@example.com")
                    .password("password")
                    .build();
            assertTrue(validator.validate(requestWithOversizedEmail).stream()
                    .anyMatch(violation -> violation.getPropertyPath().toString().equals("email")));
        }
    }

    @Test
    void registrationAlwaysCreatesRegularUserEvenIfRequestAsksForAdmin() {
        UserRequestDTO request = UserRequestDTO.builder()
                .name("New user")
                .email("new@example.com")
                .password("password")
                .role(Role.ADMIN)
                .build();
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        userService.registerUser(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals(Role.USER, userCaptor.getValue().getRole());
    }

    @Test
    void cannotDeleteTheLastActiveAdministrator() {
        User administrator = User.builder().id(1L).name("Admin").email("admin@example.com")
                .password("encoded").role(Role.ADMIN).status(UserStatus.ACTIVE).build();
        when(userRepository.findById(administrator.getId())).thenReturn(Optional.of(administrator));
        when(userRepository.findByEmail(administrator.getEmail())).thenReturn(Optional.of(administrator));
        when(userRepository.findByRoleAndStatusAndDeletedAtIsNullForUpdate(Role.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(administrator));

        assertThrows(UserAccessDeniedException.class,
                () -> userService.deleteUser(administrator.getId(), administrator.getEmail()));

        verify(userRepository, org.mockito.Mockito.never()).save(administrator);
    }

    @Test
    void inactiveAdministratorCannotUpdateOtherUsers() {
        User inactiveAdmin = User.builder().id(1L).name("Admin").email("admin@example.com")
                .password("encoded").role(Role.ADMIN).status(UserStatus.INACTIVE).build();
        User target = User.builder().id(2L).name("User").email("user@example.com")
                .password("encoded").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(userRepository.findByEmail(inactiveAdmin.getEmail())).thenReturn(Optional.of(inactiveAdmin));

        assertThrows(UserAccessDeniedException.class,
                () -> userService.updateUserProfile(target.getId(),
                        UserUpdateDTO.builder().name("Changed").build(),
                        inactiveAdmin.getEmail()));

        verify(userRepository, org.mockito.Mockito.never()).save(target);
    }
}
