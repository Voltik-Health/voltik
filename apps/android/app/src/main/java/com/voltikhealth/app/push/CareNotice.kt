package com.voltikhealth.app.push

import com.voltikhealth.app.domain.tr

/**
 * The notification of a message or of an appointment that changed (DVT-89). It never has a
 * name nor what was written: the push brings only ids, and the person reads the rest in the app.
 */
data class CareNotice(val id: String, val title: String, val body: String) {
    companion object {
        /** Followed by the id of the conversation: tapping opens it. */
        const val CHAT = "chat:"
        /** Followed by the id of the appointment: tapping opens "Médico". */
        const val VISIT = "visit:"

        /** Before either, when it is for the person as a professional: those are on the web portal, and tapping opens the tab that says so. */
        const val PRO = "pro:"

        fun isOne(id: String) = id.removePrefix(PRO).let { it.startsWith(CHAT) || it.startsWith(VISIT) }

        /** Null for the pushes of the alerts. */
        fun of(data: Map<String, String>): CareNotice? {
            val notice = patients(data) ?: return null
            if (data["recipient_role"] != "professional") return notice
            return notice.copy(id = PRO + notice.id, body = tr("Veja no portal web da Voltik.", "See it on the Voltik web portal."))
        }

        private fun patients(data: Map<String, String>): CareNotice? = when (data["type"]) {
            "chat_message" -> data["conversation_id"]?.let { CareNotice(CHAT + it, tr("Nova mensagem", "New message"), tr("Abra a Voltik para a ler.", "Open Voltik to read it.")) }
            "teleconsultation_changed" -> data["teleconsultation_id"]?.let {
                val title = if (data["event"] == "cancelled") tr("Consulta desmarcada", "Appointment cancelled") else tr("Consulta marcada", "Appointment booked")
                CareNotice(VISIT + it, title, tr("Veja na Voltik.", "See it in Voltik."))
            }
            else -> null
        }
    }
}

/** The conversation in front of the person. What arrives in it shows there at once, so it needs no notification. */
object OpenConversation {
    @Volatile private var id: String? = null

    fun opened(conversation: String) { id = conversation }

    /** Only if it is still that one: the next conversation may have opened first. */
    fun closed(conversation: String) { if (id == conversation) id = null }

    fun shows(notice: CareNotice): Boolean = id?.let { notice.id == CareNotice.CHAT + it } == true
}
