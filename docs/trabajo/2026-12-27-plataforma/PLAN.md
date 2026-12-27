# Plan — Plataforma: avisos en orden, identidad con su rol real y cuentas del almacén

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Rama: `claude/f1-plataforma-20261227` · Predecesor: `claude/f1-tanda-tres-20261226` (`59570f1f7`)
- Resultado observable: los avisos de un mismo caso salen en orden aunque uno falle; las pruebas de identidad entran a la base
  con el rol del servicio; cada servicio entra al almacén con su cuenta y solo alcanza sus carpetas.
- Kill-test: con un aviso que siempre falla, el siguiente del mismo caso sale antes que él, o el de otro caso no sale.

## Commits propios de cada PR

Se traen con `cherry-pick`, sin merge. Lo demás que muestran los PR (#1130 y #1051) ya es ancestro de la base.

| PR | Propios, en orden | Punto de partida |
|---|---|---|
| #1154 | `d8274f04d` · `415cff19e` · `931477506` | `05fae7686` |
| #1110 | `a059d5b08` · `488db33e0` | `95e828052` |
| #1100 | `fb30a84c1` · `e743bae3b` · `df0d3f31c` | `2e0d05b3d` |

## Alcance
- IN: las tres piezas, sus pruebas, la adaptación a la base actual y el orden de despliegue.
- OUT: #1172, #985, #1064; el entorno TEST real; ramas ajenas; abrir PR.
- Los archivos generados se cambian en su generador y se rehacen con `scripts/regenerar.sh`.

## H1 — Los avisos de un caso salen en orden (#1154)
**CA:** Dado un caso con un aviso que falla, cuando hay avisos posteriores del mismo caso y de otros, entonces los suyos esperan y los otros salen.
**DoD:** pruebas de `comun-mensajeria` en verde y rojas sin el cambio. **Estado:** HECHO

### H1.S1 — Integración y pruebas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer los commits y rehacer lo generado | Los generadores no divergen | `scripts/regenerar.sh` → al día | HECHO |
| H1.S1.M2 | Repetidos, fuera de orden y uno que siempre falla | Cada caso con su prueba, en base real | `:plataforma:comun-mensajeria:check` | HECHO |
| H1.S1.M3 | Kafka real | El orden se ve en el tópico | prueba con Kafka real en verde | HECHO |
| H1.S1.M4 | Mensajes en vuelo durante el despliegue | La base vieja con cola pendiente sube sin perder ni repetir | prueba sobre una base de antes del cambio | HECHO |
| H1.S1.M5 | Las pruebas fallan sin el cambio | Rojo al quitar cada protección | corrida con el cambio quitado | HECHO |

## H2 — Identidad se prueba con su rol real (#1110)
**CA:** Dada cualquier prueba de integración de identidad, cuando corre el caso de uso, entonces la base lo ve como `svc_identidad`.
**DoD:** `:servicios:identidad:check` en verde y `verificar_rol_real.py` con tope cero. **Estado:** HECHO

### H2.S1 — Integración
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Traer los commits sobre las pruebas actuales | Compila y no se pierde ninguna prueba | conteo antes y después | HECHO |
| H2.S1.M2 | Adaptar las pruebas nuevas de la base | 0 rojas | `:servicios:identidad:check` | HECHO |
| H2.S1.M3 | Operaciones nuevas con su prueba de rol real | Tope de identidad en cero | `verificar_rol_real.py` | HECHO |

## H3 — Cada servicio con su cuenta del almacén (#1100)
**CA:** Dada la cuenta de un servicio, cuando pide un archivo ajeno, entonces recibe 403; los suyos, incluso los guardados antes, se siguen leyendo.
**DoD:** MinIO real, `probar_reconstruir.sh` y `test_generar_compose.py` en verde. **Estado:** HECHO

### H3.S1 — Integración
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Traer los commits y rehacer lo generado | Los generadores no divergen | `scripts/regenerar.sh` → al día | HECHO |
| H3.S1.M2 | Carpetas y permisos contra lo que hoy usa cada servicio | Ninguna operación en uso queda sin permiso | búsqueda en código + MinIO real | HECHO |
| H3.S1.M3 | Pasaje sin corte | Lo guardado antes se lee durante y después | ensayo con MinIO real | HECHO |
| H3.S1.M5 | Carpeta de los anuncios, que la base sumó después del PR | publicidad lee y guarda en `publicidad/` | `CarpetasDelAlmacenTest` y `probar_cuentas_del_almacen.sh` | HECHO |
| H3.S1.M4 | Choques con `claude/s6-archivos-20261226` | Lista de archivos y qué hacer con cada uno | fusión de ensayo, sin subir | HECHO |

## H4 — Cierre
### H4.S1 — Gates y reporte
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Verificadores | Todos en verde | `scripts/verificar_*.py` | HECHO |
| H4.S1.M2 | Reporte | Con avance, orden de despliegue y pendientes | `REPORTE.md` | HECHO |

## H5 — Después de la entrega: unión con `dev`, ensayo de alarmas y vuelta atrás
**CA:** Dado un aviso apartado, cuando hay que volver al código anterior, entonces quien opera tiene un paso ensayado para hacerlo.
**DoD:** los comandos de cada fila.
**Estado:** HECHO

### H5.S1 — Tres pedidos de quien coordina
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Unir `dev` `4d162bbba` | La rama lo contiene | `git merge-base --is-ancestor 4d162bbba HEAD` | HECHO |
| H5.S1.M2 | Ensayo de alarmas | Pasa entero, sin tocar ninguna alarma | `ensayo_alarmas.sh` → PASS | HECHO |
| H5.S1.M3 | Vuelta atrás con avisos apartados | Ensayada y escrita en la guía | `probar_vuelta_atras_con_apartados.sh` → fallas: 0 | HECHO |

## H6 — Lo que pidió la revisión independiente
**CA:** Dadas las cuentas del almacén ya creadas, cuando se corre `crear` con otro archivo, entonces para sin cambiar ninguna.
**DoD:** los comandos de cada fila.
**Estado:** EN CURSO

### H6.S1 — Tres correcciones
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `crear` no cambia la clave de una cuenta que existe; un corte se puede repetir | Para sin tocar nada; cortado en cualquier punto, se termina con el mismo archivo | `probar_cuentas_del_almacen.sh` → fallas: 0, y con fallas usando el guion anterior | EN CURSO |
| H6.S1.M2 | Rotar es una orden aparte, con su vuelta atrás | Las cuentas en uso siguen andando hasta `retirar`; `reactivar` las devuelve | el mismo ensayo | EN CURSO |
| H6.S1.M3 | Las pruebas de identidad entran con el rol del servicio también fuera de una transacción | 0 rojas | `ConexionConRolRealTest` y `:servicios:identidad:check` | EN CURSO |
| H6.S1.M4 | Vuelta atrás con apartados en la ficha de ALR-54 | La ficha lleva al paso ensayado | lectura y `verificar_*.py` | EN CURSO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Archivos generados con choques | Un generado a mano queda divergente | Tomar el de la base y rehacer |
| La rama de archivos sigue avanzando | Choques nuevos después de esta entrega | Anotar el SHA mirado |
