-- Executed once by the postgres container on first start (empty volume).
-- One Postgres instance, one database per service (no cross-service tables).
CREATE DATABASE orders;
CREATE DATABASE support;
