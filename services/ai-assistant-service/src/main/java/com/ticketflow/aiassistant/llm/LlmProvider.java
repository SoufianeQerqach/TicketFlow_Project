package com.ticketflow.aiassistant.llm;

import java.util.List;

/**
 * Pluggable LLM provider contract (§1, §2.2).
 * Allows switching cloud LLM providers without coupling domain or orchestration logic.
 */
public interface LlmProvider {

    String providerName();

    String synthesize(String userMessage, String toolName, Object toolData, List<String> recentHistory);
}
