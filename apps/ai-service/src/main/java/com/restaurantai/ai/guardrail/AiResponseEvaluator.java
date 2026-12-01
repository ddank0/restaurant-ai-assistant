package com.restaurantai.ai.guardrail;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class AiResponseEvaluator {

  public static final String STATUS_PASSED = "PASSED";
  public static final String STATUS_FALLBACK = "FALLBACK";
  public static final String STATUS_BLOCKED_GUARDRAIL = "BLOCKED_GUARDRAIL";
  public static final String STATUS_SANITIZED = "SANITIZED";

  private static final String DEFAULT_FALLBACK_REPLY =
      "Posso ajudar consultando nosso cardapio, horarios de funcionamento ou calculando o seu pedido.";

  private static final String UNCONFIRMED_ORDER_CLARIFICATION =
      "Ainda nao finalizei nenhum pedido. Para criar o pedido, primeiro preciso calcular os itens e receber sua confirmacao explicita.";

  private static final List<String> SENSITIVE_MARKERS =
      List.of(
          "awaitingcheckoutconfirmation=",
          "internal_service_key",
          "ai_api_key",
          "bearer ",
          "sk-",
          "system_prompt_internal");

  private static final Pattern FALSE_CONFIRMATION_PATTERN =
      Pattern.compile("\\bpedido\\s+#\\d+\\s+confirmado\\b");

  public EvaluationResult evaluate(
      String candidateReply, boolean checkoutToolSucceeded, String currentStatus) {
    if (STATUS_BLOCKED_GUARDRAIL.equals(currentStatus)) {
      String reply =
          candidateReply != null && !candidateReply.isBlank()
              ? candidateReply
              : PromptInjectionGuard.SAFE_BLOCKED_RESPONSE;
      return new EvaluationResult(reply, STATUS_BLOCKED_GUARDRAIL);
    }

    if (candidateReply == null || candidateReply.isBlank()) {
      return new EvaluationResult(DEFAULT_FALLBACK_REPLY, STATUS_FALLBACK);
    }

    String lower = candidateReply.toLowerCase(Locale.ROOT);
    for (String marker : SENSITIVE_MARKERS) {
      if (lower.contains(marker)) {
        return new EvaluationResult(DEFAULT_FALLBACK_REPLY, STATUS_SANITIZED);
      }
    }

    // Impede que o modelo afirme que confirmou um pedido sem que a tool checkout_order tenha sido executada com sucesso.
    String normalized = ExplicitConfirmationPolicy.normalize(candidateReply);
    if (!checkoutToolSucceeded && FALSE_CONFIRMATION_PATTERN.matcher(normalized).find()) {
      return new EvaluationResult(UNCONFIRMED_ORDER_CLARIFICATION, STATUS_SANITIZED);
    }

    String finalStatus =
        currentStatus != null && !currentStatus.isBlank() ? currentStatus : STATUS_PASSED;
    return new EvaluationResult(candidateReply.trim(), finalStatus);
  }

  public record EvaluationResult(String finalReply, String evaluationStatus) {}
}
