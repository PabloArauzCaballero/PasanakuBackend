# Las 21 condiciones, con evidencia comprobada

Foto del 2026-12-25, cerca de las 05:10 UTC. `dev` = `d3d7f9ca5`, `test` = `5b391ffd8`, `main` = `38e5fe977`.
Fuente de las condiciones: `REGLAS-SESIONES.md` de la rama `claude/happy-hopper-tvzma3`.

**Resumen: 1 cerrada, 4 preparadas, 16 abiertas. Hoy no se puede fusionar a `test`.**
«Preparada» = el código está aprobado y falta su CI o su fusión, o ya está en `dev` y falta mirarlo en el servidor.
«Leído» = lo dice el PR o su revisión y no lo reproduje.

| # | Condición | Estado | Evidencia que comprobé | Quién la cierra | Frena |
|---|---|---|---|---|---|
| 1 | Segunda confirmación completa en `dev` | Abierta | No está en `dev`. Servidor en #1006, marketplace en #977, app en #980 y en la rama E4 `-h2`, que no tiene PR | E1, E3, E2, E4, F1 | TEST |
| 2 | Los dos interruptores de E1 encendidos en TEST | Abierta | En `docker-compose.coolify.yml` de #1006 y de la unión de T2, `TRANSFERENCIA_` y `COMPRA_EXIGIR_SEGUNDO_FACTOR` traen omisión `false`. Hay que cambiar la omisión o cargar `true` en Coolify | E1 y E4 (código) u operador | TEST |
| 3 | Recorrido conjunto de T2 sin P0 ni P1 | Abierta | Reporte de T2 en `2f0b7c485`: 17 de 23, con 1 P0 y 6 P1 abiertos | T2 y las dueñas | TEST |
| 4 | Abrir el segundo factor con `svc_identidad` | **Cerrada en código** | #982 está en `dev` (`c0f5aae63`). El ensayo de #1003 obtuvo 201 (leído); lo repito en mi ensayo | — | TEST |
| 5 | La app conserva la clave ante un 409 en proceso | Preparada | #996 aprobado por R2 en `6e4785417`; CI sin terminar | F1 | TEST |
| 6 | El comercio cobra con `tarifas` real | Abierta | #991: R1 **retiró la aprobación** a las 04:42 por un P1 (reintento rechazado hasta 24 h tras reiniciar) | E1, R1 | TEST |
| 7 | #977 con sucursal validada y alta de proveedor completa | Abierta | #977 sin aprobar, P1 nuevo a las 04:11, 3 checks en rojo, conflicto con `dev` | E3, E7, R2 | TEST |
| 8 | #976 y el libro de asientos de E11 juntos | Abierta | #976 perdió la aprobación por el mismo P1 de #991. La rama `claude/e11-libro-asientos-20261225` no tiene PR | E1, E11, R1 | TEST |
| 9 | Rescate de inversión, o inversiones apagadas | Abierta | #1004 lo corrige y apaga las órdenes por omisión; sin revisión. En `dev`, el aliado va fijo en `deshabilitado` (línea 685 del compose), pero no hay interruptor de órdenes | E11, R1 | TEST y producción |
| 10 | #991 antes que #976; sin tarifas cargadas | Abierta | Ninguno de los dos está en `dev`. Que TEST no tenga tarifas no se puede ver desde el repositorio: consulta en la guía | E1, F1, operador | TEST y producción |
| 11 | `CONTACTO_LLAVES` y tópicos | Abierta | Las variables solo están en la rama E12 `-h3`, sin PR | E12; el usuario carga la secreta; operador | TEST y producción |
| 12 | Dos personas que aprueben el cambio de autenticador | Abierta | Depende de #993: aprobado, con conflicto y CI cancelado. Son dos personas reales, no código | El usuario | Producción |
| 13 | No cobrar publicidad con dinero real | Abierta | `git grep erp.cobro_registrado` en `servicios/*/src/main` de `dev`: 0 resultados. #998 no aprobado (5 P1), con su cobro apagado por omisión | Contabilidad, E8 | Producción |
| 14 | Fuente real de listas de sancionados | Abierta | Es una decisión de Cumplimiento | Cumplimiento | Producción |
| 15 | `auto-offset-reset: earliest` en todo servicio con oyente | Abierta | En `dev` faltan 6: auditoria, conversaciones, entregas, garantia, publicidad y transparencia. El arreglo está en E12 `-h3`, sin PR | E12, E8 | TEST |
| 16 | Convivencia de #977 apagada | Abierta | La omisión es `false`, o sea convivencia prendida. R2 probó además que ese modo no funciona: comprar sin evidencia da 422 (leído) | E4, E3 | TEST |
| 17 | Fondo de garantía: reverso antes que recargo | Preparada | #1002 aprobado por R1 en `f195e4bfe`; CI cancelado, hay que repetirlo. La consulta de diagnóstico está en ese PR | F1; operador corre la consulta | TEST y producción |
| 18 | Sellado de grupos nuevos | Abierta | `ConsultarHechosDelGrupo.java:28` en `dev` sigue en 366 días. La rama E10 `-h2` no existe todavía | E10, R3 | TEST |
| 19 | `CONSUMO_DE_ASIENTOS_HABILITADO` no apagado | Preparada | La omisión del compose de TEST es `true` (línea 859). Falta mirar si Coolify guardó `false` | Operador | TEST |
| 20 | Datos personales de la semilla | Preparada | #994 aprobado por R4 en `bc8ed41c1`; CI sin terminar | F1; operador corre el conteo | TEST |
| 21 | Mapeo de cuentas confirmado | Abierta | `CUENTAS_LOGICAS_APTO_PRODUCCION` está **fijo** en `"false"` (línea 861): aunque Contabilidad confirme, no se puede cambiar desde Coolify. Hace falta un cambio en el generador del compose | Contabilidad, E6 | Producción |

## Fuera de las 21, y también frena

| Qué | Evidencia | Quién |
|---|---|---|
| **#1001 está abierto, no es borrador y va a `test` con un `dev` anterior a las 21 condiciones.** `test` no tiene ninguna protección: quien tenga permiso de escritura puede fusionarlo | `rules/branches/test` → `[]`; `protected: false` | La orquestadora con la otra sesión |
| #989 (permisos reales) declara operaciones que hoy fallan con el rol del servicio: invertir, retirarse de un grupo, apelar | Aprobado por R4 en `3dd4a8694`; CI en curso | F1 |
| La unión de T2 necesitó 7 destrabes propios que no están en `dev` | Reporte de T2 | T2 y las dueñas |
