package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.remote.TeamApi
import com.cowork.desktop.client.domain.model.Team
import com.cowork.desktop.client.domain.model.TeamCustomRole
import com.cowork.desktop.client.domain.model.TeamInvite
import com.cowork.desktop.client.domain.model.TeamInviteDuration
import com.cowork.desktop.client.domain.model.TeamJoinResult
import com.cowork.desktop.client.domain.model.TeamMember
import com.cowork.desktop.client.domain.model.TeamRoleOperation
import com.cowork.desktop.client.domain.model.TeamRoleOperationStatus
import com.cowork.desktop.client.domain.model.TeamRoleUpdate
import com.cowork.desktop.client.domain.model.TeamSummary
import kotlinx.coroutines.delay

class DefaultTeamRepository(
    private val authRepository: AuthRepository,
    private val teamApi: TeamApi,
    private val roleOperationPollIntervalMs: Long = 500,
    private val roleOperationMaxPolls: Int = 20,
) : TeamRepository {

    override suspend fun getMyTeams(): List<TeamSummary> =
        authorized { accessToken -> teamApi.getMyTeams(accessToken) }

    override suspend fun getTeam(teamId: Long): Team =
        authorized { accessToken -> teamApi.getTeam(accessToken, teamId) }

    override suspend fun getTeamMembers(teamId: Long): List<Long> =
        authorized { accessToken -> teamApi.getTeamMembers(accessToken, teamId) }

    override suspend fun getMembers(teamId: Long): List<TeamMember> =
        authorized { accessToken -> teamApi.getMembers(accessToken, teamId) }

    override suspend fun createTeam(name: String, description: String?): Team =
        authorized { accessToken -> teamApi.createTeam(accessToken, name, description) }

    override suspend fun updateTeam(
        teamId: Long,
        name: String?,
        description: String?,
        iconUrl: String?,
        clearDescription: Boolean,
    ): Team =
        authorized { accessToken -> teamApi.updateTeam(accessToken, teamId, name, description, iconUrl, clearDescription) }

    override suspend fun deleteTeam(teamId: Long) =
        authorized { accessToken -> teamApi.deleteTeam(accessToken, teamId) }

    override suspend fun inviteMembers(teamId: Long, userIds: List<Long>): List<TeamMember> =
        authorized { accessToken -> teamApi.inviteMembers(accessToken, teamId, userIds) }

    override suspend fun removeMember(teamId: Long, targetUserId: Long) =
        authorized { accessToken -> teamApi.removeMember(accessToken, teamId, targetUserId) }

    override suspend fun leaveTeam(teamId: Long, currentUserId: Long) =
        removeMember(teamId, currentUserId)

    override suspend fun createInvite(teamId: Long, duration: TeamInviteDuration): TeamInvite =
        authorized { accessToken -> teamApi.createInvite(accessToken, teamId, duration) }

    override suspend fun getInvites(teamId: Long): List<TeamInvite> =
        authorized { accessToken -> teamApi.getInvites(accessToken, teamId) }

    override suspend fun deleteInvite(teamId: Long, inviteCode: String) =
        authorized { accessToken -> teamApi.deleteInvite(accessToken, teamId, inviteCode) }

    override suspend fun joinTeam(inviteCode: String): TeamJoinResult =
        authorized { accessToken -> teamApi.joinTeam(accessToken, inviteCode) }

    override suspend fun getRoles(teamId: Long): List<TeamCustomRole> =
        authorized { accessToken -> teamApi.getRoles(accessToken, teamId) }

    override suspend fun createRole(
        teamId: Long,
        name: String,
        colorHex: String,
        priority: Int,
        mentionable: Boolean,
        permissions: Map<String, Boolean>,
    ) = awaitRoleOperation(teamId) { accessToken ->
        teamApi.createRole(accessToken, teamId, name, colorHex, priority, mentionable, permissions)
    }

    override suspend fun updateRole(teamId: Long, roleId: Long, update: TeamRoleUpdate) =
        awaitRoleOperation(teamId) { accessToken -> teamApi.updateRole(accessToken, teamId, roleId, update) }

    override suspend fun deleteRole(teamId: Long, roleId: Long) =
        awaitRoleOperation(teamId) { accessToken -> teamApi.deleteRole(accessToken, teamId, roleId) }

    override suspend fun assignRole(teamId: Long, targetUserId: Long, roleId: Long) =
        awaitRoleOperation(teamId) { accessToken -> teamApi.assignRole(accessToken, teamId, targetUserId, roleId) }

    override suspend fun revokeRole(teamId: Long, targetUserId: Long, roleId: Long) =
        awaitRoleOperation(teamId) { accessToken -> teamApi.revokeRole(accessToken, teamId, targetUserId, roleId) }

    override suspend fun getMemberRoles(teamId: Long, userId: Long): List<TeamCustomRole> =
        authorized { accessToken -> teamApi.getMemberRoles(accessToken, teamId, userId) }

    override suspend fun replaceTeamIcon(teamId: Long, bytes: ByteArray, contentType: String): String {
        val iconUrl = authorized { accessToken ->
            val presigned = teamApi.generateIconPresignedUrl(accessToken, teamId, contentType)
            teamApi.putIconToS3(presigned.uploadUrl, bytes, contentType)
            teamApi.confirmIconUpload(accessToken, presigned.objectKey)
        }
        return authorized { accessToken -> teamApi.updateIcon(accessToken, teamId, iconUrl) }
    }

    override suspend fun deleteTeamIcon(teamId: Long) =
        authorized { accessToken -> teamApi.deleteIcon(accessToken, teamId) }

    /** 202로 접수된 역할 작업을 SUCCEEDED가 될 때까지 조회하고, FAILED면 서버 사유로 실패시킨다. */
    private suspend fun awaitRoleOperation(teamId: Long, submit: suspend (String) -> TeamRoleOperation) {
        // 폴링은 요청마다 따로 인증해 토큰 갱신 재시도가 변경 요청을 다시 보내지 않게 한다.
        var operation = authorized(submit)
        var polls = 0
        while (true) {
            when (operation.status) {
                TeamRoleOperationStatus.Succeeded -> return
                TeamRoleOperationStatus.Failed -> error(operation.errorMessage ?: "역할 변경에 실패했습니다.")
                TeamRoleOperationStatus.Pending, TeamRoleOperationStatus.Processing ->
                    if (polls++ >= roleOperationMaxPolls) error("역할 변경이 아직 처리 중입니다. 잠시 후 새로고침해 주세요.")
            }
            delay(roleOperationPollIntervalMs)
            operation = authorized { accessToken -> teamApi.getRoleOperation(accessToken, teamId, operation.operationId) }
        }
    }

    private suspend fun <T> authorized(block: suspend (String) -> T): T =
        authRepository.authorized(block)
}
