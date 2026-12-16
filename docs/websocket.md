# WebSocket / STOMP для чатов

Сервер поддерживает realtime-доставку сообщений через **STOMP 1.2 over WebSocket**
(без SockJS). HTTP-эндпоинты чатов остаются полноценным fallback.

## Подключение

```text
ws://<host>:8080/ws/chat
```

WebSocket-субпротокол: `v12.stomp`.

При рукопожатии HTTP-заголовок `Authorization` не используется (браузерный WebSocket API
не позволяет его задать). Аутентификация выполняется в STOMP-фрейме `CONNECT`:

```stomp
CONNECT
accept-version:1.2
host:localhost
Authorization:Bearer <JWT accessToken>

^@
```

Требования к токену те же, что и для REST:

- валидная подпись JWT и срок действия;
- токен не отозван через `POST /api/v1/auth/logout`;
- пользователь не заблокирован администратором.

При ошибке аутентификации сервер возвращает `ERROR` и/или закрывает соединение.

## Подписки

### Диалог

```stomp
SUBSCRIBE
id:sub-0
destination:/topic/chats/{chatId}
ack:auto

^@
```

Подписка разрешена только участнику диалога (покупателю или владельцу).
Посторонний получает `ERROR`/закрытие соединения.

При каждом новом сообщении сервер отправляет `MESSAGE` с JSON тела `MessageDto`:

```json
{
  "id": "uuid",
  "chatId": "uuid",
  "senderId": "uuid",
  "text": "Hello",
  "isRead": false,
  "readAt": null,
  "createdAt": "2026-12-16T21:00:00"
}
```

### Персональные уведомления

```stomp
SUBSCRIBE
id:notify-0
destination:/user/queue/chat-notifications
ack:auto

^@
```

Сюда приходят новые сообщения из всех диалогов пользователя — удобно для обновления
списка чатов и счётчиков непрочитанных, когда конкретный диалог не открыт.

## Отправка сообщения

```stomp
SEND
destination:/app/chats/{chatId}/send
content-type:application/json
content-length:26

{"text":"Hello via STOMP"}
^@
```

- отправитель должен быть участником диалога;
- сообщение сначала сохраняется в PostgreSQL, затем рассылается:
  - в `/topic/chats/{chatId}`;
  - в `/user/queue/chat-notifications` обоим участникам;
- `POST /api/v1/chats/{chatId}/messages` (REST) сохраняет сообщение и делает те же рассылки,
  поэтому оба способа отправки совместимы;
- отправка напрямую в `/topic/**` или `/queue/**` запрещена — только через `/app/chats/{chatId}/send`;
- текст валидируется так же, как в REST: не пустой, не длиннее 5000 символов.

## Пример для браузера (@stomp/stompjs)

```js
import { Client } from 'https://cdn.jsdelivr.net/npm/@stomp/stompjs@7/+esm';

const token = sessionStorage.getItem('ee.token');
const client = new Client({
  brokerURL: `ws://${location.host}/ws/chat`,
  connectHeaders: { Authorization: `Bearer ${token}` },
  reconnectDelay: 3000
});

client.onConnect = () => {
  client.subscribe(`/topic/chats/${chatId}`, frame => {
    const message = JSON.parse(frame.body);
    // добавить сообщение в UI
  });
  client.subscribe('/user/queue/chat-notifications', frame => {
    const message = JSON.parse(frame.body);
    // обновить список чатов / unread
  });
};

client.activate();

// отправка
client.publish({
  destination: `/app/chats/${chatId}/send`,
  body: JSON.stringify({ text: 'Hello' })
});
```

## Ограничения

- Используется встроенный in-memory simple broker: он подходит для одного экземпляра
  приложения (текущий Docker Compose). Для нескольких реплик приложения нужен внешний
  broker/relay (например, RabbitMQ).
- События о прочтении сообщений через WebSocket пока не рассылаются;
  отметка прочтения выполняется через `POST /api/v1/chats/{chatId}/read`,
  после чего история/счётчики обновляются через REST.
- Сообщения доставляются без гарантии offline-очереди: при разрыве соединения
  клиент после переподключения должен заново запросить историю
  `GET /api/v1/chats/{chatId}/messages` и список чатов `GET /api/v1/chats`.

## Reverse proxy

Если приложение опубликовано через nginx/другой прокси, для `/ws/chat` нужно разрешить
WebSocket Upgrade:

```nginx
location /ws/chat {
    proxy_pass http://ee_app:8080;
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_read_timeout 3600s;
}
```
