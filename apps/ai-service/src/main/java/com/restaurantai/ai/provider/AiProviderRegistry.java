package com.restaurantai.ai.provider;

import com.restaurantai.ai.config.AiProviderProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class AiProviderRegistry {

  private final Map<String, AIProvider> providersByName = new LinkedHashMap<>();
  private final AiProviderProperties properties;

  public AiProviderRegistry(List<AIProvider> providers, AiProviderProperties properties) {
    this.properties = properties;
    for (AIProvider provider : providers) {
      providersByName.put(provider.providerName().toLowerCase(Locale.ROOT), provider);
    }
  }

  public AIProvider resolveProvider(String configuredProviderName) {
    String target =
        configuredProviderName != null && !configuredProviderName.isBlank()
            ? configuredProviderName.trim().toLowerCase(Locale.ROOT)
            : properties.provider().trim().toLowerCase(Locale.ROOT);

    AIProvider provider = providersByName.get(target);
    if (provider != null) {
      return provider;
    }

    throw new AiProviderException(
        "UNSUPPORTED_AI_PROVIDER", "Unsupported AI provider: " + target, false);
  }
}
