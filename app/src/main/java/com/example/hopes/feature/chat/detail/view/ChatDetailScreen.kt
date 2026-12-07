package com.example.hopes.feature.chat.detail.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.hopes.core.designsystem.AppSpacing
import com.example.hopes.core.designsystem.component.HopesAlertDialog
import com.example.hopes.core.designsystem.component.HopesHeaderAction
import com.example.hopes.core.designsystem.component.HopesOfflineBanner
import com.example.hopes.core.designsystem.component.HopesRetryMessage
import com.example.hopes.core.designsystem.component.HopesSubScreenFrame
import com.example.hopes.core.designsystem.component.HopesToast
import com.example.hopes.feature.chat.detail.view.component.ChatAnswerCard
import com.example.hopes.feature.chat.detail.view.component.ChatAnswerFeedbackRow
import com.example.hopes.feature.chat.detail.view.component.ChatAnswerGenerating
import com.example.hopes.feature.chat.detail.view.component.ChatDraftAttachments
import com.example.hopes.feature.chat.detail.view.component.ChatFollowUpQuestionsCard
import com.example.hopes.feature.chat.detail.view.component.ChatLocationCard
import com.example.hopes.feature.chat.detail.view.component.ChatMessageAttachments
import com.example.hopes.feature.chat.detail.view.component.ChatPendingStatus
import com.example.hopes.feature.chat.detail.view.component.ChatStopAnswerButton
import com.example.hopes.feature.chat.detail.view.component.ChatUserBubble
import com.example.hopes.feature.chat.detail.view.component.chatAttachmentSummary
import com.example.hopes.feature.chat.detail.viewmodel.ChatAnswerFailureReason
import com.example.hopes.feature.chat.detail.viewmodel.ChatAttachmentKind
import com.example.hopes.feature.chat.detail.viewmodel.ChatAttachmentStatus
import com.example.hopes.feature.chat.detail.viewmodel.ChatAttachmentUiModel
import com.example.hopes.feature.chat.detail.viewmodel.ChatDetailScreenEvent
import com.example.hopes.feature.chat.detail.viewmodel.ChatDetailUiState
import com.example.hopes.feature.chat.detail.viewmodel.ChatLocationUiState
import com.example.hopes.feature.chat.detail.viewmodel.ChatMessageUiModel
import com.example.hopes.feature.chat.detail.viewmodel.MAX_ATTACHMENT_COUNT
import com.example.hopes.feature.chat.detail.viewmodel.limitAttachmentCount
import com.example.hopes.feature.chat.view.component.ChatComposer
import com.example.hopes.ui.theme.HopesTextStyles
import com.example.hopes.ui.theme.HopesTheme
import com.teamnative.hopes.R

/**
 * 피그마 08 채팅 상세 화면이다. 질문 말풍선과 문단 정리된 답변 카드를 쌓고, 하단에 추가 질문 입력창을 둔다.
 *
 * @param subtitle 헤더 제목 아래 문구다(예: "소프트웨어개발과 · Frontend").
 * @param toastMessage 복사 완료처럼 잠깐 띄울 안내다.
 * @param onAttachClick 입력창 + 버튼을 누르면 부른다. 자료 첨부 시트(09)를 연다.
 * @param onNewChatConfirm 헤더 "새 대화"를 눌러 확인 다이얼로그(08-8)에서 새 대화를 고르면 부른다.
 */
@Composable
fun ChatDetailScreen(
    uiState: ChatDetailUiState,
    subtitle: String,
    onEvent: (ChatDetailScreenEvent) -> Unit,
    onCopyAnswer: (String) -> Unit,
    onShareAnswer: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    toastMessage: String? = null,
    onToastDismiss: () -> Unit = {},
    onNewChatConfirm: () -> Unit = {},
    onAttachClick: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onViewSchoolMap: (buildingName: String, accuracyMeters: Int?) -> Unit = { _, _ -> },
) {
    val scrollState = rememberScrollState()
    var isNewChatDialogVisible by rememberSaveable { mutableStateOf(false) }
    val lastAnswerIndex = uiState.messages.indexOfLast { !it.isUser }

    // 메시지가 늘거나 답변 생성·실패 표시가 바뀌면 맨 아래로 스크롤한다.
    LaunchedEffect(uiState.messages, uiState.isSending, uiState.failedQuestion, uiState.pendingQuestion) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    HopesSubScreenFrame(
        title = uiState.title.ifBlank { stringResource(R.string.chat_detail_title) },
        subtitle = subtitle,
        onBackClick = { onEvent(ChatDetailScreenEvent.BackClicked) },
        scrollState = scrollState,
        headerAction =
            HopesHeaderAction(
                text = stringResource(R.string.chat_new_chat),
                onClick = { isNewChatDialogVisible = true },
            ),
        bottomButton = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Item)) {
                if (uiState.failedAttachmentDeletionIds.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.chat_attach_delete_failed, uiState.failedAttachmentDeletionIds.size),
                        color = MaterialTheme.colorScheme.error,
                        style = HopesTextStyles.Caption,
                    )
                    TextButton(onClick = { onEvent(ChatDetailScreenEvent.AttachmentDeletionRetryClicked) }) {
                        Text(text = stringResource(R.string.chat_attach_retry_delete))
                    }
                }
                if (uiState.draftAttachments.isNotEmpty()) {
                    ChatDraftAttachments(
                        attachments = uiState.draftAttachments,
                        onRemove = { onEvent(ChatDetailScreenEvent.AttachmentRemoved(it.uri)) },
                        onRetry = { onEvent(ChatDetailScreenEvent.AttachmentRetryClicked(it.uri)) },
                    )
                }

                ChatComposer(
                    value = uiState.replyText,
                    onValueChange = { onEvent(ChatDetailScreenEvent.ReplyChanged(it)) },
                    onSubmitClick = { onEvent(ChatDetailScreenEvent.ReplySubmitted) },
                    placeholder =
                        when {
                            uiState.isOffline -> {
                                stringResource(R.string.chat_offline_placeholder)
                            }

                            uiState.isSending -> {
                                stringResource(R.string.chat_generating_placeholder)
                            }

                            uiState.draftAttachments.isNotEmpty() -> {
                                stringResource(R.string.chat_attach_question_placeholder)
                            }

                            else -> {
                                stringResource(R.string.chat_additional_question)
                            }
                        },
                    isEnabled = uiState.isReplyEnabled,
                    isSubmitAllowed = uiState.canSendDraftAttachments,
                    onAttachClick = onAttachClick,
                )
            }
        },
        toast =
            if (toastMessage != null || uiState.isSending) {
                {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.Compact),
                    ) {
                        if (toastMessage != null) {
                            HopesToast(message = toastMessage, onDismiss = onToastDismiss)
                        }
                        if (uiState.isSending) {
                            ChatStopAnswerButton(onClick = { onEvent(ChatDetailScreenEvent.StopClicked) })
                        }
                    }
                }
            } else {
                null
            },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Item),
        ) {
            if (uiState.isOffline) {
                HopesOfflineBanner(message = stringResource(R.string.chat_offline_banner))
            }

            when {
                uiState.isLoading -> {
                    Text(
                        text = stringResource(R.string.chat_messages_loading),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = HopesTextStyles.Caption,
                    )
                }

                uiState.isLoadError -> {
                    HopesRetryMessage(
                        title = stringResource(R.string.chat_load_failed_title),
                        description = stringResource(R.string.chat_load_failed_description),
                        onRetryClick = { onEvent(ChatDetailScreenEvent.RetryClicked) },
                    )
                }

                else -> {
                    uiState.messages.forEachIndexed { index, message ->
                        if (message.isUser) {
                            if (message.attachments.isNotEmpty()) {
                                ChatMessageAttachments(
                                    attachments = message.attachments,
                                    onOpenAttachment = { attachment ->
                                        attachment.serverId?.let { attachmentId ->
                                            onEvent(
                                                ChatDetailScreenEvent.AttachmentOpenClicked(
                                                    attachmentId = attachmentId,
                                                    fileName = attachment.name,
                                                    mimeType = attachment.mimeType,
                                                ),
                                            )
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End),
                                )
                            }

                            ChatUserBubble(
                                text = message.content,
                                modifier = Modifier.align(Alignment.End),
                            )
                        } else {
                            ChatAnswerCard(
                                text = message.content,
                                sources = message.sources,
                                onCopyClick = { onCopyAnswer(message.content) },
                                onShareClick = { onShareAnswer(message.content) },
                                onCopyCode = onCopyCode,
                            )

                            if (index == lastAnswerIndex && !uiState.isSending) {
                                LatestAnswerExtras(
                                    message = message,
                                    uiState = uiState,
                                    onEvent = onEvent,
                                )
                            }
                        }
                    }

                    uiState.location?.let { location ->
                        val defaultBuilding = stringResource(R.string.school_map_current_location)

                        ChatLocationCard(
                            state = location,
                            onAllowClick = { onEvent(ChatDetailScreenEvent.LocationAllowClicked) },
                            onLaterClick = { onEvent(ChatDetailScreenEvent.LocationLaterClicked) },
                            onRetryClick = { onEvent(ChatDetailScreenEvent.LocationRetryClicked) },
                            onOpenSettingsClick = onOpenSettings,
                            onViewMapClick = {
                                when (location) {
                                    is ChatLocationUiState.NearBuilding -> {
                                        onViewSchoolMap(location.buildingName, location.accuracyMeters)
                                    }

                                    is ChatLocationUiState.LowAccuracy -> {
                                        onViewSchoolMap(defaultBuilding, location.accuracyMeters)
                                    }

                                    else -> {
                                        onViewSchoolMap(defaultBuilding, null)
                                    }
                                }
                            },
                        )
                    } ?: run {
                        TextButton(onClick = { onEvent(ChatDetailScreenEvent.LocationAllowClicked) }) {
                            Text(text = stringResource(R.string.chat_location_check_cta))
                        }
                        Text(
                            text = stringResource(R.string.chat_location_check_disclosure),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = HopesTextStyles.Caption,
                        )
                    }

                    if (uiState.pendingQuestion != null) {
                        ChatPendingStatus(modifier = Modifier.align(Alignment.End))
                    }

                    // 마지막 질문에 첨부가 있으면 생성 중·실패 안내를 첨부 분석 문구로 바꾼다(피그마 11, 12).
                    val lastQuestionAttachments =
                        uiState.messages
                            .lastOrNull()
                            ?.takeIf { it.isUser }
                            ?.attachments
                            .orEmpty()

                    if (uiState.isSending) {
                        if (lastQuestionAttachments.isEmpty()) {
                            ChatAnswerGenerating()
                        } else {
                            ChatAnswerGenerating(
                                text = stringResource(R.string.chat_attach_analyzing),
                                detail =
                                    stringResource(
                                        R.string.chat_attach_upload_summary,
                                        chatAttachmentSummary(lastQuestionAttachments),
                                    ),
                            )
                        }
                    }

                    if (uiState.failedQuestion != null && lastQuestionAttachments.isNotEmpty() &&
                        uiState.failureReason == ChatAnswerFailureReason.Error
                    ) {
                        HopesRetryMessage(
                            title = stringResource(R.string.chat_attach_failed_title),
                            description = stringResource(R.string.chat_attach_failed_description),
                            onRetryClick = { onEvent(ChatDetailScreenEvent.ResendClicked) },
                        )
                    } else if (uiState.failedQuestion != null) {
                        val isStopped = uiState.failureReason == ChatAnswerFailureReason.Stopped

                        HopesRetryMessage(
                            title =
                                stringResource(
                                    if (isStopped) R.string.chat_stopped_title else R.string.chat_answer_failed_title,
                                ),
                            description =
                                stringResource(
                                    if (isStopped) {
                                        R.string.chat_stopped_description
                                    } else {
                                        R.string.chat_answer_failed_description
                                    },
                                ),
                            onRetryClick = { onEvent(ChatDetailScreenEvent.ResendClicked) },
                        )
                    }
                }
            }
        }
    }

    if (isNewChatDialogVisible) {
        HopesAlertDialog(
            title = stringResource(R.string.chat_new_chat_confirm_title),
            message = stringResource(R.string.chat_new_chat_confirm_message),
            dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.chat_new_chat),
            onDismiss = { isNewChatDialogVisible = false },
            onConfirm = {
                isNewChatDialogVisible = false
                onNewChatConfirm()
            },
        )
    }
}

/** 마지막 답변 아래의 좋아요·더 물어보기 칩과 "추가로 많이 묻는 질문" 카드다(피그마 08). */
@Composable
private fun LatestAnswerExtras(
    message: ChatMessageUiModel,
    uiState: ChatDetailUiState,
    onEvent: (ChatDetailScreenEvent) -> Unit,
) {
    val askMorePrompt = stringResource(R.string.chat_ask_more_prompt)

    ChatAnswerFeedbackRow(
        isLiked = message.id != null && message.id in uiState.likedMessageIds,
        onLikeClick = { message.id?.let { onEvent(ChatDetailScreenEvent.LikeClicked(it)) } },
        onAskMoreClick = { onEvent(ChatDetailScreenEvent.FollowUpQuestionClicked(askMorePrompt)) },
    )

    if (uiState.followUpQuestions.isNotEmpty()) {
        ChatFollowUpQuestionsCard(
            questions = uiState.followUpQuestions,
            onQuestionClick = { onEvent(ChatDetailScreenEvent.FollowUpQuestionClicked(it)) },
        )
    }
}

private val previewAnswer =
    """
    # Frontend 시작 순서
    처음에는 화면을 직접 만들어 보는 것부터 시작하는 걸 추천해요.
    1. HTML·CSS로 간단한 페이지 만들기
    2. JavaScript 기초 문법 익히기
    3. React로 작은 프로젝트 완성하기
    ```html
    <button class="primary">질문하기</button>
    ```
    > 막히면 선배에게 바로 물어보는 게 제일 빨라요.

    [학교 전공 소개 페이지 보기](https://example.com)
    """.trimIndent()

@Preview(showBackground = true, name = "08 채팅 상세")
@Composable
private fun ChatDetailScreenPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "전공 공부",
                    isLoading = false,
                    messages =
                        listOf(
                            ChatMessageUiModel(id = 1, content = "프론트엔드는 뭐부터 공부하면 좋아?", isUser = true),
                            ChatMessageUiModel(id = 2, content = previewAnswer, isUser = false),
                        ),
                ),
            subtitle = "소프트웨어개발과 · Frontend",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "08 채팅 상세 · 추가 질문")
@Composable
private fun ChatDetailScreenFollowUpPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "전공 공부",
                    isLoading = false,
                    messages =
                        listOf(
                            ChatMessageUiModel(id = 1, content = "프론트엔드는 뭐부터 공부하면 좋아?", isUser = true),
                            ChatMessageUiModel(id = 2, content = "처음에는 화면을 직접 만들어 보세요.", isUser = false),
                        ),
                    followUpQuestions = listOf("포트폴리오는 언제부터 만들어?", "전공 동아리 들어가려면 뭐 준비해?"),
                ),
            subtitle = "소프트웨어개발과 · Frontend",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "08-2 답변 생성 중")
@Composable
private fun ChatDetailScreenGeneratingPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "전공 공부",
                    isLoading = false,
                    messages = listOf(ChatMessageUiModel(id = null, content = "프론트엔드는 뭐부터 공부하면 좋아?", isUser = true)),
                    isSending = true,
                ),
            subtitle = "소프트웨어개발과 · Frontend",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "08-5 오프라인")
@Composable
private fun ChatDetailScreenOfflinePreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "전공 공부",
                    isLoading = false,
                    messages = listOf(ChatMessageUiModel(id = null, content = "기숙사 외출은 어떻게 해?", isUser = true)),
                    pendingQuestion = "기숙사 외출은 어떻게 해?",
                    isOffline = true,
                ),
            subtitle = "소프트웨어개발과 · Frontend",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

private val previewAttachments =
    listOf(
        ChatAttachmentUiModel(uri = "content://image/1", kind = ChatAttachmentKind.Image, name = "사진1.jpg"),
        ChatAttachmentUiModel(uri = "content://image/2", kind = ChatAttachmentKind.Image, name = "사진2.jpg"),
        ChatAttachmentUiModel(
            uri = "content://pdf/1",
            kind = ChatAttachmentKind.Pdf,
            name = "생활수칙.pdf",
            pageCount = 12,
        ),
    )

@Composable
private fun DraftStatePreview(attachments: List<ChatAttachmentUiModel>) {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "기숙사 생활",
                    isLoading = false,
                    replyText = "이 자료 요약해줘",
                    draftAttachments = attachments,
                ),
            subtitle = "선배 답변 · 실제 경험 기반",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "10-2 첨부 업로드 중")
@Composable
private fun ChatDetailUploadingPreview() {
    DraftStatePreview(
        previewAttachments.map { it.copy(status = ChatAttachmentStatus.Uploading(progress = 0.3f)) },
    )
}

@Preview(showBackground = true, name = "10-3 일부 업로드 실패")
@Composable
private fun ChatDetailUploadFailedPreview() {
    DraftStatePreview(
        previewAttachments.mapIndexed { index, attachment ->
            if (index == 1) attachment.copy(status = ChatAttachmentStatus.UploadFailed) else attachment
        },
    )
}

@Preview(showBackground = true, name = "10-4 지원하지 않는 형식")
@Composable
private fun ChatDetailUnsupportedPreview() {
    DraftStatePreview(
        listOf(
            previewAttachments.first(),
            ChatAttachmentUiModel(
                uri = "content://file/1",
                kind = ChatAttachmentKind.Pdf,
                name = "발표자료.pptx",
                status = ChatAttachmentStatus.Unsupported,
            ),
        ),
    )
}

@Preview(showBackground = true, name = "10-5 첨부 개수·용량 초과")
@Composable
private fun ChatDetailOverLimitPreview() {
    DraftStatePreview(
        List(MAX_ATTACHMENT_COUNT + 1) { index ->
            ChatAttachmentUiModel(
                uri = "content://image/$index",
                kind = ChatAttachmentKind.Image,
                name = "사진$index.jpg",
            )
        }.limitAttachmentCount(),
    )
}

@Preview(showBackground = true, name = "10-6 열 수 없는 PDF")
@Composable
private fun ChatDetailUnreadablePreview() {
    DraftStatePreview(
        listOf(
            ChatAttachmentUiModel(
                uri = "content://pdf/2",
                kind = ChatAttachmentKind.Pdf,
                name = "성적표.pdf",
                status = ChatAttachmentStatus.Unreadable,
            ),
        ),
    )
}

@Preview(showBackground = true, name = "11-3 첨부 기반 답변 완료")
@Composable
private fun ChatDetailSourceAnswerPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "기숙사 생활",
                    isLoading = false,
                    messages =
                        listOf(
                            ChatMessageUiModel(
                                id = 1,
                                content = "이 자료에서 외출 규정만 정리해줘",
                                isUser = true,
                                attachments = previewAttachments.drop(1),
                            ),
                            ChatMessageUiModel(
                                id = 2,
                                content = "## 외출 규정 요약\n- 평일 외출은 사감 선생님 승인 후 가능해요.\n- 주말 외출은 금요일까지 신청해야 해요.",
                                isUser = false,
                                sources = listOf("생활수칙.pdf · 4~5쪽"),
                            ),
                        ),
                ),
            subtitle = "선배 답변 · 실제 경험 기반",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "10 첨부 미리보기")
@Composable
private fun ChatDetailScreenDraftAttachmentsPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "기숙사 생활",
                    isLoading = false,
                    replyText = "이 자료 요약해줘",
                    draftAttachments = previewAttachments,
                ),
            subtitle = "선배 답변 · 실제 경험 기반",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "11 첨부 메시지 · 분석 중")
@Composable
private fun ChatDetailScreenAnalyzingPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "기숙사 생활",
                    isLoading = false,
                    messages =
                        listOf(
                            ChatMessageUiModel(
                                id = null,
                                content = "이 자료 요약해줘",
                                isUser = true,
                                attachments = previewAttachments,
                            ),
                        ),
                    isSending = true,
                ),
            subtitle = "선배 답변 · 실제 경험 기반",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "12 자료 분석 실패")
@Composable
private fun ChatDetailScreenAttachmentFailedPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "기숙사 생활",
                    isLoading = false,
                    messages =
                        listOf(
                            ChatMessageUiModel(
                                id = null,
                                content = "이 자료 요약해줘",
                                isUser = true,
                                attachments = previewAttachments,
                            ),
                        ),
                    failedQuestion = "이 자료 요약해줘",
                ),
            subtitle = "선배 답변 · 실제 경험 기반",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Composable
private fun LocationStatePreview(location: ChatLocationUiState) {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "학교 생활",
                    isLoading = false,
                    messages = listOf(ChatMessageUiModel(id = 1, content = "지금 내 위치 알려줘", isUser = true)),
                    location = location,
                ),
            subtitle = "선배 답변 · 위치 안내",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}

@Preview(showBackground = true, name = "20 위치 권한 안내")
@Composable
private fun ChatDetailLocationPermissionPreview() {
    LocationStatePreview(ChatLocationUiState.PermissionRequired)
}

@Preview(showBackground = true, name = "20-3 위치 확인 중")
@Composable
private fun ChatDetailLocatingPreview() {
    LocationStatePreview(ChatLocationUiState.Locating(progress = 0.4f))
}

@Preview(showBackground = true, name = "21 위치 응답 카드")
@Composable
private fun ChatDetailLocationNearPreview() {
    LocationStatePreview(ChatLocationUiState.NearBuilding(buildingName = "본관", accuracyMeters = 15))
}

@Preview(showBackground = true, name = "21-2 학교 밖")
@Composable
private fun ChatDetailLocationOutsidePreview() {
    LocationStatePreview(ChatLocationUiState.OutsideSchool(distanceKm = "2.3"))
}

@Preview(showBackground = true, name = "21-3 정확도 낮음")
@Composable
private fun ChatDetailLocationLowAccuracyPreview() {
    LocationStatePreview(ChatLocationUiState.LowAccuracy(accuracyMeters = 120))
}

@Preview(showBackground = true, name = "23 위치 확인 실패")
@Composable
private fun ChatDetailLocationFailedPreview() {
    LocationStatePreview(ChatLocationUiState.Failed)
}

@Preview(showBackground = true, name = "08-3 답변 생성 실패")
@Composable
private fun ChatDetailScreenFailedPreview() {
    HopesTheme {
        ChatDetailScreen(
            uiState =
                ChatDetailUiState(
                    title = "전공 공부",
                    isLoading = false,
                    messages = listOf(ChatMessageUiModel(id = null, content = "프론트엔드는 뭐부터 공부하면 좋아?", isUser = true)),
                    failedQuestion = "프론트엔드는 뭐부터 공부하면 좋아?",
                ),
            subtitle = "소프트웨어개발과 · Frontend",
            onEvent = {},
            onCopyAnswer = {},
            onShareAnswer = {},
            onCopyCode = {},
        )
    }
}
