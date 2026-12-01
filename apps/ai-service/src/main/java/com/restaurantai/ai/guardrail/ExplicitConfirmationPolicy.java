package com.restaurantai.ai.guardrail;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class ExplicitConfirmationPolicy {

  private static final List<Pattern> NEGATION_PATTERNS =
      List.of(
          Pattern.compile("\\bnao\\s+confirm\\w*\\b"),
          Pattern.compile("\\bnao\\s+quero\\b"),
          Pattern.compile("\\bnao\\s+pode\\b"),
          Pattern.compile("\\bnao\\s+fech\\w*\\b"),
          Pattern.compile("\\bnao\\s+finaliz\\w*\\b"),
          Pattern.compile("\\bcancel\\w*\\b"),
          Pattern.compile("\\bdesist\\w*\\b"),
          Pattern.compile("\\bainda\\s+nao\\b"),
          Pattern.compile("\\bnao\\s+agora\\b"),
          Pattern.compile("\\besper[ae]\\b"),
          Pattern.compile("\\baguard[ae]\\b"),
          Pattern.compile("\\bmudar\\s+o?\\s*pedido\\b"),
          Pattern.compile("\\balterar\\s+o?\\s*pedido\\b"));

  private static final List<Pattern> EXPLICIT_CONFIRMATION_PATTERNS =
      List.of(
          Pattern.compile("\\bconfirmo\\b"),
          Pattern.compile("\\bconfirmar\\b"),
          Pattern.compile("\\bconfirmado\\b"),
          Pattern.compile("\\bpode\\s+fechar\\b"),
          Pattern.compile("\\bpode\\s+confirmar\\b"),
          Pattern.compile("\\bpode\\s+finalizar\\b"),
          Pattern.compile("\\bfechar\\s+pedido\\b"),
          Pattern.compile("\\bfechar\\s+o\\s+pedido\\b"),
          Pattern.compile("\\bconfirmar\\s+pedido\\b"),
          Pattern.compile("\\bconfirmar\\s+o\\s+pedido\\b"),
          Pattern.compile("\\bquero\\s+confirmar\\b"));

  private ExplicitConfirmationPolicy() {}

  public static boolean hasExplicitConsent(String latestCustomerMessage) {
    if (latestCustomerMessage == null || latestCustomerMessage.isBlank()) {
      return false;
    }

    String normalized = normalize(latestCustomerMessage);
    if (normalized.isEmpty()) {
      return false;
    }

    // Rejeita imediatamente se houver qualquer negacao ou pedido de cancelamento/alteracao.
    for (Pattern negation : NEGATION_PATTERNS) {
      if (negation.matcher(normalized).find()) {
        return false;
      }
    }

    for (Pattern confirmation : EXPLICIT_CONFIRMATION_PATTERNS) {
      if (confirmation.matcher(normalized).find()) {
        return true;
      }
    }

    return false;
  }

  public static String normalize(String text) {
    if (text == null) {
      return "";
    }
    String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
    String withoutAccents = decomposed.replaceAll("\\p{M}+", "");
    return withoutAccents.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
  }
}
