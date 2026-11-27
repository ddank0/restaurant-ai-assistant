package com.restaurantai.conversation.channel;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.conversation.exception.ConversationException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ChannelAdapterRegistry {

  private final Map<ChannelType, ChannelAdapter> adapters;

  public ChannelAdapterRegistry(List<ChannelAdapter> adapterBeans) {
    Map<ChannelType, ChannelAdapter> map = new EnumMap<>(ChannelType.class);
    for (ChannelAdapter adapter : adapterBeans) {
      map.put(adapter.channel(), adapter);
    }
    this.adapters = Map.copyOf(map);
  }

  public ChannelAdapter getAdapter(ChannelType channel) {
    ChannelAdapter adapter = adapters.get(channel);
    if (adapter == null) {
      throw new ConversationException(
          HttpStatus.BAD_REQUEST,
          "CHANNEL_NOT_SUPPORTED",
          "Channel is not supported: " + channel);
    }
    return adapter;
  }
}
