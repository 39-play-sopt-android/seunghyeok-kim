package org.sopt.play.core.data.mapper

import org.sopt.play.core.domain.model.Post
import org.sopt.play.core.network.model.CreatePostRequestDto
import org.sopt.play.core.network.model.PostDetailResponseDto
import org.sopt.play.core.network.model.PostSummaryResponseDto
import org.sopt.play.core.network.model.UpdatePostRequestDto
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun formatToDotDate(rawDate: String?): String {
    if (rawDate.isNullOrBlank()) return ""
    return runCatching { LocalDateTime.parse(rawDate).format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) }
        .getOrDefault(rawDate)
}

fun PostSummaryResponseDto.toModel(): Post {
    return Post(
        id = id,
        title = title,
        content = content,
        author = author ?: "",
        createdAt = formatToDotDate(createdAt),
        updatedAt = formatToDotDate(updatedAt)
    )
}

fun PostDetailResponseDto.toModel(): Post {
    return Post(
        id = id,
        title = title,
        content = content,
        author = author ?: "",
        createdAt = formatToDotDate(createdAt),
        updatedAt = formatToDotDate(updatedAt)
    )
}

fun Post.toCreateDto(author: String = this.author): CreatePostRequestDto {
    return CreatePostRequestDto(
        title = title,
        content = content,
        author = author
    )
}

fun Post.toUpdateDto(): UpdatePostRequestDto {
    return UpdatePostRequestDto(
        title = title,
        content = content
    )
}
