package com.revocart.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "user_permission_groups")
@IdClass(UserPermissionGroup.UserPermissionGroupId.class)
public class UserPermissionGroup {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Id
    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "assigned_by")
    private UUID assignedBy;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @PrePersist
    void onCreate() {
        if (assignedAt == null) assignedAt = Instant.now();
    }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public UUID getGroupId() { return groupId; }
    public void setGroupId(UUID groupId) { this.groupId = groupId; }
    public UUID getAssignedBy() { return assignedBy; }
    public void setAssignedBy(UUID assignedBy) { this.assignedBy = assignedBy; }
    public Instant getAssignedAt() { return assignedAt; }

    public static class UserPermissionGroupId implements Serializable {
        private UUID userId;
        private UUID groupId;

        public UserPermissionGroupId() { }
        public UserPermissionGroupId(UUID userId, UUID groupId) {
            this.userId = userId;
            this.groupId = groupId;
        }
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof UserPermissionGroupId that)) return false;
            return Objects.equals(userId, that.userId) && Objects.equals(groupId, that.groupId);
        }
        @Override
        public int hashCode() { return Objects.hash(userId, groupId); }
    }
}
