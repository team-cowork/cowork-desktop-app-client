package com.cowork.desktop.client.domain.model

data class UserProfile(
    val id: Long,
    val name: String,
    val email: String,
    val nickname: String?,
    val profileImageUrl: String?,
    val github: String?,
    val studentRole: String?,
    val studentNumber: String?,
    val major: String?,
    val specialty: String?,
    val description: String?,
    val roles: List<String>,
    val sex: String? = null,
    val status: String? = null,
    val customStatus: String? = null,
    val statusMessage: String? = null,
    val statusExpiresAt: String? = null,
    val accountDescription: String? = null,
    val bannerColor: String? = null,
)

/** 빈 문자열을 보내면 서버가 null로 저장하므로 nickname·description은 ""로 지울 수 있다. */
data class UserProfileUpdate(
    val name: String? = null,
    val description: String? = null,
    val nickname: String? = null,
    @Deprecated("github_id는 DataGSM 동기화 전용 읽기 전용 값이라 PATCH /users/me로 보내지 않는다.")
    val githubId: String? = null,
    @Deprecated("github_id는 DataGSM 동기화 전용 읽기 전용 값이라 PATCH /users/me로 보내지 않는다.")
    val clearGithubId: Boolean = false,
    val roles: List<String>? = null,
)

/**
 * PATCH /users/me/status. 서버는 요청에 들어 있는 필드만 덮어쓴다.
 * [updateMessage]가 false면 message를 보내지 않아 저장된 상태 메시지를 유지하고,
 * expiresAt은 값이 있거나 [clearExpiresAt]일 때만 보낸다.
 */
data class UserStatusUpdate(
    val customStatus: String,
    val message: String? = null,
    val expiresAt: String? = null,
    val updateMessage: Boolean = true,
    val clearExpiresAt: Boolean = false,
)

data class UserSearchCriteria(
    val name: String? = null,
    val nickname: String? = null,
    val major: String? = null,
    val studentRole: String? = null,
    val status: String? = null,
    val role: String? = null,
    val page: Int = 1,
    val pageSize: Int = 20,
    val sortBy: String = "id",
    val sortOrder: UserSortOrder = UserSortOrder.Ascending,
)

enum class UserSortOrder(val apiValue: String) {
    Ascending("asc"),
    Descending("desc"),
}

data class UserSearchPage(
    val items: List<UserProfile>,
    val hasNext: Boolean,
    val page: Int,
    val pageSize: Int,
    val totalCount: Long,
)
