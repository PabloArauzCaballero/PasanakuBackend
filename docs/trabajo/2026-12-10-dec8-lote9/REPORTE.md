> **AVANCE: 0 / 14 — 0,0 %.** (filas de mi lote que pasaron a HECHO; las 14 siguen A MEDIAS con su causa. Hubo avance real sin cambio de estado: matriz negativa de 67 a 2 huecos y 2 suites Flutter que no cargaban ahora pasan.)

# Reporte — dec8 lote9

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec8-lote9-20261210` (desde `origin/pablo/tren3-20261210`)
- Peldaño de evidencia alcanzado: `TESTED` en lo tocado (pruebas dirigidas contra PostgreSQL 16 real y Flutter 3.44.8 en Linux). Ninguna fila llegó a `VERIFIED`.
- Gates corridos en esta rama (peldaño de gates, no de comportamiento): `testBarrido` BUILD SUCCESSFUL; `verificar_criterios.py` «Sin divergencias»; `verificar_matriz_negativa.py` TOTAL con=287 huecos=2; `verificar_boveda.py` TODO OK; `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` sin diff; `spotlessApply` sin cambios pendientes.

## Completado
Ninguna fila de mi lista pasó a HECHO. Lo que sí quedó demostrado (aporta a las filas de abajo):

| Qué se logró | Comando | Resultado |
|---|---|---|
| 5 pruebas de actor ajeno de reseñas y sugerencias (calificar, responder, denunciar, listar, sugerir) | `./gradlew :servicios:publicidad:integrationTest --tests '*CU141CU142ActorAjenoTest'` | 5/5 · `evidencia/m9-publicidad-resenas-junit.xml` |
| Reseñas del portal con un socio ajeno → 404 | `... --tests '*CU150AnaliticaDelSocioTest'` | 6/6 · `evidencia/m9-cu150-junit.xml` |
| Subir documento de socio desde el portal de otro socio (403), canjear invitación de otro grupo (422 AP-CU69-05) y descargar exportación ajena (AP-CU58-05) | `:servicios:{publicidad,grupos,auditoria}:webTest --tests` de los tres | 6/6, 4/4, 7/7 · `evidencia/*WebTest.xml` |
| Dos suites del alta Flutter que no cargaban (`fotos_de_identidad`, `estructura_del_alta`) pasan; `test/identidad` completo | `flutter test test/identidad` (Flutter 3.44.8, tokens y clientes Dart generados) | 228/228 · `evidencia/atlas-flutter-identidad.txt`; `flutter analyze`: No issues found |

## A medias
### dec7-corrimp-a H1.S1.M9 — matriz negativa
- Qué anda: 285→287 con prueba; huecos de 12 a 2 (el resto de los 67 del reporte original ya lo habían cerrado otras sesiones); tope bajado.
- Qué no anda: `aprobarTarea` y `anotarEjecucion` (organizador). Hallazgo `PRODUCT_BUG` preexistente: `CU96EjecutarTarea.aprobar/anotarEjecucion` (`servicios/organizador/.../CU96EjecutarTarea.java`) no comprueban que quien actúa organice el grupo de la tarea; cualquier titular del permiso ORGANIZADOR opera tareas de cualquier grupo. Un test negativo real fallaría hoy.
- Qué falta exactamente: decidir si se corrige o si se espera la contracción de `servicios/organizador` (D25); si se corrige, leer el organizador del grupo desde `grupos` (contrato nuevo, doble en tres niveles) y escribir el test.
- Dónde quedó: rama `claude/dec8-lote9-20261210`, compila, pruebas en verde.
### dec7-corrimp-a H1.S1.M4 (entrega sin pasos humanos), M6 (pago automático), M8 (campos del cliente)
- Qué anda: nada nuevo; decisiones recomendadas ya registradas en las filas de origen.
- Qué no anda: sin cambio. Qué falta exactamente: lo descrito en cada fila (actor SISTEMA y 40+ pruebas; preferencia en modelo→DDL→bóveda→jOOQ + endpoint + trabajo ShedLock + puerto de saldo; adaptadores reales y contratos versionados). Dónde quedó: sin código. No se hizo por tamaño: cada una cruza servicios y generadores y no cabía con DoD real en esta sesión. No es decisión de negocio ni bloqueo ajeno: es trabajo pendiente.
### cierre-tanda2 H1.S1.M2–M5, dec3-cierres-2 H1.S1.M3–M4
- Qué anda: re-triage con cifras vigentes (`plan_status.py`): L1 17/21, L2 25/27, L3L5 25/34, L4L6 28/30.
- Qué no anda / falta: lo abierto exige TEST, DROP/contracción con respaldo, decisión de Pablo o valores sin fuente (97.5.4). Dónde quedó: solo notas en los planes.
### dec7-atlas H1.S1.M3 y M4
- Qué anda: M3 ya no está bloqueada por entorno (ver Completado).
- Qué no anda: cámara, escáner y prueba de vida reales (hardware); H6.S3.M8 gama media; H2.S2.M2 stack de 8 servicios + `ng serve`; H3.S3.M1 servicio `kyc` y almacén de objetos.
- Qué falta: dispositivo con cámara; stack completo.
- Dónde quedó: solo notas de plan y evidencia.
### dec3-endurecimiento-2 H2.S1.M2 y dec6-endurecimiento H2.S1.M1
- Qué anda: revisión de los 6 fallos de CI de hoy: ninguno es `invitacion.e2e.ts:71`.
- Qué no anda / falta: un trace de CI con el síntoma; el stack completo (Kong, kyc, MinIO, Prometheus) para las filas H14/H12/H16, con el arnés obsoleto por ADR-055/056.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Las 14 filas de arriba | A MEDIAS | ver cada una |

## Evidencia
```text
verificar_matriz_negativa.py -> TOTAL con=287 huecos=2
CU141CU142ActorAjenoTest 5/5 · CU150AnaliticaDelSocioTest 6/6 · DocumentoDeSocioWebTest 6 · CU69CanjeOrdenWebTest 4 · ReportesControllerWebTest 7 (0 fallos)
flutter test test/identidad -> +228: All tests passed!   flutter analyze -> No issues found!
```
Detalle en `evidencia/`. `atlas-flutter-test-completo.txt`: la corrida completa de `flutter test` se cortó por mi timeout de 330 s; no es evidencia de nada.

## No cubierto
Nada de punta a punta ni con servicio apagado (98.8). Las pruebas web de auditoría, grupos y publicidad mockean el caso de uso (cubren la traducción HTTP); el rechazo real contra la base de CU-58 y CU-69 ya lo prueban `AutorizacionNegativaTest` y `CU69InvitarAjenoTest`. Sin prueba visual. Sin regresión completa de Flutter.

## Desvíos del plan
Ninguno de alcance. No se creó plan ni filas nuevas (solo este PLAN de una línea).

## Riesgos residuales
Hueco de autorización en CU-96 (arriba). Un `Dockerd` y un contenedor Postgres quedaron para las pruebas y se bajan al cerrar.

## Decisiones y ambigüedades
- Las dos pruebas nuevas de «recurso ajeno» sobre rutas de backoffice (subir documento de socio) tratan como «ajeno» al titular del portal de otro socio (403 por permiso). Supuesto a confirmar con Pablo.
