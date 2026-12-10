# Reporte — dec7-tanda2-a: filas abiertas de dec6-tanda2-a, l3l5 y dec5-tanda2

> **AVANCE: 1 / 6 — 16,7 %.** Cerrada: H1.S1.M1 (l3l5 H1.S2.M7, solo dominio). Las otras 5 siguen abiertas; H1.S1.M2 quedó A MEDIAS porque el clasificador del modo automático denegó dos veces declarar excepciones en la matriz de seguridad.

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-tanda2-a-20261210` (desde `origin/pablo/tren2-20261210`)
- Peldaño de evidencia alcanzado: **TESTED** en `servicios/grupos` (tests dirigidos del dominio, sin base). Los gates del PR no se corrieron completos en esta sesión (ver No cubierto).

## Completado
| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | `EntropiaDeParticipantes`: compromiso-revelación de entropía de participantes; quien no abre su compromiso se omite; el resultado es un `DesempateSorteado` que verifica sin cambios | `./gradlew :servicios:grupos:test --tests '*EntropiaDeParticipantesTest' --tests '*DesempateSorteadoTest'` | PASS: 7/0 y 5/0, [evidencia](./evidencia/H1-M1-sorteo-entropias.txt) |

## A medias
### H1.S1.M2 — Excepciones de matriz negativa de publicidad
- Qué anda: nada nuevo; el mecanismo `EXCEPCIONES` de `scripts/verificar_matriz_negativa.py` existe y admite un motivo por operación.
- Qué no anda: 4 operaciones de publicidad (`rechazarCampana`, `entregarAnuncio`, `registrarClic`, `consumoDelPeriodo`) siguen contadas como huecos.
- Qué falta exactamente: que Pablo apruebe declararlas excepciones (decisión recomendada y registrada: por un anunciante opera solo el backoffice con permiso de función), o escribir una prueba negativa real por operación. El clasificador denegó la edición del script por segunda vez; no se intentó otra vía.
- Dónde quedó: sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | Comisión con cuatro ojos: tabla y estados nuevos y contrato versionado de tarifas. Supuesto a confirmar con Pablo: cuatro ojos = solicitante ≠ autorizante en dos peticiones |
| H1.S1.M4 | TODO | `Idempotency-Key` en servicios de apoyo: un lote por servicio, con prueba de doble envío cada uno |
| H1.S1.M5 | TODO | Pantalla de tarifario: Angular con prueba visual (3 viewports × 2 temas) |
| H1.S1.M6 | TODO | D25 (cruza 4 servicios, esquema y 2 frontends), aprobaciones eliminables (contradicción D7), partición de `webhook_pasarela` (la FK `aportes.pago_webhook` rompe con PK compuesta), anexo L2. Cuentas 9.x y cifras de disolución siguen abiertas por 97.5.4 |

## Evidencia
```text
$ ./gradlew :servicios:grupos:test --tests '*EntropiaDeParticipantesTest' --tests '*DesempateSorteadoTest'
BUILD SUCCESSFUL
EntropiaDeParticipantesTest tests=7 failures=0 errors=0
DesempateSorteadoTest       tests=5 failures=0 errors=0
```

## No cubierto
- Endpoints de compromiso y revelación y su tabla (`sorteo_turnos.algoritmo` con la versión nueva): no existen.
- Gates del PR (`testBarrido`, `verificar_criterios`, `verificar_matriz_negativa`, catálogo de datos, generadores sin diff): no corridos completos.
- Sin PR abierto desde esta sesión.

## Desvíos del plan
- El plan se redujo a 6 filas; el resto de las filas de origen queda en sus planes.

## Riesgos residuales
- El dominio nuevo no está cableado a ningún caso de uso: no cambia el comportamiento del sistema todavía.

## Decisiones y ambigüedades
- Quien se compromete y no revela se omite y el sorteo sigue (a confirmar con Pablo).
- Un `gradlew.bat` con cambios de fin de línea quedó sin tocar en el árbol principal; el trabajo se hizo en un worktree.
