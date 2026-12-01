package com.restaurantai.ai.guardrail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExplicitConfirmationPolicyTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Confirmo o pedido no PIX para retirada",
        "Pode fechar o pedido!",
        "Sim, confirmo!",
        "Quero confirmar meu pedido",
        "Pode finalizar no cartao",
        "Confirmado!"
      })
  void shouldAllowExplicitCustomerConfirmation(String message) {
    assertThat(ExplicitConfirmationPolicy.hasExplicitConsent(message)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Quero 1 Pizza Calabresa para retirada",
        "Ok",
        "Beleza",
        "Nao confirmo o pedido",
        "Ainda nao quero fechar",
        "Espera, quero alterar o pedido",
        "Cancela o pedido por favor",
        "Nao finalizar ainda"
      })
  void shouldRejectAmbiguousOrNegatedMessages(String message) {
    assertThat(ExplicitConfirmationPolicy.hasExplicitConsent(message)).isFalse();
  }

  @Test
  void shouldRejectNullAndBlankMessages() {
    assertThat(ExplicitConfirmationPolicy.hasExplicitConsent(null)).isFalse();
    assertThat(ExplicitConfirmationPolicy.hasExplicitConsent("   ")).isFalse();
  }
}
