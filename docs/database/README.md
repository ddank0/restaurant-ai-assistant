# Database

Cada microsservico de dominio possui seu proprio database logico no PostgreSQL e suas proprias migrations SQL gerenciadas pelo **Flyway** (`spring.jpa.hibernate.ddl-auto=validate`):

- `identity_db` -> `apps/identity-service/src/main/resources/db/migration/`
- `catalog_db` -> `apps/catalog-service/src/main/resources/db/migration/`
- `order_db` -> `apps/order-service/src/main/resources/db/migration/`
- `conversation_db` -> `apps/conversation-service/src/main/resources/db/migration/`
- `ai_db` -> `apps/ai-service/src/main/resources/db/migration/`
- `notification_db` -> `apps/notification-service/src/main/resources/db/migration/`
