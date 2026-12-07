package com.cowork.desktop.client.domain.model

data class TeamSummary(
    val id: Long,
    val name: String,
    val iconUrl: String?,
    val myRole: TeamRole,
)

data class Team(
    val id: Long,
    val name: String,
    val description: String?,
    val iconUrl: String?,
    val ownerId: Long,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

enum class TeamRole {
    Owner,
    Admin,
    Member,
    Unknown;

    fun isAtLeastAdmin(): Boolean = this == Owner || this == Admin
}

data class TeamMember(
    val id: Long,
    val userId: Long,
    val role: TeamRole,
    val nickname: String?,
    val roles: List<TeamCustomRole>,
    val joinedAt: String,
)

data class TeamCustomRole(
    val id: Long,
    val teamId: Long,
    val name: String,
    val colorHex: String,
    val priority: Int,
    val mentionable: Boolean,
    val permissions: Map<String, Boolean>,
    val isDefault: Boolean,
    val createdAt: String?,
    val updatedAt: String?,
)

data class TeamRoleUpdate(
    val name: String? = null,
    val colorHex: String? = null,
    val priority: Int? = null,
    val mentionable: Boolean? = null,
    val permissions: Map<String, Boolean>? = null,
)

enum class TeamInviteDuration(val apiValue: String) {
    OneDay("1d"),
    SevenDays("7d"),
    ThirtyDays("30d"),
    Never("never"),
    Unknown(""),
}

data class TeamInvite(
    val inviteCode: String,
    val teamId: Long,
    val createdBy: Long,
    val duration: TeamInviteDuration,
    val expiresAt: String?,
    val expired: Boolean,
    val createdAt: String,
)

data class TeamJoinResult(
    val teamId: Long,
    val userId: Long,
    val role: TeamRole,
    val joinedAt: String,
    val nicknameFormatEnforced: Boolean,
    val nicknameFormatExample: String?,
)

data class TeamRoleOperation(
    val operationId: String,
    val status: TeamRoleOperationStatus,
    val role: TeamCustomRole?,
    val errorCode: String?,
    val errorMessage: String?,
)

enum class TeamRoleOperationStatus {
    Pending,
    Processing,
    Succeeded,
    Failed,
}
