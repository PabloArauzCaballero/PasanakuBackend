# Plan — dec6-tanda2-a: cierre de las filas abiertas de tanda2 (l3l5, l1, l2, dec3-tanda2-2)

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend (rama `claude/dec6-tanda2-a-20261210`, desde `origin/pablo/tren-20261209` + merges de `origin/claude/dec5-{atlas,correcciones-pares,correcciones-impares,resto,tanda2}-20261210`) · Predecesor: `2026-12-09-dec3-tanda2-2`, `2026-12-10-dec5-tanda2`
- Resultado observable: cada fila abierta de los cuatro planes queda HECHO (con salida literal), HECHO contra un doble declarado (regla 65), o abierta solo si exige iPhone / firma de Pablo / parámetro financiero sin fuente / acción destructiva sobre TEST o producción.
- Kill-test: `python3 .claude/hooks/plan_status.py` sobre este plan; cada fila HECHO enlaza su evidencia.
- Peldaño de partida: DISCOVERED.

## Alcance
- IN: las filas listadas abajo; sus pruebas, contratos y semillas.
- OUT: `apps/movil` (iPhone), despliegues, merge, push a dev/test/main, DROP/DDL contra TEST/producción.
- Decisiones tomadas por mi cuenta (a confirmar con Pablo), según el encargo: se registran en cada fila y en el REPORTE.
- Merges previos: `dec5-rediseno` y `dec5-backoffice-cierres` no tocan estos planes (solo Flutter / docs ajenas): no se mergean.

## H1 — Cerrar filas abiertas
**CA:** Dado el estado de los cuatro planes, cuando termina la sesión, entonces cada fila abierta tiene estado y evidencia honestos.
**DoD:** gates a mano (testBarrido, verificar_criterios, verificar_matriz_negativa, spotlessApply, catalogo_de_datos, generadores sin diff) + un PR a dev.
**Estado:** TODO

| ID | Fila origen | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|---|
| H1.M1 | l3l5 H1.S1.M5 | Destino por alias: `POST` con el alias en el cuerpo, homónimos → 422 `ALIAS_AMBIGUO`, GET viejo deprecado; consumidor migrado | alias repetido → 422 | `./gradlew :servicios:grupos:test --tests '*Alias*'` | HECHO (evidencia/H1-M1-alias.txt; supuesto a confirmar con Pablo: se cierra la parte de grupos con v2 POST + 422 AP-CU12-20 + v1 deprecada; el alias UNIQUE elegido por su titular NO se agrega al esquema (decisión de identidad abierta); fecha de retiro de la v1 a confirmar) |
| H1.M2 | l3l5 H1.S1.M8 | `moneda` junto a cada importe de `grupos`; retiro de `periodo.monto_recaudado` | INSERT sin moneda rechazado | generar_ddl + deriva + psql | HECHO (evidencia/H1-M2-aplicar.txt; supuesto a confirmar con Pablo: moneda NULL solo en filas de antes + disparador desde grupo.moneda + CHECK NOT VALID (patrón de reembolso/devolucion_comision); la baja física de periodo.monto_recaudado se separa en H1.S1.M17 de l3l5 por ser contraer sobre TEST) |
| H1.M3 | l3l5 H1.S2.M1 | Matriz de propiedad del recurso por endpoint | huecos de la matriz del lote bajan | verificar_matriz_negativa.py | TODO |
| H1.M4 | l3l5 H1.S2.M7 | Sorteo con entropías reveladas (compromiso-revelación) | sorteo verificable con entropía de participantes | test del dominio | TODO |
| H1.M5 | l3l5 H1.S2.M9 | Comisión: devolución con cuatro ojos, sin descuentos, sin marcado manual | autorizante del token, idempotente | webTest | TODO |
| H1.M6 | l3l5 H1.S2.M11 | `Idempotency-Key` en mutaciones de servicios de apoyo | mismo key dos veces → un efecto | webTest | TODO |
| H1.M7 | l3l5 H1.S2.M14 | Sello al ejecutarse una entrega y al disolverse | sello sin llamada manual | integrationTest | HECHO (evidencia/H1-M7-sello-entrega-disolucion.txt; supuesto a confirmar con Pablo: el sello por disolución se dispara con garantia.disolucion_cerrada (CU-67 cerrar), no con disolucion_calculada) |
| H1.M8 | l3l5 H1.S2.M12 | Propiedad de la cuenta publicitaria | anunciante B sobre campaña de A → 403 | webTest | TODO |
| H1.M9 | l3l5 H2.S1.M1 | Eliminar el organizador profesional (D25) | endpoints retirados | tests | TODO |
| H1.M10 | l3l5 H2.S1.M2 | Eliminar aprobaciones eliminables | — | tests | TODO |
| H1.M11 | l1 H1.S1.M16 | Particionar `webhook_pasarela` | partición vencida se suelta sin DELETE | psql | TODO |
| H1.M12 | l1 H2.S1.M3 | Retirar cuentas 9.x | base nueva sin 9.x | psql | TODO |
| H1.M13 | l2 H1.S2.M7 + dec3 H1.S1.M4 | Cifras de disolución/reemplazo de sus dueños | totales de sus dueños | webTest | TODO |
| H1.M14 | l2 H1.S2.M8 | Anexo L2 (token de servicio, cliente único) | — | — | TODO |
| H1.M15 | l3l5 H1.S1.M7 | Secreto de invitación fuera del path (apps/movil) | — | — | TODO |
| H1.M16 | l3l5 H3.S1.M4 | Pantalla de tarifario en el backoffice | cuatro estados | test + capturas | TODO |
