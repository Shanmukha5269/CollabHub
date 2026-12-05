package com.collabHub.workspace.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * DTO for adding/inviting a member to a workspace
 * 
 * Request body for POST /api/workspaces/{id}/members
 * 
 * Example:
 * {
 *   "userId": 5,
 *   "role": "MEMBER"
 * }
 * 
 * Note: New members are always added as MEMBER. Transfer ownership using
 *       PUT /api/workspaces/{workspaceId}/transfer-ownership.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AddWorkspaceMemberDTO {

    /**
     * ID of the user to add to the workspace
     */
    @NotNull(message = "User ID is required")
    private Long userId;

    /**
     * Role to assign to the user in this workspace
     * Default: MEMBER
     * Only MEMBER is accepted; ownership is changed through transfer-ownership.
     */
    @Builder.Default
    private String role = "MEMBER";
}
