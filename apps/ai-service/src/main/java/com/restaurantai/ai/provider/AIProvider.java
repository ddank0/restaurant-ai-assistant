package com.restaurantai.ai.provider;

import com.restaurantai.ai.provider.AiProviderModels.AiProviderRequest;
import com.restaurantai.ai.provider.AiProviderModels.AiProviderResponse;

public interface AIProvider {

  String providerName();

  AiProviderResponse generate(AiProviderRequest request);
}
