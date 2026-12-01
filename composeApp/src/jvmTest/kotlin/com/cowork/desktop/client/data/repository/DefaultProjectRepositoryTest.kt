package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.ProjectApi
import com.cowork.desktop.client.domain.model.GithubMergeResult
import com.cowork.desktop.client.domain.model.ProjectMember
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val BASE = "https://gw.test/api/project"

class DefaultProjectRepositoryTest {

    private fun repository(body: String): Pair<FakeHttpEngine, ProjectRepository> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, body) }
        return engine to DefaultProjectRepository(FakeAuthRepository(), ProjectApi(createHttpClient(engine), BASE))
    }

    @Test
    fun decodesProjectAccessUsersWithoutIdOrRole() = runBlocking {
        val (_, repo) = repository("""[{"projectId":7,"userId":42,"write":true},{"projectId":7,"userId":43,"write":false}]""")

        assertEquals(
            listOf(ProjectMember(7, 42, write = true), ProjectMember(7, 43, write = false)),
            repo.getMembers(7),
        )
    }

    @Test
    fun pullRequestDetailUsesRepoScopedPathAndAllowsNullMergeableState() = runBlocking {
        val (engine, repo) = repository(
            """{"number":5,"title":"feat","body":null,"author":"octo","state":"open","mergeable":null,
            "mergeableState":null,"reviewDecision":null,"headRef":"feat","baseRef":"main","htmlUrl":"https://github.com/o/r/pull/5"}""",
        )

        val pullRequest = repo.getGithubPullRequest(7, 3, 5)

        assertNull(pullRequest.mergeableState)
        assertEquals("$BASE/projects/7/github-repos/3/pulls/5", engine.requests.single().url)
    }

    @Test
    fun mergeResultDecodesWithoutAlreadyMerged() = runBlocking {
        val (engine, repo) = repository("""{"prNumber":5,"prUrl":"https://github.com/o/r/pull/5"}""")

        assertEquals(GithubMergeResult("https://github.com/o/r/pull/5", 5), repo.mergeGithubPullRequest(7, 3, 5))
        assertEquals("$BASE/projects/7/github-repos/3/pulls/5/merge", engine.requests.single().url)
    }
}
