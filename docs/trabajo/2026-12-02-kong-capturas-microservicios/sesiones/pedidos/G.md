# Pedidos del lote G (fuera de su alcance; no se tocaron)

| # | Para | Archivo | Pedido | Origen |
|---|---|---|---|---|
| PG-1 | dueño de `entregas` / `grupos` (MVP) | `servicios/entregas`, `servicios/grupos` | Publicar `entregas.derecho_cedido` y `grupos.sorteo_revelado` por outbox con `Map.of` literal, o retirar sus consumidores. Hoy se consumen y nadie los emite. (`aportes.periodo_recaudado` quedó resuelto por EJEC-20 y ya tiene esquema.) | `inventario/kafka.md` G-1 |
| PG-2 | dueño de `scripts/listar_topicos.py` | `scripts/listar_topicos.py` | Excluir los prefijos de `startsWith` (`identidad.cuenta_servicio_`, `identidad.usuario_interno_`): hoy crean dos tópicos fantasma. | `inventario/kafka.md` G-2 |
| PG-3 | orquestador / dueño de la CI | `.github/workflows/ci.yml` | Agregar `python3 scripts/registrar_esquemas.py extraer --verificar` (deriva código ↔ `contratos/esquemas-eventos/`, sin servicios) y, en el job que levanta Kafka, `registrar` contra un `schema-registry` efímero: un cambio incompatible de carga falla con 409 antes del merge. | ADR-064, «No cubierto» de `entregas/G.md` |
| PG-4 | dueños de los servicios emisores | `servicios/**` | Los 48 tipos de `evidencia/H5.S1.M2-sin-payload-estable.txt` arman la carga en variable o método: pasarla a `Map.of` literal (o a un record) para que su esquema se extraiga solo. | ADR-064 |
