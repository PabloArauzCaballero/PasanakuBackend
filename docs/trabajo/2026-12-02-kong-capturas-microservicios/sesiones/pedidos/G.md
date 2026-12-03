# Pedidos del lote G (fuera de su alcance; no se tocaron)

| # | Para | Archivo | Pedido | Origen |
|---|---|---|---|---|
| PG-1 | dueño de `aportes` / `entregas` / `grupos` (MVP) | `servicios/aportes`, `servicios/entregas`, `servicios/grupos` | Publicar `aportes.periodo_recaudado`, `entregas.derecho_cedido` y `grupos.sorteo_revelado` por outbox, o retirar sus consumidores. Hoy se consumen y nadie los emite. Al existir el payload, registrar su esquema con `scripts/registrar_esquemas.py`. | `inventario/kafka.md` G-1 |
| PG-2 | dueño de `scripts/listar_topicos.py` | `scripts/listar_topicos.py` | Excluir los prefijos de `startsWith` (`identidad.cuenta_servicio_`, `identidad.usuario_interno_`): hoy crean dos topicos fantasma. | `inventario/kafka.md` G-2 |
