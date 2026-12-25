# Plan — Correcciones, hitos pares (rama dec5-correcciones-pares)

- Fecha: 2026-12-10 · Repo: monorepo · Predecesores: `2026-12-09-dec4-correcciones`, `2026-12-09-dec2-organizador`, `2026-11-21-plan-correcciones`
- Resultado observable: el servicio `organizador` ya no ofrece postulación, habilitación, contrato ni evaluación (CU-90/91/92): esas rutas no existen (404) y nada las consume; CU-93 (sanción y apelación), CU-95/96 y el estado para servicios siguen vivos. Cualquier otra fila par abierta queda con su estado real y las cuatro respuestas.
- Kill-test: `grep -rn 'postularOrganizador\|emitirContrato\|evaluarDesempeno\|aceptarHabilitacionBasica' servicios/ --include=*.java --include=*.yaml` devuelve resultados fuera de pruebas que afirmen la ausencia.

## Alcance
- IN: filas abiertas de hitos pares del plan de correcciones: H2.S1.M3, M5, M6, M8, M9 (H4 no tiene filas propias, remite a anexos; no existe H6). Se ejecuta M6.
- OUT: `DROP COLUMN` / `CONTRAER_*` en TEST/producción con respaldo (Pablo, 97.3.6), consulta de asientos 9.x en TEST, H3 entero (sesión de hitos impares), reescritura de `publicidad` (ver ambigüedades).
- Ambigüedades registradas: (1) D25 no dice qué pasa con CU-93 ni con `publicidad`. Supuesto tomado (recomendación del plan dec4, instrucción de la sesión: opción recomendada): conservar CU-93 por la regla 91.4.3, retirar CU-90/91/92, conservar `consultarEstadoDeOrganizador` para `publicidad` y las filas históricas; confirmar con Pablo. (2) Cuenta lógica del recargo por mora (`RESERVA_RESPALDO`): sigue DECISION_REQUIRED a contabilidad/Pablo y depende de H3.S3.M4.

## H1 — Retiro de CU-90/91/92 (H2.S1.M6, D25)
**CA:** Dado el sistema, cuando se busca una ruta para postularse, habilitarse, firmar contrato de organizador o evaluar desempeño, entonces no existe (404), ningún servicio la llama y CU-93/95/96 siguen funcionando.
**DoD:** `./gradlew :servicios:organizador:test :servicios:organizador:webTest :servicios:organizador:integrationTest :servicios:identidad:test :servicios:identidad:webTest` en verde + gates de la sesión.
**Estado:** HECHO

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `organizador` 2.0.0: retirar del contrato y del código CU-90/91/92 (controladores, casos de uso, repositorios sin uso, pruebas) y probar la ausencia (404 sin invocar casos de uso) | Las 17 operaciones de CU-90/91/92 no están en `organizador.yaml`; CU-93/95/96 y estado siguen | `./gradlew :servicios:organizador:test :servicios:organizador:webTest :servicios:organizador:integrationTest` rc=0 | HECHO: contrato 2.0.0 y código retirados; test 15, webTest 62, integrationTest 53, 0 fallos (`evidencia/h1s1m1-organizador.txt`) |
| H1.S1.M2 | `identidad`: retirar el camino que firma el contrato de organizador (`ActivarRolOrganizador`, `OrganizadorPorHttp.firmar`) que llamaba a lo retirado | Ninguna clase de `identidad` llama a `organizador` para habilitar | `./gradlew :servicios:identidad:test :servicios:identidad:webTest` rc=0 | HECHO: identidad 2.0.0; test 217, webTest 204, integrationTest 352, 0 fallos (`evidencia/h1s1m2-identidad.txt`) |
| H1.S1.M3 | Regenerar clientes, gateway, postman, catálogos y correr los gates | Generadores sin diff residual; gates rc=0 | `generateOpenApiClients`, `generar_gateway.py`, `generar_postman.py`, `catalogo_de_datos.py --escribir`, `verificar_matriz_negativa.py`, `verificar_criterios.py`, `spotlessApply`, `testBarrido` | HECHO: generadores sin diff residual y gates rc=0; matriz negativa 104→98 (`evidencia/h1s1m3-gates.txt`) |
| H1.S1.M5 | `grupos`: retirar el cliente muerto hacia `organizador` (llamaba por ruta a lo retirado; solo lo usaban pruebas) | Ni el puerto ni `HechosPorHttp` tienen métodos de organizador | `./gradlew :servicios:grupos:test :servicios:grupos:webTest :servicios:grupos:integrationTest` rc=0 | HECHO: test 146, webTest 193, integrationTest 391, 0 fallos (`evidencia/h1s1m5-grupos-cliente-muerto.txt`) |
| H1.S1.M4 | Actualizar ADR-072 y el plan maestro con lo que quedó y lo que falta | Plan maestro y ADR dicen la verdad | `python3 .claude/hooks/plan_status.py` | HECHO: ADR-072 y plan maestro actualizados (`plan_status.py`: 23/71) |

## H2 — Filas pares restantes (H2.S1.M3, M5, M8, M9)
**CA:** cada una conserva su estado real, con la razón y quién lo destraba.
**DoD:** lectura de código con `grep` citado en el reporte.
**Estado:** HECHO

### H2.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reconfirmar por `grep` que M3/M9 (cuenta 9.x, `FONDO_GARANTIA`, `monto_cubierto_garantia`) siguen sin poder retirarse sin romper el recargo por mora vivo, y M8 sin su camino de F3 | Hay evidencia de uso vivo | `grep -rn 'DestinoDelCobro.FONDO_GARANTIA' servicios/ --include=*.java` | HECHO: M3/M9 no se pueden retirar sin tocar `garantia`, `entregas` y `nucleo-financiero` a la vez, y es la pieza de H3.S3.M4 (otra sesión); las filas siguen abiertas con la razón escrita en el plan maestro (`evidencia/h2s1m1-uso-vivo.txt`) |
