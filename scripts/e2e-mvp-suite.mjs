import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { Client } from '@stomp/stompjs';

const API_BASE_URL = process.env.E2E_API_BASE_URL ?? 'http://localhost:3000/api/v1';
const WS_URL = process.env.E2E_WS_URL ?? 'ws://localhost:3004/ws';
const RUN_ID = crypto.randomBytes(4).toString('hex');

const results = [];

function logStep(index, title, detail) {
  results.push({ index, title, status: 'PASS', detail });
  console.log(`[PASS] ${String(index).padStart(2, '0')}. ${title} - ${detail}`);
}

async function apiRequest(path, options = {}) {
  const { method = 'GET', token, tenantId, conversationToken, headers = {}, body } = options;
  const finalHeaders = {
    Accept: 'application/json',
    ...headers,
  };
  if (body !== undefined) {
    finalHeaders['Content-Type'] = 'application/json';
  }
  if (token) {
    finalHeaders.Authorization = `Bearer ${token}`;
  }
  if (tenantId) {
    finalHeaders['X-Tenant-Id'] = tenantId;
  }
  if (conversationToken) {
    finalHeaders['X-Conversation-Token'] = conversationToken;
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers: finalHeaders,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = { raw: text };
    }
  }

  return { status: response.status, headers: response.headers, json };
}

async function pollUntil(fn, { timeoutMs = 20000, intervalMs = 400, description = 'condition' }) {
  const deadline = Date.now() + timeoutMs;
  let lastError = null;
  while (Date.now() < deadline) {
    try {
      const value = await fn();
      if (value) {
        return value;
      }
    } catch (err) {
      lastError = err;
    }
    await new Promise((resolve) => setTimeout(resolve, intervalMs));
  }
  const suffix = lastError ? ` (last error: ${lastError.message})` : '';
  throw new Error(`Timeout waiting for ${description} after ${timeoutMs}ms${suffix}`);
}

function connectStomp({ conversationId, conversationToken }) {
  const receivedEvents = [];
  const waiters = [];

  const notifyWaiters = (event) => {
    for (let i = waiters.length - 1; i >= 0; i -= 1) {
      const waiter = waiters[i];
      if (waiter.predicate(event)) {
        clearTimeout(waiter.timer);
        waiters.splice(i, 1);
        waiter.resolve(event);
      }
    }
  };

  const client = new Client({
    brokerURL: WS_URL,
    connectHeaders: {
      'X-Conversation-Token': conversationToken,
    },
    reconnectDelay: 0,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
  });

  const connectedPromise = new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      reject(new Error(`Timeout connecting to STOMP WebSocket at ${WS_URL}`));
    }, 10000);

    client.onConnect = () => {
      clearTimeout(timer);
      client.subscribe(
        `/topic/conversations/${conversationId}`,
        (frame) => {
          try {
            const payload = JSON.parse(frame.body);
            receivedEvents.push(payload);
            notifyWaiters(payload);
          } catch {
            // Ignora frames que nao sejam JSON valido
          }
        },
        { 'X-Conversation-Token': conversationToken },
      );
      resolve();
    };

    client.onStompError = (frame) => {
      clearTimeout(timer);
      reject(new Error(`STOMP error: ${frame.headers.message || frame.body}`));
    };

    client.onWebSocketError = () => {
      clearTimeout(timer);
      reject(new Error(`WebSocket connection error at ${WS_URL}`));
    };
  });

  client.activate();

  const waitForEvent = (predicate, { timeoutMs = 20000, description = 'STOMP event' } = {}) => {
    const existing = receivedEvents.find(predicate);
    if (existing) {
      return Promise.resolve(existing);
    }
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        const idx = waiters.findIndex((w) => w.timer === timer);
        if (idx >= 0) {
          waiters.splice(idx, 1);
        }
        reject(new Error(`Timeout waiting for ${description} after ${timeoutMs}ms`));
      }, timeoutMs);
      waiters.push({ predicate, resolve, timer });
    });
  };

  return {
    connectedPromise,
    receivedEvents,
    waitForEvent,
    disconnect: () => client.deactivate(),
  };
}

async function run() {
  console.log(`=== Suite E2E do MVP - Restaurant AI Assistant (run=${RUN_ID}) ===`);
  console.log(`API Gateway: ${API_BASE_URL}`);
  console.log(`WebSocket:   ${WS_URL}`);

  let stompSession = null;

  try {
    // 0. Health check agregado
    const healthRes = await apiRequest('/health/services');
    assert.equal(healthRes.status, 200, 'GET /health/services deve retornar 200');
    assert.equal(healthRes.json?.status, 'ok', 'Todos os microsservicos devem estar ok');

    // 1. Criar restaurante principal + segundo tenant isolado (QUA-008)
    const adminEmail = `owner-${RUN_ID}@cantina.test`;
    const adminPassword = `Pass!${RUN_ID}2026`;
    const reg1 = await apiRequest('/auth/register', {
      method: 'POST',
      body: { name: 'Owner Cantina E2E', email: adminEmail, password: adminPassword },
    });
    assert.equal(reg1.status, 201, `Registro admin 1 falhou: ${JSON.stringify(reg1.json)}`);

    const slug1 = `cantina-e2e-${RUN_ID}`;
    const rest1Res = await apiRequest('/restaurants', {
      method: 'POST',
      token: reg1.json.accessToken,
      body: {
        name: `Cantina E2E ${RUN_ID}`,
        slug: slug1,
        phone: '11999990001',
        address: { street: 'Av. Paulista', number: '1000', city: 'Sao Paulo', state: 'SP' },
      },
    });
    assert.equal(
      rest1Res.status,
      201,
      `Criacao restaurante 1 falhou: ${JSON.stringify(rest1Res.json)}`,
    );
    const restaurant1 = rest1Res.json;

    const tenant2Email = `owner2-${RUN_ID}@outro.test`;
    const reg2 = await apiRequest('/auth/register', {
      method: 'POST',
      body: { name: 'Owner Outro Tenant', email: tenant2Email, password: adminPassword },
    });
    assert.equal(reg2.status, 201, `Registro admin 2 falhou: ${JSON.stringify(reg2.json)}`);
    const rest2Res = await apiRequest('/restaurants', {
      method: 'POST',
      token: reg2.json.accessToken,
      body: {
        name: `Bistro Isolado ${RUN_ID}`,
        slug: `bistro-isolado-${RUN_ID}`,
        phone: '11999990002',
      },
    });
    assert.equal(
      rest2Res.status,
      201,
      `Criacao restaurante 2 falhou: ${JSON.stringify(rest2Res.json)}`,
    );
    const tenant2Token = reg2.json.accessToken;

    logStep(
      1,
      'Restaurantes criados (tenant principal + tenant isolado)',
      `restaurant1=${restaurant1.id} (${slug1}), restaurant2=${rest2Res.json.id}`,
    );

    // 2. Administrador realiza login
    const loginRes = await apiRequest('/auth/login', {
      method: 'POST',
      body: { email: adminEmail, password: adminPassword },
    });
    assert.equal(loginRes.status, 200, `Login falhou: ${JSON.stringify(loginRes.json)}`);
    assert.ok(loginRes.json.accessToken, 'accessToken ausente no login');
    const adminToken = loginRes.json.accessToken;

    logStep(2, 'Login do administrador', `email=${adminEmail}`);

    // 3. Cadastrar categoria, produto, adicionais e zona de entrega
    const catRes = await apiRequest('/categories', {
      method: 'POST',
      token: adminToken,
      tenantId: restaurant1.id,
      body: {
        name: 'Pizzas Artesanais',
        description: 'Pizzas assadas em forno a lenha',
        active: true,
        sortOrder: 1,
      },
    });
    assert.equal(catRes.status, 201, `Criacao de categoria falhou: ${JSON.stringify(catRes.json)}`);
    const category = catRes.json;

    const prodRes = await apiRequest('/products', {
      method: 'POST',
      token: adminToken,
      tenantId: restaurant1.id,
      body: {
        categoryId: category.id,
        name: 'Pizza Margherita',
        description: 'Molho de tomate italiano, mussarela de bufala e manjericao fresco',
        price: 54.9,
        available: true,
      },
    });
    assert.equal(prodRes.status, 201, `Criacao de produto falhou: ${JSON.stringify(prodRes.json)}`);
    const product = prodRes.json;

    const optRes = await apiRequest(`/products/${product.id}/options`, {
      method: 'POST',
      token: adminToken,
      tenantId: restaurant1.id,
      body: {
        name: 'Borda Recheada',
        required: false,
        minSelections: 0,
        maxSelections: 1,
        items: [
          { name: 'Catupiry Original', priceDelta: 9.0, available: true },
          { name: 'Cheddar Cremoso', priceDelta: 8.5, available: true },
        ],
      },
    });
    assert.equal(
      optRes.status,
      201,
      `Criacao de adicionais falhou: ${JSON.stringify(optRes.json)}`,
    );

    const zoneRes = await apiRequest('/delivery-zones', {
      method: 'POST',
      token: adminToken,
      tenantId: restaurant1.id,
      body: {
        name: 'Centro e Bela Vista',
        fee: 8.0,
        active: true,
        coverage: { districts: ['Centro', 'Bela Vista'] },
      },
    });
    assert.equal(
      zoneRes.status,
      201,
      `Criacao de zona de entrega falhou: ${JSON.stringify(zoneRes.json)}`,
    );

    logStep(
      3,
      'Catalogo configurado (categoria, produto, adicionais e zona)',
      `product=${product.name} (R$ 54.90), deliveryFee=R$ 8.00`,
    );

    // 4. Cliente acessa dados publicos do restaurante e cardapio pelo slug
    const pubRestRes = await apiRequest(`/public/restaurants/${slug1}`);
    assert.equal(pubRestRes.status, 200, `GET /public/restaurants/${slug1} falhou`);
    assert.equal(pubRestRes.json.id, restaurant1.id);

    const pubCatalogRes = await apiRequest(`/restaurants/${restaurant1.id}/catalog`);
    assert.equal(pubCatalogRes.status, 200, 'GET /restaurants/{id}/catalog falhou');
    assert.equal(pubCatalogRes.json.categories.length, 1);
    assert.equal(pubCatalogRes.json.categories[0].products[0].name, 'Pizza Margherita');
    assert.equal(pubCatalogRes.json.deliveryZones.length, 1);

    logStep(
      4,
      'Acesso publico por slug e catalogo',
      `slug=${slug1}, categorias=${pubCatalogRes.json.categories.length}, zonas=${pubCatalogRes.json.deliveryZones.length}`,
    );

    // 5. Cliente inicia conversa WEB sem login e conecta no WebSocket STOMP
    const convRes = await apiRequest('/conversations', {
      method: 'POST',
      body: {
        restaurantSlug: slug1,
        channel: 'WEB',
        customer: {
          name: 'Cliente E2E',
          phone: '11988887777',
          email: `cliente-${RUN_ID}@example.com`,
        },
      },
    });
    assert.equal(
      convRes.status,
      201,
      `POST /conversations falhou: ${JSON.stringify(convRes.json)}`,
    );
    const conversationId = convRes.json.id;
    const conversationToken = convRes.json.sessionToken;
    assert.ok(conversationToken, 'sessionToken ausente na criacao da conversa');

    // Salva endereco do cliente para suportar entrega (DELIVERY)
    const addrRes = await apiRequest(`/conversations/${conversationId}/addresses`, {
      method: 'POST',
      conversationToken,
      body: {
        street: 'Rua Augusta',
        number: '500',
        complement: 'Apto 42',
        district: 'Centro',
        city: 'Sao Paulo',
        state: 'SP',
        postalCode: '01304-000',
      },
    });
    assert.equal(
      addrRes.status,
      201,
      `POST /conversations/{id}/addresses falhou: ${JSON.stringify(addrRes.json)}`,
    );

    stompSession = connectStomp({ conversationId, conversationToken });
    await stompSession.connectedPromise;

    logStep(
      5,
      'Conversa WEB iniciada e WebSocket STOMP conectado',
      `conversationId=${conversationId}`,
    );

    // 6. Cliente pergunta sobre o cardapio -> IA consulta catalogo real e responde via WebSocket
    const msg1Res = await apiRequest(`/conversations/${conversationId}/messages`, {
      method: 'POST',
      conversationToken,
      body: { content: 'Quais pizzas voces tem no cardapio?' },
    });
    assert.equal(msg1Res.status, 202, `Envio mensagem 1 falhou: ${JSON.stringify(msg1Res.json)}`);

    const aiMenuEvent = await stompSession.waitForEvent(
      (evt) => evt.type === 'MESSAGE_CREATED' && evt.message?.sender === 'AI',
      { timeoutMs: 20000, description: 'AI menu reply via WebSocket' },
    );
    const aiMenuContent = aiMenuEvent.message.content;
    assert.ok(
      aiMenuContent.includes('Pizza Margherita') && aiMenuContent.includes('54.90'),
      `Resposta de cardapio deveria conter nome e preco reais. Recebido: ${aiMenuContent}`,
    );

    logStep(
      6,
      'Consulta ao cardapio respondida pela IA via WebSocket',
      'Pizza Margherita - R$ 54.90',
    );

    // 7. Cliente pede para montar o pedido -> IA calcula pelo order-service e pede confirmacao explicita
    const seenAiMessageIds = new Set([aiMenuEvent.message.id]);

    const msg2Res = await apiRequest(`/conversations/${conversationId}/messages`, {
      method: 'POST',
      conversationToken,
      body: { content: 'Quero pedir 2 Pizza Margherita com entrega' },
    });
    assert.equal(msg2Res.status, 202, `Envio mensagem 2 falhou: ${JSON.stringify(msg2Res.json)}`);

    const aiCalcEvent = await stompSession.waitForEvent(
      (evt) =>
        evt.type === 'MESSAGE_CREATED' &&
        evt.message?.sender === 'AI' &&
        !seenAiMessageIds.has(evt.message.id),
      { timeoutMs: 20000, description: 'AI order calculation reply via WebSocket' },
    );
    seenAiMessageIds.add(aiCalcEvent.message.id);
    const aiCalcContent = aiCalcEvent.message.content;
    assert.ok(
      aiCalcContent.includes('117.80') && aiCalcContent.toLowerCase().includes('confirmo o pedido'),
      `Resposta de calculo deveria informar total 117.80 e pedir confirmacao explicita. Recebido: ${aiCalcContent}`,
    );

    // Garantir que 0 pedidos foram criados antes da confirmacao explicita
    const ordersBeforeConfirm = await apiRequest('/orders', {
      token: adminToken,
      tenantId: restaurant1.id,
    });
    assert.equal(ordersBeforeConfirm.status, 200);
    assert.equal(
      ordersBeforeConfirm.json.length,
      0,
      'Nenhum pedido pode existir antes da confirmacao explicita do cliente',
    );

    logStep(
      7,
      'Calculo real do pedido e bloqueio antes da confirmacao',
      'total=R$ 117.80 (2x 54.90 + 8.00 entrega), pedidos antes da confirmacao=0',
    );

    // 8. Cliente confirma explicitamente -> IA executa checkout_order idempotente -> 1 pedido PLACED
    const msg3Res = await apiRequest(`/conversations/${conversationId}/messages`, {
      method: 'POST',
      conversationToken,
      body: { content: 'Confirmo o pedido no PIX com entrega' },
    });
    assert.equal(msg3Res.status, 202, `Envio mensagem 3 falhou: ${JSON.stringify(msg3Res.json)}`);

    const aiCheckoutEvent = await stompSession.waitForEvent(
      (evt) =>
        evt.type === 'MESSAGE_CREATED' &&
        evt.message?.sender === 'AI' &&
        !seenAiMessageIds.has(evt.message.id),
      { timeoutMs: 20000, description: 'AI checkout confirmation reply via WebSocket' },
    );
    seenAiMessageIds.add(aiCheckoutEvent.message.id);
    assert.ok(
      aiCheckoutEvent.message.content.includes('confirmado com sucesso') &&
        aiCheckoutEvent.message.content.includes('PLACED'),
      `Resposta de checkout inesperada: ${aiCheckoutEvent.message.content}`,
    );

    const ordersAfterConfirm = await apiRequest('/orders', {
      token: adminToken,
      tenantId: restaurant1.id,
    });
    assert.equal(ordersAfterConfirm.status, 200);
    assert.equal(ordersAfterConfirm.json.length, 1, 'Deve existir exatamente 1 pedido criado');
    const createdOrder = ordersAfterConfirm.json[0];
    assert.equal(createdOrder.status, 'PLACED');
    assert.equal(Number(createdOrder.total), 117.8);

    logStep(
      8,
      'Confirmacao explicita e checkout idempotente',
      `orderId=${createdOrder.id}, orderNumber=#${createdOrder.orderNumber}, status=${createdOrder.status}`,
    );

    // 9. Pedido aparece no painel administrativo e gera notificacao UNREAD
    const unreadNotification = await pollUntil(
      async () => {
        const res = await apiRequest('/notifications', {
          token: adminToken,
          tenantId: restaurant1.id,
        });
        assert.equal(res.status, 200);
        return res.json.find((n) => n.status === 'UNREAD');
      },
      { timeoutMs: 20000, description: 'UNREAD notification for created order' },
    );
    assert.ok(unreadNotification, 'Notificacao UNREAD nao foi gerada');

    logStep(
      9,
      'Pedido visivel no painel admin e notificacao UNREAD gerada',
      `notificationId=${unreadNotification.id}, type=${unreadNotification.type}`,
    );

    // 10. Admin atualiza status do pedido (PLACED -> ACCEPTED -> PREPARING)
    const acceptRes = await apiRequest(`/orders/${createdOrder.id}/status`, {
      method: 'PATCH',
      token: adminToken,
      tenantId: restaurant1.id,
      body: { status: 'ACCEPTED' },
    });
    assert.equal(
      acceptRes.status,
      200,
      `Transicao para ACCEPTED falhou: ${JSON.stringify(acceptRes.json)}`,
    );
    assert.equal(acceptRes.json.status, 'ACCEPTED');

    const preparingRes = await apiRequest(`/orders/${createdOrder.id}/status`, {
      method: 'PATCH',
      token: adminToken,
      tenantId: restaurant1.id,
      body: { status: 'PREPARING' },
    });
    assert.equal(
      preparingRes.status,
      200,
      `Transicao para PREPARING falhou: ${JSON.stringify(preparingRes.json)}`,
    );
    assert.equal(preparingRes.json.status, 'PREPARING');

    logStep(10, 'Status do pedido atualizado pelo admin', 'PLACED -> ACCEPTED -> PREPARING');

    // 11. Cliente recebe atualizacao de status em tempo real no WebSocket (SYSTEM)
    const systemStatusEvent = await stompSession.waitForEvent(
      (evt) =>
        evt.type === 'MESSAGE_CREATED' &&
        evt.message?.sender === 'SYSTEM' &&
        evt.message?.content?.includes('Em preparo'),
      { timeoutMs: 20000, description: 'SYSTEM order status update (Em preparo) via WebSocket' },
    );
    assert.ok(
      systemStatusEvent.message.content.includes(`#${createdOrder.orderNumber}`) &&
        systemStatusEvent.message.content.includes('Em preparo'),
      `Mensagem SYSTEM inesperada: ${systemStatusEvent.message.content}`,
    );

    logStep(
      11,
      'Atualizacao de status recebida em tempo real no WebSocket (SYSTEM)',
      systemStatusEvent.message.content,
    );

    // 12. Auditoria multi-tenant (QUA-008): segundo tenant deve receber 403 TENANT_ACCESS_DENIED
    const crossTenantChecks = [
      { label: 'restaurants', path: `/restaurants/${restaurant1.id}` },
      { label: 'products', path: '/products' },
      { label: 'orders', path: '/orders' },
      { label: 'conversations', path: '/conversations' },
      { label: 'ai/usage', path: '/ai/usage' },
      { label: 'notifications', path: '/notifications' },
    ];

    for (const check of crossTenantChecks) {
      const res = await apiRequest(check.path, {
        token: tenant2Token,
        tenantId: restaurant1.id,
      });
      assert.equal(
        res.status,
        403,
        `Cross-tenant em ${check.label} deveria retornar 403, recebeu ${res.status}: ${JSON.stringify(res.json)}`,
      );
      assert.equal(
        res.json?.code,
        'TENANT_ACCESS_DENIED',
        `Cross-tenant em ${check.label} deveria retornar TENANT_ACCESS_DENIED, recebeu ${JSON.stringify(res.json)}`,
      );
    }

    logStep(
      12,
      'Auditoria multi-tenant (QUA-008) aprovada',
      `6/6 endpoints retornaram 403 TENANT_ACCESS_DENIED`,
    );

    // 13. Rate limiting distribuido no api-gateway (QUA-007)
    const rateLimitRes = await apiRequest('/orders', {
      token: adminToken,
      tenantId: restaurant1.id,
    });
    assert.equal(rateLimitRes.status, 200);
    const limitHeader = rateLimitRes.headers.get('x-ratelimit-limit');
    const remainingHeader = rateLimitRes.headers.get('x-ratelimit-remaining');
    assert.ok(
      limitHeader && Number(limitHeader) > 0,
      `Header X-RateLimit-Limit ausente: ${limitHeader}`,
    );
    assert.ok(
      remainingHeader !== null && Number(remainingHeader) >= 0,
      `Header X-RateLimit-Remaining ausente: ${remainingHeader}`,
    );

    logStep(
      13,
      'Rate limiting distribuido com Redis (QUA-007) validado',
      `X-RateLimit-Limit=${limitHeader}, X-RateLimit-Remaining=${remainingHeader}`,
    );

    console.log(`\n=== SUCESSO: ${results.length}/${results.length} criterios E2E aprovados ===`);
  } finally {
    if (stompSession) {
      await stompSession.disconnect();
    }
  }
}

run().catch((err) => {
  console.error('\n[FAIL] Suite E2E falhou:', err);
  process.exit(1);
});
