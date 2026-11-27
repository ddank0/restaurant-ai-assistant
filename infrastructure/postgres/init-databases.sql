-- Databases independentes por microsservico (desenvolvimento local).
-- Cada servico gerencia seu proprio schema e migrations via Prisma.
-- Nao compartilhar tabelas nem criar foreign keys entre databases.

CREATE DATABASE identity_db;
CREATE DATABASE catalog_db;
CREATE DATABASE order_db;
CREATE DATABASE conversation_db;
CREATE DATABASE ai_db;
CREATE DATABASE notification_db;
