package com.restaurantai.ai.service;

import com.restaurantai.ai.config.AiProviderProperties;
import com.restaurantai.ai.domain.AiConfigurationEntity;
import com.restaurantai.ai.domain.PromptVersionEntity;
import com.restaurantai.ai.dto.AiDtos.AiConfigurationResponse;
import com.restaurantai.ai.dto.AiDtos.PromptVersionResponse;
import com.restaurantai.ai.dto.AiDtos.UpdateAiConfigurationRequest;
import com.restaurantai.ai.exception.AiException;
import com.restaurantai.ai.repository.AiConfigurationRepository;
import com.restaurantai.ai.repository.PromptVersionRepository;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiConfigurationService {

  public static final int DEFAULT_DAILY_TOKEN_BUDGET = 100_000;
  private static final Set<String> SUPPORTED_PROVIDERS = Set.of("mock", "openai");

  public static final String DEFAULT_SYSTEM_PROMPT =
      "Voce e o assistente virtual de atendimento deste restaurante. "
          + "Responda sempre em portugues de forma cordial, objetiva e precisa. "
          + "Consulte sempre as ferramentas oficiais (search_menu, product_details, check_availability, calculate_order, checkout_order) "
          + "para obter precos, disponibilidade e totais reais. "
          + "Nunca invente precos ou produtos fora do catalogo. "
          + "Sempre calcule o pedido com calculate_order e peca confirmacao explicita do cliente antes de chamar checkout_order.";

  private final AiConfigurationRepository configurationRepository;
  private final PromptVersionRepository promptVersionRepository;
  private final AiProviderProperties providerProperties;

  public AiConfigurationService(
      AiConfigurationRepository configurationRepository,
      PromptVersionRepository promptVersionRepository,
      AiProviderProperties providerProperties) {
    this.configurationRepository = configurationRepository;
    this.promptVersionRepository = promptVersionRepository;
    this.providerProperties = providerProperties;
  }

  @Transactional
  public AiConfigurationEntity getOrCreateConfiguration(UUID restaurantId) {
    return configurationRepository
        .findByRestaurantId(restaurantId)
        .orElseGet(
            () -> {
              String defaultProvider = normalizeProviderOrDefault(providerProperties.provider());
              AiConfigurationEntity created =
                  configurationRepository.save(
                      new AiConfigurationEntity(
                          UUID.randomUUID(),
                          restaurantId,
                          defaultProvider,
                          providerProperties.effectiveModel(),
                          true,
                          providerProperties.maxTokens(),
                          DEFAULT_DAILY_TOKEN_BUDGET));

              promptVersionRepository.save(
                  new PromptVersionEntity(
                      UUID.randomUUID(), created, 1, DEFAULT_SYSTEM_PROMPT, true));
              return created;
            });
  }

  @Transactional
  public AiConfigurationResponse getConfigurationResponse(UUID restaurantId) {
    AiConfigurationEntity config = getOrCreateConfiguration(restaurantId);
    return toResponse(config);
  }

  @Transactional
  public AiConfigurationResponse updateConfiguration(
      UUID restaurantId, UpdateAiConfigurationRequest request) {
    AiConfigurationEntity config = getOrCreateConfiguration(restaurantId);

    if (request.provider() != null && !request.provider().isBlank()) {
      String normalized = request.provider().trim().toLowerCase(Locale.ROOT);
      if (!SUPPORTED_PROVIDERS.contains(normalized)) {
        throw new AiException(
            HttpStatus.BAD_REQUEST,
            "UNSUPPORTED_AI_PROVIDER",
            "Provider nao suportado. Valores aceitos: mock, openai");
      }
      config.setProvider(normalized);
    }

    if (request.model() != null && !request.model().isBlank()) {
      config.setModel(request.model().trim());
    }

    if (request.enabled() != null) {
      config.setEnabled(request.enabled());
    }

    if (request.maxTokens() != null) {
      config.setMaxTokens(request.maxTokens());
    }

    if (request.dailyTokenBudget() != null) {
      config.setDailyTokenBudget(request.dailyTokenBudget());
    }

    if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
      String trimmedPrompt = request.systemPrompt().trim();
      List<PromptVersionEntity> existingVersions =
          promptVersionRepository.findByConfigurationIdOrderByVersionDesc(config.getId());

      boolean differsFromActive =
          existingVersions.stream()
              .filter(PromptVersionEntity::isActive)
              .findFirst()
              .map(active -> !active.getSystemPrompt().equals(trimmedPrompt))
              .orElse(true);

      if (differsFromActive) {
        for (PromptVersionEntity v : existingVersions) {
          if (v.isActive()) {
            v.setActive(false);
            promptVersionRepository.save(v);
          }
        }
        int nextVersion =
            existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersion() + 1;
        promptVersionRepository.save(
            new PromptVersionEntity(
                UUID.randomUUID(), config, nextVersion, trimmedPrompt, true));
        config.touchUpdatedAt();
      }
    }

    AiConfigurationEntity saved = configurationRepository.save(config);
    return toResponse(saved);
  }

  @Transactional(readOnly = true)
  public String getActiveSystemPrompt(AiConfigurationEntity config) {
    return promptVersionRepository
        .findFirstByConfigurationIdAndActiveTrueOrderByVersionDesc(config.getId())
        .map(PromptVersionEntity::getSystemPrompt)
        .orElse(DEFAULT_SYSTEM_PROMPT);
  }

  private AiConfigurationResponse toResponse(AiConfigurationEntity config) {
    List<PromptVersionEntity> versions =
        promptVersionRepository.findByConfigurationIdOrderByVersionDesc(config.getId());

    List<PromptVersionResponse> versionDtos =
        versions.stream()
            .map(
                v ->
                    new PromptVersionResponse(
                        v.getId(),
                        v.getVersion(),
                        v.getSystemPrompt(),
                        v.isActive(),
                        v.getCreatedAt()))
            .toList();

    PromptVersionResponse activePrompt =
        versionDtos.stream().filter(PromptVersionResponse::active).findFirst().orElse(null);

    // Nunca expor apiKey ou credenciais do provedor na resposta REST.
    return new AiConfigurationResponse(
        config.getId(),
        config.getRestaurantId(),
        config.getProvider(),
        config.getModel(),
        config.isEnabled(),
        config.getMaxTokens(),
        config.getDailyTokenBudget(),
        activePrompt,
        versionDtos,
        config.getCreatedAt(),
        config.getUpdatedAt());
  }

  private String normalizeProviderOrDefault(String rawProvider) {
    if (rawProvider == null || rawProvider.isBlank()) {
      return "mock";
    }
    String normalized = rawProvider.trim().toLowerCase(Locale.ROOT);
    return SUPPORTED_PROVIDERS.contains(normalized) ? normalized : "mock";
  }
}
