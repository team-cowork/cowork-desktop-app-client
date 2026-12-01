package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.remote.ProjectApi
import com.cowork.desktop.client.domain.model.GithubApproveResult
import com.cowork.desktop.client.domain.model.GithubMergeResult
import com.cowork.desktop.client.domain.model.GithubPullRequest
import com.cowork.desktop.client.domain.model.GithubPullRequestBoard
import com.cowork.desktop.client.domain.model.GithubPullRequestFile
import com.cowork.desktop.client.domain.model.Project
import com.cowork.desktop.client.domain.model.ProjectGithubRepo
import com.cowork.desktop.client.domain.model.ProjectMember

class DefaultProjectRepository(
    private val authRepository: AuthRepository,
    private val projectApi: ProjectApi,
) : ProjectRepository {

    override suspend fun getTeamProjects(teamId: Long): List<Project> =
        authorized { projectApi.getTeamProjects(it, teamId) }

    override suspend fun getMyProjects(): List<Project> =
        authorized { projectApi.getMyProjects(it) }

    override suspend fun getProject(projectId: Long): Project =
        authorized { projectApi.getProject(it, projectId) }

    override suspend fun createProject(teamId: Long, name: String, description: String?): Project =
        authorized { projectApi.createProject(it, teamId, name, description) }

    override suspend fun updateProject(
        projectId: Long,
        name: String?,
        description: String?,
        status: String?,
        clearDescription: Boolean,
    ): Project =
        authorized { projectApi.updateProject(it, projectId, name, description, status, clearDescription) }

    override suspend fun deleteProject(projectId: Long) =
        authorized { projectApi.deleteProject(it, projectId) }

    override suspend fun getMembers(projectId: Long): List<ProjectMember> =
        authorized { projectApi.getMembers(it, projectId) }

    override suspend fun getGithubRepos(projectId: Long): List<ProjectGithubRepo> =
        authorized { projectApi.getGithubRepos(it, projectId) }

    override suspend fun addGithubRepo(projectId: Long, repositoryUrl: String): ProjectGithubRepo =
        authorized { projectApi.addGithubRepo(it, projectId, repositoryUrl) }

    override suspend fun removeGithubRepo(projectId: Long, repoId: Long) =
        authorized { projectApi.removeGithubRepo(it, projectId, repoId) }

    override suspend fun getGithubPullRequests(projectId: Long, repoId: Long): GithubPullRequestBoard =
        authorized { projectApi.getGithubPullRequests(it, projectId, repoId) }

    override suspend fun getGithubPullRequest(projectId: Long, repoId: Long, prNumber: Int): GithubPullRequest =
        authorized { projectApi.getGithubPullRequest(it, projectId, repoId, prNumber) }

    override suspend fun getGithubPullRequestFiles(projectId: Long, repoId: Long, prNumber: Int): List<GithubPullRequestFile> =
        authorized { projectApi.getGithubPullRequestFiles(it, projectId, repoId, prNumber) }

    override suspend fun mergeGithubPullRequest(projectId: Long, repoId: Long, prNumber: Int): GithubMergeResult =
        authorized { projectApi.mergeGithubPullRequest(it, projectId, repoId, prNumber) }

    override suspend fun approveGithubPullRequest(projectId: Long, repoId: Long, prNumber: Int): GithubApproveResult =
        authorized { projectApi.approveGithubPullRequest(it, projectId, repoId, prNumber) }

    override suspend fun reorderProjects(teamId: Long, orderedProjectIds: List<Long>): List<Project> =
        authorized { projectApi.reorderProjects(it, teamId, orderedProjectIds) }

    private suspend fun <T> authorized(block: suspend (String) -> T): T =
        authRepository.authorized(block)
}
