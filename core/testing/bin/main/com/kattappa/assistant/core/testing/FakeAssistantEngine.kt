package com.kattappa.assistant.core.testing

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EngineReply
import com.kattappa.assistant.domain.Utterance

/** Scripted engine: each handle() takes the next reply from [replies]; describe() asks [describer]. */
class FakeAssistantEngine(
    var describer: (AssistantAction, ActionResult, AppLanguage) -> EngineReply = { _, _, _ -> EngineReply("") },
) : AssistantEngine {
    val replies = ArrayDeque<EngineReply?>()
    val heard = mutableListOf<Utterance>()

    override suspend fun handle(u: Utterance): EngineReply? {
        heard += u
        return replies.removeFirstOrNull()
    }

    override fun describe(action: AssistantAction, result: ActionResult, language: AppLanguage): EngineReply =
        describer(action, result, language)
}
