# Plan — Bandeja de retiros en el backoffice (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #976, #1006 y la retención en reclamo (`-h3`)
- Rama: `claude/e11-libro-asientos-20261225-h6`, con PR propio a `dev`
- Resultado observable: Tesorería abre «Retiros», ve primero los que llevan demasiado tiempo en curso y desde cuándo.
- Kill-test: un retiro que quedó en proceso hace dos horas: hoy nadie lo ve sin saber su identificador.

## Alcance
- IN: listado paginado en `nucleo-financiero` con filtro por estado y antigüedad, permiso propio, rastro de lectura; pantalla y menú.
- OUT: aprobar, reintentar o cancelar un retiro desde el backoffice; retiros de los negocios (`/billeteras-de-socio`).
- Ambigüedades: (1) «trabado» = en curso hace más de 30 minutos, configurable; la reconciliación corre cada 5. Lo confirma Tesorería.
  (2) Permiso `RETIRO_VER` para los mismos seis roles que `RECARGA_VER`. Lo confirma el usuario.

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| B1 | Solo existe la consulta por identificador, con `AUDITORIA_LEER` | `consultarRetiro` |
| B2 | La bandeja de recargas ya resuelve cursor, rastro y pantalla | `BandejaDeRecargas`, `rutas/operacion/recargas` |
| B3 | Un retiro sale solo: AUTORIZADA → EN_PROCESO → PAGADA o RECHAZADA | `DespacharRetiros`, `ReconciliacionDeRetiros` |

## H1 — Bandeja
**CA:** Dado un retiro en curso hace dos horas y otro de recién, cuando Tesorería abre la bandeja, entonces el viejo está primero y marcado. **DoD:** pruebas de los dos lados y capturas. **Estado:** A MEDIAS

### H1.S1 — Servidor
**CA:** quien no tiene el permiso recibe 403 y cada lectura deja rastro. **DoD:** `*BandejaDeRetiros*`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Permiso `RETIRO_VER` en el catálogo | Seis roles, idempotente | sembrar dos veces | HECHO |
| H1.S1.M2 | `listarRetiros`: en curso, del más viejo al más nuevo; todos, al revés | Cursor sin saltos ni repetidos | `integrationTest` | HECHO |
| H1.S1.M3 | Filtros por estado y antigüedad; cuántos hay trabados | Lista cerrada y 422 si no | ídem | HECHO |
| H1.S1.M4 | Rastro de lectura y prueba negativa | Una fila por titular; 401 y 403 | `integrationTest`, `webTest` | HECHO |

### H1.S2 — Pantalla
**CA:** se entiende qué hacer con uno trabado. **DoD:** `test:front`, a11y, capturas. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Bandeja con cargando, vacío, sin permiso y error | Cuatro estados | `test:front` | HECHO |
| H1.S2.M2 | Menú y ruta con su permiso | Sin el permiso no aparece | ídem | HECHO |
| H1.S2.M3 | Tres anchos y dos temas mirados | Sin cortes | capturas en el CI | HECHO con la bandeja de #1129, que es la que entró ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |

### H1.S3 — Entrega
**CA:** nada se rompe. **DoD:** regresión y PR. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Generados, controles y regresión | 0 fallos | suites | HECHO con la bandeja de #1129, que es la que entró ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S3.M2 | REPORTE y PR | PR abierto | URL | HECHO: #1129, unido a `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |

## Lo que cambia de una decisión anterior
F2.L4.M01 (ADR-055) quitó la bandeja **junto con la aprobación** de retiros. Vuelve solo la lectura, sin ninguna acción: la prueba
que prohibía la ruta `retiros` ahora exige que sea la única y que no exista ruta de aprobación.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un permiso nuevo no llega sin semillas | 403 a todos | `esquema` siembra en cada despliegue; se anota |
