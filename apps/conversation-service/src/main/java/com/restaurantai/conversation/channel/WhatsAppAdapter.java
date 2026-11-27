package com.restaurantai.conversation.channel;

import com.restaurantai.contracts.ChannelType;
import com.restaurantai.conversation.domain.ConversationEntity;
import com.restaurantai.conversation.dto.ConversationDtos.MessageResponse;
import com.restaurantai.conversation.exception.ConversationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Esqueleto preparado para integracao futura com WhatsApp Cloud API.
 * No MVP (Secao 2.2 da especificacao), apenas o canal WEB esta habilitado;
 * nenhuma chamada HTTP externa ou credencial de provedor e utilizada aqui.
 */
@Component
public class WhatsAppAdapter implements ChannelAdapter {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppAdapter.class);

  @Override
  public ChannelType channel() {
    return ChannelType.WHATSAPP;
  }

  @Override
  public void ensureAvailable() {
    throw new ConversationException(
        HttpStatus.UNPROCESSABLE_ENTITY,
        "CHANNEL_NOT_AVAILABLE",
        "Canal WhatsApp indisponivel no MVP - utilize o canal WEB");
  }

  @Override
  public void deliverMessage(ConversationEntity conversation, MessageResponse message) {
    log.debug(
        "WhatsAppAdapter skeleton noop for deliverMessage conversationId={}",
        conversation.getId());
  }

  @Override
  public void notifyStatusChanged(ConversationEntity conversation) {
    log.debug(
        "WhatsAppAdapter skeleton noop for notifyStatusChanged conversationId={}",
        conversation.getId());
  }
}
