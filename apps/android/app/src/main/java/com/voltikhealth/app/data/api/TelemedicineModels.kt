package com.voltikhealth.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Messages and teleconsultations (DVT-89).

@Serializable
data class AttachedReportDto(val id: String, @SerialName("start_date") val startDate: String, @SerialName("end_date") val endDate: String)

@Serializable
data class MessageDto(
    val id: String,
    @SerialName("sender_role") val senderRole: String,
    val body: String,
    @SerialName("attachment_type") val attachmentType: String = "none",
    /** Null without an attachment, and when the report was deleted. */
    @SerialName("attached_report") val attachedReport: AttachedReportDto? = null,
    @SerialName("sent_at") val sentAt: String,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
data class MessagePageDto(
    val items: List<MessageDto>,
    @SerialName("has_more") val hasMore: Boolean = false,
    /** The other side read the caller's messages sent until this instant. */
    @SerialName("read_up_to") val readUpTo: String? = null,
)

@Serializable
data class MessageCreateDto(val body: String, @SerialName("attached_report_id") val attachedReportId: String? = null)

/** [id] is also the id of the follow-up. */
@Serializable
data class ConversationDto(
    val id: String,
    @SerialName("my_role") val myRole: String,
    @SerialName("professional_id") val professionalId: String,
    @SerialName("professional_full_name") val professionalName: String,
    @SerialName("professional_specialty_label") val specialty: String,
    val active: Boolean,
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("last_message") val lastMessage: MessageDto? = null,
)

@Serializable
data class ConversationListDto(val items: List<ConversationDto>)

@Serializable
data class TeleconsultationDto(
    val id: String,
    @SerialName("my_role") val myRole: String,
    @SerialName("professional_id") val professionalId: String,
    @SerialName("professional_full_name") val professionalName: String,
    @SerialName("professional_specialty_label") val specialty: String,
    @SerialName("scheduled_at") val scheduledAt: String,
    val status: String,
    /** Only while the video room is open. */
    @SerialName("join_url") val joinUrl: String? = null,
    @SerialName("clinical_notes") val clinicalNotes: String? = null,
)

@Serializable
data class TeleconsultationListDto(val items: List<TeleconsultationDto>)

@Serializable
data class SlotListDto(val items: List<String>)

@Serializable
data class TeleconsultationCreateDto(@SerialName("professional_id") val professionalId: String, @SerialName("scheduled_at") val scheduledAt: String)

@Serializable
data class ReportCreateDto(
    @SerialName("period_type") val periodType: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
)
