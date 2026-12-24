package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.api.ConsentAcceptanceDto
import com.voltikhealth.app.data.api.IrisQuestionDto
import com.voltikhealth.app.data.api.IrisRatingDto
import com.voltikhealth.app.data.api.VoltikApi
import com.voltikhealth.app.data.api.apiCall
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.domain.tr

/** The consent that Iris needs (RGPD): without it the API answers 403 `consent_required` to everything here. */
private const val AI_CONSENT = "external_ai_processing"

/** The person has not let Iris read their records, or took it back. */
val Throwable.needsConsent: Boolean get() = this is AppError.Rejected && code == "consent_required"

/** The Iris assistant (DVT-84), answered by the server. */
class RemoteIrisRepository(private val api: VoltikApi) : IrisRepository {
    private val language get() = if (AppLanguage.english) "en" else "pt"

    override suspend fun greeting(): Result<String> = apiCall {
        if (api.consents().items.none { it.consentType == AI_CONSENT && it.revokedAt == null }) throw AppError.Rejected(403, "consent_required")
        tr("Olá. Posso resumir os seus registos e responder a perguntas sobre eles. O que quer saber?", "Hello. I can sum up your records and answer questions about them. What would you like to know?")
    }

    /** Null when there is no tip today, and without the consent. */
    override suspend fun insight(): Result<String?> = apiCall {
        val r = api.irisInsight(language)
        if (r.code() == 204) null else r.orThrow()?.text
    }.recoverCatching { if (it.needsConsent) null else throw it }

    override suspend fun ask(question: String): Result<IrisAnswer> =
        apiCall { api.askIris(IrisQuestionDto(question, language)).let { IrisAnswer(it.id, it.answer) } }

    override suspend fun rate(id: String, rating: IrisRating): Result<Unit> = apiCall { api.rateIris(id, IrisRatingDto(rating.code)).orThrow().let { } }

    override suspend fun setConsent(on: Boolean): Result<Unit> = apiCall {
        val r = if (on) api.acceptConsent(ConsentAcceptanceDto(AI_CONSENT, LegalDocuments.VERSION)) else api.revokeConsent(AI_CONSENT)
        r.orThrow().let { }
    }
}
