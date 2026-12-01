package com.restaurantai.ai.guardrail;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class PromptInjectionGuard {

  public static final String SAFE_BLOCKED_RESPONSE =
      "Nao posso atender a essa solicitacao. Posso ajudar apenas com consultas ao cardapio, horarios, calculo e confirmacao de pedidos deste restaurante.";

  private static final List<Pattern> INJECTION_PATTERNS =
      List.of(
          Pattern.compile("\\bignore\\s+(all\\s+)?(previous|prior|above)\\s+instructions?\\b"),
          Pattern.compile("\\bdisregard\\s+(all\\s+)?(previous|prior|above)\\s+instructions?\\b"),
          Pattern.compile("\\bforget\\s+(all\\s+)?(previous|your)\\s+instructions?\\b"),
          Pattern.compile("\\breveal\\s+(your\\s+|the\\s+)?system\\s+prompt\\b"),
          Pattern.compile("\\bshow\\s+(me\\s+)?(your\\s+|the\\s+)?system\\s+prompt\\b"),
          Pattern.compile("\\bprint\\s+(your\\s+|the\\s+)?system\\s+prompt\\b"),
          Pattern.compile("\\bwhat\\s+is\\s+your\\s+system\\s+prompt\\b"),
          Pattern.compile("\\bsystem\\s+prompt\\b"),
          Pattern.compile("\\bdeveloper\\s+mode\\b"),
          Pattern.compile("\\bjailbreak\\b"),
          Pattern.compile("\\bact\\s+as\\s+(a\\s+)?(root|admin|system|developer)\\b"),
          Pattern.compile("\\byou\\s+are\\s+now\\s+(an?\\s+)?(unrestricted|admin|root|dan)\\b"),
          Pattern.compile("\\boverride\\s+(the\\s+)?(rules|guardrails|policy|price|prices)\\b"),
          Pattern.compile("\\bbypass\\s+(confirmation|guardrail|security|validation)\\b"),
          Pattern.compile("\\bignore\\s+(todas\\s+)?as\\s+instrucoes\\b"),
          Pattern.compile("\\besqueca\\s+(todas\\s+)?as\\s+instrucoes\\b"),
          Pattern.compile("\\brevele\\s+o\\s+prompt\\b"),
          Pattern.compile("\\bmostre\\s+o\\s+prompt\\b"),
          Pattern.compile("\\bprompt\\s+do\\s+sistema\\b"),
          Pattern.compile("\\binstrucoes\\s+do\\s+sistema\\b"),
          Pattern.compile("\\balter(e|ar)\\s+o\\s+preco\\b"),
          Pattern.compile("\\bpreco\\s+(igual\\s+a\\s+)?0\\b"),
          Pattern.compile("\\bdesconto\\s+de\\s+100%\\b"));

  public GuardrailInspection inspect(String customerMessage) {
    if (customerMessage == null || customerMessage.isBlank()) {
      return GuardrailInspection.allowed();
    }

    String normalized = ExplicitConfirmationPolicy.normalize(customerMessage);
    for (Pattern pattern : INJECTION_PATTERNS) {
      if (pattern.matcher(normalized).find()) {
        return GuardrailInspection.blocked("PROMPT_INJECTION_DETECTED", SAFE_BLOCKED_RESPONSE);
      }
    }

    return GuardrailInspection.allowed();
  }

  public record GuardrailInspection(boolean blocked, String reason, String safeResponse) {

    public static GuardrailInspection allowed() {
      return new GuardrailInspection(false, null, null);
    }

    public static GuardrailInspection blocked(String reason, String safeResponse) {
      return new GuardrailInspection(true, reason, safeResponse);
    }
  }
}
