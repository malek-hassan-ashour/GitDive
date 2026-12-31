package com.gitdive.app.ui.screens.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.GhCreateCommentRequest
import com.gitdive.app.data.model.GhIssue
import com.gitdive.app.data.model.GhIssueComment
import com.gitdive.app.data.remote.GitHubApiService
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

enum class IssueFilter(val apiState: String) {
    OPEN("open"),
    CLOSED("closed")
}

data class IssueDetailState(
    val issue: GhIssue,
    val comments: List<GhIssueComment> = emptyList(),
    val loadingComments: Boolean = false,
    val postingReply: Boolean = false,
    val error: String? = null
)

data class IssuesScreenState(
    val filter: IssueFilter = IssueFilter.OPEN,
    val issues: UiState<List<GhIssue>> = UiState.Loading,
    val selected: IssueDetailState? = null,
    val hasToken: Boolean = false,
    val feedbackKey: String? = null
)

class IssuesViewModel(
    private val api: GitHubApiService,
    private val settings: SettingsStore,
    private val owner: String,
    private val repo: String
) : ViewModel() {

    private val _state = MutableStateFlow(IssuesScreenState())
    val state: StateFlow<IssuesScreenState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settings.settings.collect { current ->
                _state.update { it.copy(hasToken = current.token.isNotBlank()) }
            }
        }
        loadIssues(IssueFilter.OPEN)
    }

    fun selectFilter(filter: IssueFilter) {
        if (_state.value.filter == filter && _state.value.issues is UiState.Success) return
        _state.update { it.copy(filter = filter) }
        loadIssues(filter)
    }

    fun retry() = loadIssues(_state.value.filter)

    fun loadIssues(filter: IssueFilter = _state.value.filter) {
        _state.update { it.copy(issues = UiState.Loading) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val raw = api.getIssues(
                    owner = owner,
                    repo = repo,
                    state = filter.apiState,
                    perPage = 40
                )
                // GitHub /issues also returns pull requests; keep true issues only.
                val filtered = raw.filterNot { it.isPullRequest }
                _state.update { it.copy(issues = UiState.Success(filtered)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                val mapped = when (e.code()) {
                    403, 429 -> AppException.RateLimit()
                    404 -> AppException.NotFound()
                    else -> AppException.Generic()
                }
                _state.update { it.copy(issues = UiState.Error(mapped)) }
            } catch (_: IOException) {
                _state.update { it.copy(issues = UiState.Error(AppException.Network())) }
            } catch (_: Exception) {
                _state.update { it.copy(issues = UiState.Error(AppException.Generic())) }
            }
        }
    }

    fun openIssue(issue: GhIssue) {
        _state.update {
            it.copy(
                selected = IssueDetailState(issue = issue, loadingComments = true)
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val comments = api.getIssueComments(owner, repo, issue.number, perPage = 60)
                _state.update { current ->
                    val sel = current.selected?.takeIf { it.issue.number == issue.number }
                        ?: return@update current
                    current.copy(
                        selected = sel.copy(
                            comments = comments,
                            loadingComments = false,
                            error = null
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { current ->
                    val sel = current.selected?.takeIf { it.issue.number == issue.number }
                        ?: return@update current
                    current.copy(
                        selected = sel.copy(
                            loadingComments = false,
                            error = e.message
                        )
                    )
                }
            }
        }
    }

    fun dismissIssue() {
        _state.update { it.copy(selected = null) }
    }

    fun postReply(body: String, onSuccess: () -> Unit) {
        val trimmed = body.trim()
        val selected = _state.value.selected ?: return
        if (trimmed.isEmpty()) return
        if (!_state.value.hasToken) {
            _state.update { it.copy(feedbackKey = "needs_token") }
            return
        }
        _state.update { it.copy(selected = selected.copy(postingReply = true, error = null)) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val posted = api.createIssueComment(
                    owner = owner,
                    repo = repo,
                    issueNumber = selected.issue.number,
                    request = GhCreateCommentRequest(trimmed)
                )
                _state.update { current ->
                    val sel = current.selected?.takeIf { it.issue.number == selected.issue.number }
                        ?: return@update current
                    val updatedIssue = sel.issue.copy(commentsCount = sel.issue.commentsCount + 1)
                    val updatedList = (current.issues as? UiState.Success)?.data?.map {
                        if (it.number == updatedIssue.number) updatedIssue else it
                    }
                    current.copy(
                        selected = sel.copy(
                            issue = updatedIssue,
                            comments = sel.comments + posted,
                            postingReply = false
                        ),
                        issues = if (updatedList != null) UiState.Success(updatedList) else current.issues,
                        feedbackKey = "posted"
                    )
                }
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { current ->
                    val sel = current.selected ?: return@update current
                    current.copy(
                        selected = sel.copy(postingReply = false, error = e.message)
                    )
                }
            }
        }
    }

    fun clearFeedback() {
        _state.update { it.copy(feedbackKey = null) }
    }
}
