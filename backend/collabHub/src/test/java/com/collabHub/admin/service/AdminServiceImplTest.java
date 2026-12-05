package com.collabHub.admin.service;

import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.admin.dto.AdminStatisticsDTO;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import com.collabHub.workspace.repository.WorkspaceRepository;
import com.collabHub.workspace.service.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkspaceService workspaceService;

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @InjectMocks
    private AdminServiceImpl adminService;

    @Test
    void activeAdminCanPromoteAnActiveUser() {
        User admin = user(1L, "admin@example.com", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2L, "user@example.com", Role.USER, UserStatus.ACTIVE);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(userRepository.save(target)).thenReturn(target);

        assertEquals(Role.ADMIN, adminService.promoteUser(target.getId(), admin.getEmail()).getRole());

        verify(userRepository).save(target);
    }

    @Test
    void inactiveAdminCannotPromoteUsers() {
        User admin = user(1L, "admin@example.com", Role.ADMIN, UserStatus.BANNED);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));

        assertThrows(UserAccessDeniedException.class,
                () -> adminService.promoteUser(2L, admin.getEmail()));

        verify(userRepository, never()).findById(2L);
    }

    @Test
    void cannotBanAnotherAdministrator() {
        User admin = user(1L, "admin@example.com", Role.ADMIN, UserStatus.ACTIVE);
        User target = user(2L, "other-admin@example.com", Role.ADMIN, UserStatus.ACTIVE);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.findById(target.getId())).thenReturn(Optional.of(target));

        assertThrows(UserAccessDeniedException.class,
                () -> adminService.banUser(target.getId(), true, admin.getEmail()));

        verify(userRepository, never()).save(target);
    }

    @Test
    void userStatisticsIncludeSoftDeletedAccountsInTotalsAndStatusCounts() {
        User admin = user(1L, "admin@example.com", Role.ADMIN, UserStatus.ACTIVE);
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(userRepository.count()).thenReturn(10L);
        when(userRepository.countByStatusIncludingDeleted(UserStatus.ACTIVE)).thenReturn(5L);
        when(userRepository.countByStatusIncludingDeleted(UserStatus.INACTIVE)).thenReturn(3L);
        when(userRepository.countByStatusIncludingDeleted(UserStatus.BANNED)).thenReturn(2L);
        when(userRepository.countByRoleIncludingDeleted(Role.ADMIN)).thenReturn(2L);
        when(userRepository.countByRoleIncludingDeleted(Role.USER)).thenReturn(8L);
        when(userRepository.countNewUsersThisMonth()).thenReturn(1L);
        when(userRepository.countNewUsersThisWeek(any())).thenReturn(1L);
        when(userRepository.countUsersActiveAfter(any())).thenReturn(2L);
        when(userRepository.countUsersActiveThisMonth()).thenReturn(3L);

        AdminStatisticsDTO statistics = adminService.getUserStatistics(admin.getEmail());

        assertEquals(10L, statistics.getTotalUsers());
        assertEquals(3L, statistics.getInactiveUsers());
        assertEquals(2L, statistics.getAdminCount());
        assertEquals(8L, statistics.getRegularUserCount());
    }

    private User user(Long id, String email, Role role, UserStatus status) {
        return User.builder().id(id).name(email).email(email).password("encoded")
                .role(role).status(status).build();
    }
}
