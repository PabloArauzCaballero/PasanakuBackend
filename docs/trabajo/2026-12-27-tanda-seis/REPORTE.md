> **AVANCE: 10 / 11 — 90,9 %.** La restante (H1.S2.M4) está descartada por el dueño (2027-01-01); no figura como hecha.

Nota del 2026-12-27, cuando se escribió el cuerpo de abajo: «AVANCE: 8 / 11 — 72,7 %. La sexta tanda NO está en `dev`: su CI completa sigue corriendo y falta la revisión de la unión». Después se fusionó por el PR #1213 (ver PLAN.md).

# Reporte — Sexta tanda hacia `dev`

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-ensayo-sexta-20261227` @ `b2ecb799c1` · PR #1212 (borrador)
- Peldaño: `TESTED` en lo que se corrió en local. La regresión completa la decide la CI `52182518583` (en curso); la de bóveda `52182518323` terminó en verde.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La unión compila | `./gradlew testClasses testBarrido` | salida 0 |
| H1.S1.M2 a M7 | Contabilidad, roles, tableros, links, dinero y ERP adentro | `git merge-base --is-ancestor <sha> b2ecb799c1` | 0 para `8c149e3ae1`, `00103946d1`, `7b3fad8565`, `a4d047e7a1`, `33525f779c`, `70cf7ca9e9` |
| H1.S2.M1 | Generados y controles sin divergencia | `regenerar.sh`, `verificar_*.py`, `test_*.py` | salida 0 |

## A medias
### H1.S2.M2 — Pruebas de los módulos tocados
- Qué anda: en local, `identidad` (test y webTest), `auditoria` (test y webTest), `comun-pruebas:contractTest`, cobertura de `comun-dominio`, backoffice 2645 de 2645, 4 archivos E2E 38 de 38.
- Qué no anda: nada conocido sin corregir.
- Qué falta exactamente: el resto de los módulos (integración) los corre la CI; Flutter no se puede correr en este contenedor.
- Dónde quedó: en la rama, compila.

### H1.S2.M3 — CI completa
- Qué anda: las corridas anteriores señalaron cada fallo y quedaron corregidos.
- Qué no anda: `b2ecb799c1` todavía sin resultado final.
- Qué falta exactamente: que `52182518583` termine en verde.
- Dónde quedó: corriendo en GitHub.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M4 | DESCARTADO | Decisión del dueño (2027-01-01): «Descartarla y dejar la nota». El PR #1213 se fusionó sin anotar el visto previo. Revisión posterior, parcial: [evidencia](../2027-01-01-tareas-sueltas/evidencia/revision-pr1213.txt); no leyó backoffice, app, web ni varios servicios (detalle en PLAN.md). Antes decía: pendiente, «CI en verde y visto del revisor sobre el SHA» |

## Arreglos hechos sobre la unión
- Dirección en Compras: solo las facturas que piden segunda firma, sus pagos y archivos; `FINANCE_MANAGER` explica casos contables.
- `publicidad`: hilos acotados al comparar socios; ejemplos del simulado al contrato de enlaces.
- Compose de TEST: `minimumIdle` vuelve a 0 (E10 H5 de links queda sin aplicar).
- Pruebas ampliadas al cambio de decisión: 20 pares incompatibles (antes 17); muestra de la pieza nueva en el catálogo de `ui`.

## Para el despliegue
- `aplicar.sql` y `sembrar.sql` son obligatorios. Sin tope cargado en `erp.tope_de_compra` no se pide segunda aprobación.
- `DOCUMENTO_HUELLA_CLAVE` igual en `identidad` y `kyc`. `ERP_ARCHIVOS_USUARIO` y `ERP_ARCHIVOS_CLAVE` obligatorias.
- `ERP_FACTURAS_PUBLICIDAD_HABILITADO` y `PUBLICIDAD_APROBAR_CORRECCIONES` siguen en `false`.
- Cambia Kong (límite de pedidos en las rutas públicas de enlaces); tópicos según `scripts/listar_topicos.py`; `identidad` antes que `notificaciones`; `NOTIFICACIONES_CONSULTAS_HABILITADO=true` y `NOTIFICACIONES_SERVICIO_*` para el correo de umbrales.
- Dinero: tabla `grupos.freno_acuerdo`, permiso `VOTACION_FRENAR`, tópico `aportaya.grupos.votacion_frenada` y sus DLQ; orden: SQL, `identidad`, `notificaciones`, `grupos`, `garantia`, `aportes`, `cumplimiento`, `organizador`, `auditoria`.
- Roles: ver `docs/trabajo/2026-12-27-cierre-roles/REPORTE.md`.

## Evidencia
```text
git merge-base --is-ancestor <sha> b2ecb799c1  → 0 para los seis
python3 scripts/verificar_boveda.py            → TODO OK
```
- Capturas: ninguna nueva.

## No cubierto
- Flutter en local; servicios apagados a propósito y Kafka real; prueba visual de las pantallas nuevas de Dirección.

## Desvíos del plan
- Entraron dinero y ERP, que no estaban en el alcance inicial. La definitiva se lanzó más de una vez por los fallos que fue mostrando la CI.

## Riesgos residuales
- La primera puesta en marcha de las colas muertas y del correo de umbrales no se observó en un entorno real.

## Decisiones y ambigüedades
- Lecturas de Dirección acotadas en el servidor (decisión transmitida por la coordinadora).
- La séptima (`claude/f1-ensayo-septima-20261227`) se ensaya aparte y no forma parte de este reporte.
