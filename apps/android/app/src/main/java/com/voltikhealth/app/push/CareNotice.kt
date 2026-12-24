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

        fun isOne(id: String) = id.startsWith(CHAT) || id.startsWith(VISIT)

        /** Null for the pushes of the alerts. */
        fun of(data: Map<String, String>): CareNotice? = when (data["type"]) {
            "chat_message" -> data["conversation_id"]?.let { CareNotice(CHAT + it, tr("Nova mensagem", "New message"), tr("Abra a Voltik para a ler.", "Open Voltik to read it.")) }
            "teleconsultation_changed" -> data["teleconsultation_id"]?.let {
                val title = if (data["event"] == "cancelled") tr("Consulta desmarcada", "Appointment cancelled") else tr("Consulta marcada", "Appointment booked")
                CareNotice(VISIT + it, title, tr("Veja na Voltik.", "See it in Voltik."))
            }
            else -> null
        }
    }
}
