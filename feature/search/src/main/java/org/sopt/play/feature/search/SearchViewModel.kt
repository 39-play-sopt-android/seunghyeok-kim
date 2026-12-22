package org.sopt.play.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import org.sopt.play.core.domain.model.Post
import org.sopt.play.core.domain.usecase.CreatePostUseCase
import org.sopt.play.core.domain.usecase.DeletePostUseCase
import org.sopt.play.core.domain.usecase.GetPostsUseCase
import org.sopt.play.core.domain.usecase.UpdatePostUseCase

sealed interface SearchUiState {
    data object Loading : SearchUiState
    data class Success(
        val posts: List<Post> = emptyList(),
        val keyword: String = "",
        val isLoading: Boolean = false,
        val isBottomSheetOpen: Boolean = false,
        val editingPost: Post? = null,
        val deletingPostId: Long? = null
    ) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

sealed interface SearchIntent {
    data class SearchKeyword(val keyword: String) : SearchIntent
    data class SubmitSearch(val keyword: String) : SearchIntent
    data class CreatePost(val title: String, val content: String) : SearchIntent
    data class UpdatePost(val postId: Long, val title: String, val content: String) : SearchIntent
    data class DeletePost(val postId: Long) : SearchIntent
    data class OpenBottomSheet(val editingPost: Post? = null) : SearchIntent
    data object CloseBottomSheet : SearchIntent
    data class OpenDeleteModal(val postId: Long) : SearchIntent
    data object CloseDeleteModal : SearchIntent
}

sealed interface SearchEvent {
    data class ShowToast(val message: String) : SearchEvent
}

class SearchViewModel(
    private val getPostsUseCase: GetPostsUseCase,
    private val createPostUseCase: CreatePostUseCase,
    private val updatePostUseCase: UpdatePostUseCase,
    private val deletePostUseCase: DeletePostUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<SearchUiState>(
        SearchUiState.Success(posts = emptyList())
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val _event = Channel<SearchEvent>(Channel.BUFFERED)
    val event = _event.receiveAsFlow()
    private var fetchJob: Job? = null

    init {
        fetchPosts()
    }

    fun onIntent(intent: SearchIntent) {
        when (intent) {
            is SearchIntent.SearchKeyword -> {
                val current = _uiState.value as? SearchUiState.Success ?: return
                if (current.keyword != intent.keyword) {
                    fetchPosts(keyword = intent.keyword, delayMillis = if (intent.keyword.isBlank()) 0L else 300L)
                }
            }
            is SearchIntent.SubmitSearch -> fetchPosts(keyword = intent.keyword)
            is SearchIntent.CreatePost -> createPost(intent.title, intent.content)
            is SearchIntent.UpdatePost -> updatePost(intent.postId, intent.title, intent.content)
            is SearchIntent.DeletePost -> deletePost(intent.postId)
            is SearchIntent.OpenBottomSheet -> openBottomSheet(intent.editingPost)
            is SearchIntent.CloseBottomSheet -> closeBottomSheet()
            is SearchIntent.OpenDeleteModal -> openDeleteModal(intent.postId)
            is SearchIntent.CloseDeleteModal -> closeDeleteModal()
        }
    }

    private fun fetchPosts(keyword: String? = null, delayMillis: Long = 0L) {
        val effectiveKeyword = if (keyword.isNullOrBlank()) null else keyword
        fetchJob?.cancel()
        val current = _uiState.value as? SearchUiState.Success ?: SearchUiState.Success()
        _uiState.value = current.copy(
            keyword = keyword.orEmpty(),
            posts = if (current.keyword == keyword.orEmpty()) current.posts else emptyList(),
            isLoading = true
        )
        fetchJob = viewModelScope.launch {
            if (delayMillis > 0) delay(delayMillis)
            val result = getPostsUseCase(keyword = effectiveKeyword)
            coroutineContext.ensureActive()
            result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val latest = _uiState.value as? SearchUiState.Success ?: return@launch
            _uiState.value = latest.copy(isLoading = false)
            result
                .onSuccess { postList ->
                    val state = _uiState.value as? SearchUiState.Success ?: return@onSuccess
                    _uiState.value = state.copy(posts = postList)
                }
                .onFailure { error ->
                    _event.trySend(SearchEvent.ShowToast(error.message ?: "게시글을 불러오는데 실패했습니다."))
                }
        }
    }

    private fun createPost(title: String, content: String) {
        viewModelScope.launch {
            createPostUseCase(title, content)
                .onSuccess {
                    _event.trySend(SearchEvent.ShowToast("게시글이 작성되었습니다."))
                    closeBottomSheet()
                    refreshPosts()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _event.trySend(SearchEvent.ShowToast(error.message ?: "작성에 실패했습니다."))
                }
        }
    }

    private fun updatePost(postId: Long, title: String, content: String) {
        closeBottomSheet()
        viewModelScope.launch {
            updatePostUseCase(postId, title, content)
                .onSuccess {
                    _event.trySend(SearchEvent.ShowToast("게시글이 수정되었습니다."))
                    refreshPosts()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _event.trySend(SearchEvent.ShowToast(error.message ?: "수정에 실패했습니다."))
                }
        }
    }

    private fun deletePost(postId: Long) {
        viewModelScope.launch {
            deletePostUseCase(postId)
                .onSuccess {
                    _event.trySend(SearchEvent.ShowToast("게시글이 삭제되었습니다."))
                    closeDeleteModal()
                    refreshPosts()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _event.trySend(SearchEvent.ShowToast(error.message ?: "삭제에 실패했습니다."))
                }
        }
    }

    private fun refreshPosts() {
        val keyword = (_uiState.value as? SearchUiState.Success)?.keyword
        fetchPosts(keyword)
    }

    private fun openBottomSheet(editingPost: Post? = null) {
        val current = _uiState.value as? SearchUiState.Success ?: return
        _uiState.value = current.copy(isBottomSheetOpen = true, editingPost = editingPost)
    }

    private fun closeBottomSheet() {
        val current = _uiState.value as? SearchUiState.Success ?: return
        _uiState.value = current.copy(isBottomSheetOpen = false, editingPost = null)
    }

    private fun openDeleteModal(postId: Long) {
        val current = _uiState.value as? SearchUiState.Success ?: return
        _uiState.value = current.copy(deletingPostId = postId)
    }

    private fun closeDeleteModal() {
        val current = _uiState.value as? SearchUiState.Success ?: return
        _uiState.value = current.copy(deletingPostId = null)
    }
}
