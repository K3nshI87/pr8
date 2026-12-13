# Практическая работа №8 — поставщики, заказы и доставка

Итоговая микросервисная система по предметной области BootcampLabs. Три бизнес-приложения, отдельные PostgreSQL, синхронное и асинхронное взаимодействие, реактивный поток, OAuth2, Git-конфигурация, Service Discovery и балансировка.

## Архитектура

```mermaid
flowchart TD
  C[Client / demo UI] --> G[Spring Cloud Gateway :8090]
  C -->|client_credentials via Gateway| A[OAuth2 Authorization Server]
  G -->|lb://supplier-service| S[Supplier Service]
  G -->|lb://order-service| O[Order Service]
  G -->|lb://delivery-service| D[Delivery Service x2 / WebFlux]
  O -->|Feign GET + JWT + X-Request-ID| S
  S --> SD[(supplier PostgreSQL)]
  O --> OD[(orders PostgreSQL / outbox)]
  O -->|OrderCreated / publisher confirm| R[RabbitMQ durable queue]
  R -->|at-least-once| D
  D --> DD[(deliveries PostgreSQL / processed events / history)]
  D -->|HTTP SSE through Gateway| C
  F[Config Server / Git commit] -.-> G
  F -.-> S
  F -.-> O
  F -.-> D
  E[Eureka Discovery] -.-> G
  E -.-> S
  E -.-> O
  E -.-> D
```

Только порт Gateway публикуется на localhost. Остальные приложения, RabbitMQ и БД доступны внутри контейнерной сети. Каждый бизнес-сервис имеет отдельный PostgreSQL, пользователя и volume. В Compose БД дополнительно отделены собственными сетями. Traefik необязателен и здесь не используется.

## Запуск всей системы

Нужен Docker Desktop с Linux Engine. Из корня репозитория:

```powershell
docker compose up --build -d --wait
```

Команда из задания `docker compose up` также собирает отсутствующие образы и запускает компоненты. `start.bat` выполняет сборку и ждёт готовности. Java-приложения вручную запускать не нужно.

Откройте **http://localhost:8090/**. Нажмите «Получить OAuth2 token», затем «Полный сценарий + SSE».

Всего 12 контейнеров: три PostgreSQL, RabbitMQ, Config Server, Eureka, OAuth2 Authorization Server, Gateway, Supplier, Order и две Delivery-реплики. Первый запуск скачивает образы и зависимости; старт нескольких JVM может занимать несколько минут.

Настройки: `.env.example`, `compose.yaml`, `config-repo/`. Пароли в примере относятся к локальному учебному окружению. JWT хранится только в памяти страницы и действует 30 минут. После обновления страницы или перезапуска Authorization Server получите новый токен: его ключ подписи создаётся на старте.

`docker compose stop` останавливает систему с сохранением данных. Повторный запуск — `docker compose up -d --wait`. Не удаляйте volumes, если нужны созданные заказы.

## Сквозной сценарий

1. Клиент получает OAuth2 access token через `/auth/oauth2/token`, grant_type=client_credentials.
2. POST `/api/orders` проходит через Gateway в Order Service.
3. Order вызывает Supplier с помощью **FeignClient**, проверяет количество и рассчитывает сумму.
4. Заказ и событие outbox фиксируются **одной транзакцией** в orders DB.
5. Фоновый publisher отправляет `OrderCreated` через RabbitMQ и ждёт publisher confirm. Только после ack и проверки отсутствия returned-message помечает outbox как sent.
6. Delivery Consumer создаёт доставку и историю в своей БД, фиксируя обработанный eventId.
7. Клиент подписывается на `/api/deliveries/{orderId}/events` и получает CREATED.
8. PUT-запросы переводят доставку в ACCEPTED, IN_TRANSIT, DELIVERED; изменения поступают через Flux/SSE.

Проверка каталога read-only: она проверяет доступность, но не резервирует и не списывает складской остаток. Это учебный фрагмент без оплаты и полноценной складской саги.

## API

Все пути ниже доступны через Gateway с Bearer JWT.

| Метод / путь | Назначение |
|---|---|
| GET /api/suppliers/products | Каталог |
| GET /api/suppliers/products/{id}?quantity=2 | Проверка количества |
| POST /api/orders | Заказ и outbox |
| GET /api/orders | Список заказов |
| GET /api/orders/{id} | Данные заказа |
| GET /api/orders/{id}/outbox | Состояние отправки события |
| POST /api/orders/{id}/replay | Повтор исходного события |
| GET /api/orders/resilience | Circuit Breaker |
| GET /api/deliveries | Flux доставок, JSON |
| GET /api/deliveries/{orderId} | Mono доставки; instanceId реплики |
| PUT /api/deliveries/{orderId} | Изменение состояния |
| GET /api/deliveries/{orderId}/events | Flux / text/event-stream |
| GET /api/deliveries/audit?requestId=... | Аудит CREATED / DUPLICATE_IGNORED |
| GET /api/system | Health и Git hash конфигурации |
| GET /api/discovery | Реестр Eureka |
| GET /api/broker | Очередь RabbitMQ и счётчики |

Создание заказа:

```json
{"productId":1,"quantity":2,"customer":"Sergey","address":"Moscow, Vernadsky 78"}
```

Изменение доставки: `{"status":"ACCEPTED"}`. Переходы: CREATED → ACCEPTED → IN_TRANSIT → DELIVERED. До перевозки разрешён CANCELLED; конечные состояния неизменяемы. Пропуск состояния даёт 409. Статус заказа и статус доставки — отдельные сущности: изменения доставки отражаются в Delivery Service.

## OAuth2 и scopes

Spring Authorization Server выпускает RSA JWT. Gateway и бизнес-сервисы проверяют подпись, issuer и права. Feign передаёт исходный Bearer token Supplier Service.

- `api` — чтение API.
- `orders.write` — создание заказа и изменение доставки.
- `operations` — диагностический повтор события.

Без токена API возвращает 401. Токен только со scope api не разрешает создание заказа: 403. Встроенная страница — локальный тестовый клиент, а не production SPA с собственным публичным секретом. Пользовательское SSO Keycloak не реализуется: для требования OAuth2 используется межсистемный client_credentials.

## Надёжная доставка событий

Durable exchange `orders.events`, routing key `order.created`, durable queue `delivery.orders`; сообщения persistent. Payload: eventId, orderId, customer, address, price, requestId. Токен пользователя и весь объект товара в сообщение не входят.

Семантика **at-least-once**: сбой между broker ack и обновлением outbox может привести к повтору. В одной транзакции Delivery выполняются уникальная вставка processed_events, создание доставки с уникальным order_id, первая запись истории и consumer_audit. Повтор eventId либо новое сообщение для того же orderId не создаёт вторую доставку.

При ошибке БД откатываются и доставка, и claim обработанного события. Listener подтверждает сообщение после завершения метода и commit. После ограниченных повторов ошибочные сообщения попадают в `delivery.orders.dlq`.

«Повторить событие» переотправляет исходный payload и eventId из outbox. Исходный requestId события сохраняется, даже если у диагностического POST другой идентификатор.

## Отказы

Feign: connect timeout 500 ms, read timeout 900 ms. Для безопасного GET каталога — максимум две попытки с паузой 150 ms. Бизнес-ошибки 404/409 не повторяются. POST заказа автоматически не повторяется.

Resilience4j: окно 4 вызова, минимум 4, порог отказов 50%, OPEN на 8 секунд, затем два запроса HALF_OPEN. При отказе Supplier заказ не записывается, API возвращает 503 с причиной. В OPEN лишние обращения к Supplier не выполняются. После восстановления Circuit возвращается в CLOSED.

При отказе RabbitMQ заказ остаётся с pending-outbox, publisher повторяет отправку. При остановке обоих Delivery-потребителей сообщение ждёт в durable queue. Эти сценарии проверены фактическими остановками контейнеров, а не только чтением конфигурации.

БД имеют ограниченные connect/socket/pool timeouts. Схемы версионируются Flyway, что предотвращает гонку миграций при старте двух Delivery-реплик.

## Реактивность

Delivery работает на WebFlux/Netty, возвращает Mono, Flux и SSE. JDBC обёрнут в Mono.fromCallable и вынесен на boundedElastic; JDBC не исполняется на Netty event loop. В HTTP-обработчиках нет block(), Thread.sleep и ручных subscribe(). Rabbit listener и outbox publisher работают в отдельных рабочих потоках.

SSE читает новые записи delivery_events с интервалом 350 ms. Подписка работает через любую реплику и сохраняет зафиксированную историю при перезапуске приложения. Есть Last-Event-ID. DELIVERED/CANCELLED завершает поток. Для SSE-маршрута в Gateway отключён обычный response timeout.

## Git-конфигурация, Discovery и балансировка

Config Server использует **Git backend**: на старте JGit создаёт локальный Git-репозиторий и commit из read-only каталога `config-repo/`. Config Server читает этот commit; native profile не используется. `/api/system` показывает реальный 40-символьный Git hash. Для изменения стартовой конфигурации измените seed и перезапустите Config Server, затем клиентов. Это локальный Git-источник, не удалённый облачный Config Repository.

Gateway и бизнес-сервисы регистрируются в Eureka; маршруты имеют вид lb://service-name, Feign использует supplier-service. NetworkIdentity выбирает для регистрации интерфейс маршрута к Eureka: у контейнеров с БД есть ещё приватный интерфейс, недоступный Gateway. Адрес Discovery передаётся параметром окружения.

Две Delivery-реплики используют одну собственную deliveries DB, сохраняя изоляцию от orders/supplier DB. Кнопка «Балансировка» отправляет 12 GET и показывает число ответов каждой реплики.

## Проверки

```powershell
mvn test
python verify.py
```

Для Java-проверок нужны Java 17+ и Maven. Compose сам собирает приложения внутри Maven build-stage. Python-скрипт использует стандартную библиотеку и Docker CLI.

`verify.py` проверяет 401/403, Feign, асинхронную доставку, Git hash, Eureka, постепенную SSE, повтор события, балансировку, остановку Supplier и восстановление Circuit, остановку потребителей и очередь, остановку брокера и восстановление outbox, сохранность заказа после перезапуска Order Service. Он останавливает только сервисы проекта pr8_mirea и затем восстанавливает их; не запускайте два прогона одновременно.

10 unit/transaction tests проверяют rollback потребителя при ошибке БД, дубликаты eventId/orderId, publisher ack/nack, retry, Circuit Breaker, каталог и переходы состояний. Результаты: `logs/verification.json`, `logs/trace.txt`, текстовые отчёты тестов. В trace.txt один requestId виден в Gateway, Order, Supplier и Delivery.

## Kubernetes — дополнительное требование DOCX

`k8s/system.json`: отдельный namespace pr8-mirea, Deployments, внутренние Services, PVC, ConfigMap стартовой конфигурации, readiness/startup probes. Используются те же образы, что в Compose.

Из-за доступных Docker Engine ~3,7 ГБ RAM проверяйте Compose и Minikube по очереди. Для освобождения памяти достаточно остановки, данные удалять не нужно.

```powershell
docker compose stop
minikube start -p pr8-mirea --driver=docker --kubernetes-version=v1.32.3 --base-image=gcr.io/k8s-minikube/kicbase:v0.0.51 --cpus=4 --memory=3072 --keep-context
minikube -p pr8-mirea image load pr8_mirea/config-server:1.0.0 pr8_mirea/discovery-server:1.0.0 pr8_mirea/auth-server:1.0.0 pr8_mirea/gateway:1.0.0 pr8_mirea/supplier-service:1.0.0 pr8_mirea/order-service:1.0.0 pr8_mirea/delivery-service:1.0.0 postgres:17-alpine rabbitmq:4.1-management-alpine
kubectl --context pr8-mirea apply -f k8s/system.json
kubectl --context pr8-mirea -n pr8-mirea wait --for=condition=available deployment --all --timeout=480s
kubectl --context pr8-mirea -n pr8-mirea port-forward service/gateway 8090:8080 --address 127.0.0.1
```

Port-forward даёт доступ только к Gateway и не является ручным запуском микросервисов. Все приложения запускает Kubernetes. Используются явные profile/context/namespace; существующие пользовательские Minikube-профили не меняются.

Для функционального прогона в Kubernetes во втором терминале задайте KUBERNETES=1 и SKIP_FAILURES=1, затем выполните `python verify.py`. Проверяются бизнес-сценарий, SSE, idempotency, OAuth2 и балансировка; остановки Compose-контейнеров пропущены. Результаты записываются отдельно в `logs/verification-k8s.json` и `logs/trace-k8s.txt`.

## Сдача

Репозиторий: https://github.com/K3nshI87/pr8. Исходники и материалы проверки находятся в архиве. Снимки — в screenshots, фактические данные — в logs. Скриншот завершения BootcampLabs нужно добавить со своей страницы курса: проект его не имитирует.


### Статус проверки Kubernetes

Манифесты подготовлены, отдельный Minikube-узел был запущен. Функциональный прогон приложения в Kubernetes не завершён; результаты PASS относятся к Docker Compose.
