package org.sopt.play.core.data.repository

import kotlinx.coroutines.flow.first
import org.sopt.play.core.data.mapper.toModel
import org.sopt.play.core.data.util.suspendRunCatching
import org.sopt.play.core.datastore.UserLocalDataSource
import org.sopt.play.core.domain.model.Post
import org.sopt.play.core.domain.repository.PostRepository
import org.sopt.play.core.network.model.CreatePostRequestDto
import org.sopt.play.core.network.model.UpdatePostRequestDto
import org.sopt.play.core.network.service.PostService

class PostRepositoryImpl(
    private val postService: PostService,
    private val userLocalDataSource: UserLocalDataSource
) : PostRepository {
    override suspend fun getPosts(keyword: String?, page: Int, size: Int): Result<List<Post>> {
        return suspendRunCatching {
            val response = postService.getPosts(keyword = keyword, size = size)
            check(response.isSuccess) { response.message }
            response.data?.posts?.map { it.toModel() } ?: emptyList()
        }
    }

    override suspend fun createPost(title: String, content: String): Result<Unit> {
        return suspendRunCatching {
            val authorName = userLocalDataSource.currentUserNameFlow.first()
            val response = postService.createPost(CreatePostRequestDto(title = title, content = content, author = authorName))
            check(response.isSuccess) { response.message }
            Unit
        }
    }

    override suspend fun updatePost(postId: Long, title: String, content: String): Result<Unit> {
        return suspendRunCatching {
            val response = postService.updatePost(postId, UpdatePostRequestDto(title = title, content = content))
            check(response.isSuccess) { response.message }
            Unit
        }
    }

    override suspend fun deletePost(postId: Long): Result<Unit> {
        return suspendRunCatching {
            val response = postService.deletePost(postId)
            check(response.isSuccess) { response.message }
            Unit
        }
    }
}
