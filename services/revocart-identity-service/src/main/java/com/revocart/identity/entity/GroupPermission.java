package com.revocart.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "group_permissions")
@IdClass(GroupPermission.GroupPermissionId.class)
public class GroupPermission {

    @Id
    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Id
    @Column(name = "permission_id", nullable = false)
    private UUID permissionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "permission_id", insertable = false, updatable = false)
    private Permission permission;

    public UUID getGroupId() { return groupId; }
    public void setGroupId(UUID groupId) { this.groupId = groupId; }
    public UUID getPermissionId() { return permissionId; }
    public void setPermissionId(UUID permissionId) { this.permissionId = permissionId; }
    public Permission getPermission() { return permission; }
    public void setPermission(Permission permission) { this.permission = permission; }

    public static class GroupPermissionId implements Serializable {
        private UUID groupId;
        private UUID permissionId;

        public GroupPermissionId() { }
        public GroupPermissionId(UUID groupId, UUID permissionId) {
            this.groupId = groupId;
            this.permissionId = permissionId;
        }
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof GroupPermissionId that)) return false;
            return Objects.equals(groupId, that.groupId) && Objects.equals(permissionId, that.permissionId);
        }
        @Override
        public int hashCode() { return Objects.hash(groupId, permissionId); }
    }
}
