package com.cowork.desktop.client.domain.model

data class Project(
    val id: Long,
    val teamId: Long,
    val name: String,
    val description: String?,
    val status: ProjectStatus,
    val createdBy: Long,
    val position: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val memberCount: Long? = null,
    val isPrivate: Boolean = false,
)

enum class ProjectStatus {
    Active,
    Archived,
    Unknown,
}

/** 프로젝트를 읽을 수 있는 사용자와 쓰기 권한 여부. 멤버 추가·삭제 API는 서버에서 제거됐다. */
data class ProjectMember(
    val projectId: Long,
    val userId: Long,
    val write: Boolean,
)

data class ProjectGithubRepo(
    val id: Long,
    val githubRepoUrl: String,
    val githubWebhookChannelId: Long?,
)

data class GithubPullRequestBoard(
    val draft: List<GithubPullRequestSummary>,
    val inReview: List<GithubPullRequestSummary>,
)

data class GithubPullRequestSummary(
    val number: Int,
    val title: String,
    val author: String,
    val state: String,
    val isDraft: Boolean,
    val isMerged: Boolean,
    val htmlUrl: String,
    val labels: List<String>,
    val createdAt: String,
    val updatedAt: String,
)

data class GithubPullRequest(
    val number: Int,
    val title: String,
    val body: String?,
    val author: String,
    val state: String,
    val mergeable: Boolean?,
    val mergeableState: String?,
    val reviewDecision: String?,
    val headRef: String,
    val baseRef: String,
    val htmlUrl: String,
)

data class GithubPullRequestFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String?,
)

data class GithubMergeResult(
    val prUrl: String,
    val prNumber: Int,
)

data class GithubApproveResult(
    val prUrl: String,
    val prNumber: Int,
)
