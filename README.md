# payment-review

Исправленная версия платёжного контроллера из задачи на ревью кода. Такую задачу по разборам собеседований дают в Т-Банке и Альфа-Банке: дан контроллер, найти все проблемы. Исходный код — ниже, исправления — в разделе «Что исправлено и где».

Стек: Java 25, Spring Boot 4.2 (Spring MVC, виртуальные потоки), `JdbcClient` без JPA, PostgreSQL 18, Flyway, Kafka, Resilience4j. Тесты — Testcontainers: PostgreSQL, Kafka и WireMock вместо антифрода.

## Структура пакетов

Код разложен по слоям, пакет `com.example.payments`:

- `api` — `PaymentController`; `api.dto` — тела запроса и ответа; `api.error` — `ApiExceptionHandler` и исключения, которые знает только веб-слой;
- `application.service` — `PaymentService` (сценарий платежа) и `PaymentCompleter` (транзакция проведения); `application.support` — `FeeCalculator`, `RequestFingerprint`;
- `domain.model` — `Payment`, `NewPayment`, `PaymentResult`; `domain.value` — `PaymentStatus`, `AntifraudDecision`; `domain.exception` — бизнес-исключения;
- `infrastructure.repository` — `PaymentRepository`, `OutboxRepository` на `JdbcClient`; `infrastructure.antifraud` — HTTP-клиент антифрода с Resilience4j; `infrastructure.outbox` — `OutboxPublisher`;
- `config` — классы `@ConfigurationProperties`.

Тесты лежат в тех же пакетах, общая обвязка (контейнеры, заглушка антифрода, базовый класс) — в `support`.

## Исходный код

```java
@RestController
@RequestMapping("/payments")
public class PaymentController {

    public record PaymentRequest(String accountId, double amount, String cardNumber) {
    }

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RestClient antifraudClient;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    private static final Map<String, String> STATUS_CACHE = new HashMap<>();

    @PostMapping
    public ResponseEntity<String> pay(@RequestBody PaymentRequest request) {
        try {
            System.out.println("payment request: " + request);
            return ResponseEntity.ok(process(request));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(e.getMessage());
        }
    }

    @Transactional
    public String process(PaymentRequest request) {
        double total = request.amount() * 1.015;
        Boolean approved = antifraudClient.post()
                .uri("/check")
                .body(request)
                .retrieve()
                .body(Boolean.class);
        if (!approved) {
            throw new IllegalStateException("rejected by antifraud");
        }
        String paymentId = UUID.randomUUID().toString();
        jdbc.sql("INSERT INTO payment (id, account_id, amount) VALUES (:id, :account, :amount)")
                .param("id", paymentId)
                .param("account", request.accountId())
                .param("amount", total)
                .update();
        kafka.send("payments", paymentId, "PAYMENT_CREATED");
        STATUS_CACHE.put(paymentId, "CREATED");
        return paymentId;
    }
}
```

## Что исправлено и где

1. **Внедрение в поля** — везде внедрение через конструктор, поля `final`.
2. **Всё в контроллере** — разнесено по слоям (раздел «Структура пакетов»): `PaymentController` принимает запрос и отдаёт ответ, `PaymentService` — логика платежа, `PaymentRepository` и `OutboxRepository` — база, `AntifraudClient` — вызов антифрода, `OutboxPublisher` — публикация в Kafka.
3. **`double` для денег** — `BigDecimal` в Java и `NUMERIC(19, 2)` в базе.
4. **Магическое число `1.015`** — комиссия в настройке `payment.fee-rate`, расчёт в `FeeCalculator` с банковским округлением `RoundingMode.HALF_EVEN` (тест `FeeCalculatorTest`: `3.00 × 0.015 = 0.045 → 0.04`, `HALF_UP` дал бы `0.05`).
5. **Нет валидации** — Jakarta Bean Validation на `PaymentRequest` (`@NotBlank`, `@Positive`, `@Digits(fraction = 2)`, код валюты `[A-Z]{3}`) и на заголовке `Idempotency-Key`; ошибка — `400`.
6. **`System.out.println` и номер карты в логе** — логгер SLF4J. В сервис приходит не номер карты, а токен карты от сервиса токенизации (PCI DSS); `toString()` у `PaymentRequest` и `NewPayment` переопределён и печатает только последние 4 символа токена: по умолчанию record выводит все поля.
7. **`e.getMessage()` клиенту и `500` на всё** — `ApiExceptionHandler` (`@RestControllerAdvice`): ответы в формате `ProblemDetail` (RFC 9457) с общим текстом, у каждой ситуации свой статус, стектрейс — в лог.
8. **`@Transactional` через `this`** — транзакционный метод в отдельном бине `PaymentCompleter`, вызов идёт через прокси.
9. **HTTP-вызов внутри транзакции** — антифрод вызывается вне транзакции; в транзакции `PaymentCompleter.complete` только смена статуса и запись события в outbox.
10. **`!approved` при `null`** — пустой ответ антифрода — отдельное исключение `AntifraudEmptyResponseException`, а не `NullPointerException` при распаковке `Boolean`.
11. **Вызов антифрода без защиты** — тайм-ауты соединения и ответа (`AntifraudClientConfig`), повтор с экспоненциальной паузой только для сетевых сбоев и `5xx`, Circuit Breaker (Resilience4j, экземпляры `antifraud` в `application.yml`). Если решения нет — платёж не проводится (fail-closed), ответ `503` с `Retry-After`.
12. **Kafka без Outbox** — Transactional Outbox: событие пишется в таблицу `outbox` в одной транзакции со сменой статуса платежа, `OutboxPublisher` по расписанию публикует его в Kafka (`FOR UPDATE SKIP LOCKED`, ключ сообщения — идентификатор платежа). Гарантия — «как минимум один раз».
13. **`static HashMap` как кэш статусов** — убран: не потокобезопасен, растёт без ограничения и в каждой реплике свой. Статус — `GET /payments/{paymentId}` из базы.
14. **Нет идемпотентности** — заголовок `Idempotency-Key` и отпечаток запроса, подробности ниже.
15. **`200 OK`** — `201 Created` с заголовком `Location: /payments/{paymentId}`.
16. **`UUID.randomUUID()` как первичный ключ** — `UUID DEFAULT uuidv7()` в PostgreSQL 18: значения растут со временем, вставки идут в конец B-tree индекса.

## Идемпотентность

Клиент присылает заголовок `Idempotency-Key` — один ключ на одну бизнес-операцию, при повторах тот же.

1. **Занять ключ.** `INSERT ... ON CONFLICT (idempotency_key) DO NOTHING RETURNING id` вставляет платёж в статусе `PENDING` вместе с отпечатком запроса — SHA-256 от полей `accountId`, `amount`, `currency`, `cardToken` (`RequestFingerprint`, в базе `BYTEA`). Сумма в отпечатке приводится к двум знакам: `100` и `100.00` — одна операция.
2. **Ключ уже занят** — сравнить отпечатки:
   - совпали, платёж завершён — вернуть сохранённый результат с заголовком `Idempotent-Replayed: true`, антифрод повторно не вызывается;
   - совпали, платёж ещё `PENDING` — `409 Conflict` с `Retry-After`: первый запрос ещё идёт;
   - не совпали — `422 Unprocessable Content`: ключ использован для другой операции.
3. **Антифрод** — вне транзакции.
   - Одобрил — транзакция: статус `COMPLETED` и событие в outbox, ответ `201`.
   - Отклонил — статус `REJECTED`, ответ `422`; повтор с тем же ключом вернёт тот же отказ.
   - Недоступен — ключ освобождается (строка `PENDING` удаляется), ответ `503`: клиент повторит запрос с тем же ключом.

Ограничение демо: ключ уникален глобально. В сервисе с аутентификацией уникальность задают в пределах клиента — `UNIQUE (client_id, idempotency_key)`, иначе один клиент может получить ответ, сохранённый для другого.

## Запуск

Нужен запущенный Docker.

```bash
mvn test
```

Тесты (21): создание платежа с комиссией, повтор с тем же ключом, тот же ключ с другой суммой, отказ антифрода и его повтор, повторы при `5xx`, тайм-аут, пустой ответ антифрода, открытый Circuit Breaker, повтор во время обработки (`409`), валидация, чтение статуса, публикация события в Kafka.

Локально на контейнерах (заглушка антифрода одобряет всё):

```bash
mvn spring-boot:test-run
```

```bash
curl -i -X POST localhost:8080/payments \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 3f6c1a52-demo' \
  -d '{"accountId":"acc-7","amount":100.00,"currency":"RUB","cardToken":"tok_7Hq2mZ9xKp4c"}'
```
