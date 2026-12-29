> **AVANCE: 13 / 18 — 72,2 %.** Lo dirigido está en verde; la integración completa, e2e, a11y e imágenes quedan para la CI de la unión.

# Reporte — Octava tanda: reversos, restituciones y arreglos que no se habían unido

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reversos-octava-20261228`
- Unida la séptima aprobada (`ed537ea0e`). Contrato `nucleo-financiero` 3.58.0, `aportes` 4.17.0.
- Peldaño de evidencia: `TESTED` en servidor y specs del backoffice; sin verificar en el navegador ni en la app.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Pedir un reverso y ver las devoluciones | integración `CU14*`, `CU19*`, `CU192*`; `webTest`; `test:front` | PASS |
| H2.S1.M1 | Esquema dos veces sobre base con semillas | `aplicar.sql`, `sembrar.sql`, `aplicar.sql` | sin diferencias de estructura |
| H2.S1.M2–M3 | Restitución entre dos personas; asumir la pérdida apagado | integración `CU245*` | 19/19 |
| H3.S1.M1 | Repetir una cuota pagada sin `grupos` | `CU21RepetirSinOtrosServiciosTest` | 3/3 |
| H3.S1.M2 | Formato de importes en Cumplimiento | `test:front` | PASS |
| H4.S1.M3 | Verificadores | `verificar_*.py`, `test_*.py` | 0 |
| H4.S2.M1–M4 | Séptima unida, listado de reembolsos con quién aprobó, compilación de `notificaciones`, archivo del backoffice | ver PLAN | PASS |

`CU19ListadoTest`: la prueba esperaba `EJECUTADO` al aprobar (ahora `APROBADO` hasta que confirma el libro) y, al
confirmar, el listado perdía quién aprobó. Corregido en `ReembolsosRepositorio`; rojo antes, verde después.

## A medias
### H2.S1.M4 — Pantalla de Restituciones
- Qué anda: specs de Vitest.
- Qué no anda: sin observar en navegador.
- Qué falta exactamente: `restituciones.e2e.ts` con capturas miradas.
- Dónde quedó: la rama, compila.

### H3.S1.M3 — Extracto en la app
- Qué anda: `dart analyze --fatal-infos` sin avisos.
- Qué no anda: sin observar.
- Qué falta exactamente: `flutter test test/billetera --dart-define=PAGOS_DE_PRUEBA=true` y captura.
- Dónde quedó: la rama.

### H4.S1.M1, M2, M4 — Cierre
- Qué anda: regeneración completa aplicada y commiteada; `testClasses`, `spotlessCheck`, `testBarrido`, `test`, `webTest` de `aportes`, `auditoria`, `nucleo-financiero`, `notificaciones`; `contractTest` de los tres primeros; lint, typecheck y `test:front` (2738/2738).
- Qué no anda: nada visto en rojo de lo que corrió.
- Qué falta exactamente: segunda corrida de `regenerar.sh` en 0; integración completa por servicio; `test:a11y` (cortada a pedido del cierre).
- Dónde quedó: la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asumir una pérdida | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide; Contabilidad define las tres cuentas de CU-245 |

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt), [pruebas-2026-12-29.txt](./evidencia/pruebas-2026-12-29.txt) y
[pruebas-cierre.txt](./evidencia/pruebas-cierre.txt). Artifact de capturas: ninguno, no se tomaron.

## No cubierto
Docker y Kafka (no se levanta Docker en la Mac; `CU80AvisosDelExpedienteKafkaTest` no corrió), integración completa,
`test:a11y`, `flutter test`, e2e, capturas, retiro de cada arreglo, evidencia de dinero 91.6 y sección de seguridad 90.6.

## Desvíos del plan
La integración corrió contra una PostgreSQL local (`ComoElServicio` y `pesado-db.sh`) y no contra el contenedor.

## Riesgos residuales
- Permisos: pedir un reverso exige `REVERSO_SOLICITAR` (semillas y menú cambian); quien solo autoriza ya no pide.
- Despliegue: el esquema de CU-245 (`acto_de_restitucion`, `cuota_de_restitucion`, reglas) va antes que el servicio.
- Variables nuevas en `docker-compose.coolify.yml`: seis `CUENTA_LOGICA_RESTITUCION_*` (vacías, sin decisión) y
  `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` (`false`).

## Decisiones y ambigüedades
- Pedir un reverso exige solo `REVERSO_SOLICITAR`; quien autoriza ya no pide. A confirmar en la revisión.
- Lo recuperado resta en los indicadores el día en que se asienta; el día original no cambia.
- `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` queda apagado. A confirmar con el dueño.
