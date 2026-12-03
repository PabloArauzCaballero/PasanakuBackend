# Entrega — Lote G (Kafka y Schema Registry, H5.S1) — EJEC-G

> **AVANCE: 1 / 2 — 50 %.**

- Rama: `claude/kong-g-schema-registry` desde `origin/claude/nice-mayer-29szbv` @ `cdf551fbb` · PR draft a `dev` (mergea DESPUÉS del merge de la tanda 2 del MVP).

| ID | Microtarea | Estado | Comando de verificación | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H5.S1.M1 | Inventario de topics, productores y consumidores con dueño | HECHO | `docker exec aportaya-kafka kafka-topics --bootstrap-server kafka:9092 --list` + `python3 evidencia/H5.S1.M1-inventariar.py evidencia/H5.S1.M1-kafka-topics-list.txt` | `evidencia/H5.S1.M1.txt`, `inventario/kafka.md` | VERIFIED (broker real del compose) |
| H5.S1.M2 | Schema Registry en infra + esquemas con BACKWARD + 3 niveles | EN CURSO | `curl :8081/subjects`, `GET /config/<subject>`, POST compatible / opcional nuevo / incompatible → 409 | — | WRITTEN |
