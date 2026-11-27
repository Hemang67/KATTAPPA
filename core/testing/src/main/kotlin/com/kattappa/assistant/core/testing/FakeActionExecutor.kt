package com.kattappa.assistant.core.testing

import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction

/** Records every action and answers with [result] (Done unless a test says otherwise). */
class FakeActionExecutor(var result: (AssistantAction) -> ActionResult = { ActionResult.Done }) : ActionExecutor {
    val executed = mutableListOf<AssistantAction>()

    override suspend fun execute(action: AssistantAction): ActionResult {
        executed += action
        return result(action)
    }
}
