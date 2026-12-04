# Inventario de brechas — antes de TestFlight 4 (2026-12-04)

Catálogo de lo que falta o falla, con origen, severidad, dueño del arreglo y dónde se cierra. Severidad:
**B** (bloquea el build), **A** (alta: rompe un flujo del ciclo central), **M** (media), **Bj** (baja).
Las severidades las asignó la orquestadora con los reportes de Pablo y la evidencia disponible; las revisoras pueden subirlas.

| ID | Área | Brecha | Origen / evidencia | Sev. | Se cierra en | Estado |
|---|---|---|---|---|---|---|
| BR-01 | Dinero · recarga | «Simular pago» del QR de recarga no acredita | reporte de Pablo en TestFlight 3 | B | H1 · CORR-A | EN CURSO |
| BR-02 | Dinero · cobro | No hay cuenta de cobro fija en el perfil: se escribe en cada cobro, sin validación ni enmascarado | reporte de Pablo; `pantallas/pasanaku/cobro/*` | A | H2 · CORR-A | EN CURSO |
| BR-03 | Dinero · cobro | Cambio de cuenta sin periodo de enfriamiento visible (regla 91.3.3) | regla 91.3.3; decisión D3 | A | H2 · CORR-A | EN CURSO |
| BR-04 | Grupos | El mercado de turnos (traspaso o subasta, CU-64) no se ve desde el grupo | reporte de Pablo; existe en `pantalla_traspaso*.dart` | A | H3 · CORR-C | EN CURSO |
| BR-05 | Aliados | No hay tienda de aliados en el celular, aunque el backend `publicidad` tiene socios, campañas y publicaciones | reporte de Pablo; `openapi/publicidad.yaml` | A | H3 · CORR-C | EN CURSO |
| BR-06 | Aliados · dinero | Pagar con el saldo en la tienda: no se sabe si existe el contrato de compra o canje con débito de saldo | A5 del PLAN | M (decisión) | H3 · CORR-C → Pablo | ABIERTA |
| BR-07 | Alta | El alta se traba con «Tu sesión se cerró» y no deja continuar | reporte de Pablo en TestFlight 3; `avisos_de_sesion.dart`, `cliente.dart:129/137` | B | H4 · CORR-B | EN CURSO |
| BR-08 | Alta · cámara | La vista previa de la cámara tiene demasiado zoom | reporte de Pablo | A | H5 · CORR-B | EN CURSO |
| BR-09 | Alta · contraseña | No se pide repetir la contraseña ni se puede ver lo escrito en los dos campos | reporte de Pablo | A | H6 · CORR-B | EN CURSO |
| BR-10 | Alta · diseño | El alta «tiene que verse muchísimo mejor» | reporte de Pablo | M | H6 · CORR-B | EN CURSO |
| BR-11 | Web | La web es la columna del celular estirada: sin shell de escritorio ni composición propia | reporte de Pablo; app web en `app.aportaya…` | A | H7 · CORR-D (ciclo central) | EN CURSO |
| BR-12 | Web | Pantallas fuera del ciclo central sin adaptar a escritorio | decisión D2 | M | build siguiente | PENDIENTE |
| BR-13 | Plan MVP | H2.S1.M22 (importes con moneda): la última revisión (REV-7, 7.ª pasada) dio FAIL por R7-35 | `docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/concilia-plan.txt` | M | 8.ª pasada de REV-7 | PENDIENTE |
| BR-14 | Pruebas | Intermitente `grupos CU64TitularYAcuerdoTest.mismoAcuerdoEnParalelo` | PLAN MVP H3.S3.M6 | M | sesión aparte | PENDIENTE |
| BR-15 | Pruebas | Intermitente `nucleo-financiero CU11ServidorRealTest.corteAntesDeLlegar` | PLAN MVP H3.S3.M9 | M | sesión aparte | PENDIENTE |
| BR-16 | Pruebas | Intermitente `ArranqueRateLimitGatewayTest` (gateway viejo) | aviso de la sesión de Kong | Bj | lo retira el lote B de Kong | AJENA |
| BR-17 | TEST · infraestructura | Tras un reinicio del VPS, `aportaya-postgres` puede no volver: un contenedor de Coolify le toma la IP fija 172.28.0.10 | incidente del 2026-12-03 (REPORTE MVP) | A | reserva de IP u orden de arranque | PENDIENTE (infra) |
| BR-18 | TEST · pruebas | No hay código fijo de correo ni segundo factor de prueba: para probar el alta hace falta un buzón real | `despliegue/TEST.md:87`; `VerificacionCorreoRepositorio.java:91` | M (decisión) | decisión de Pablo (P2) | ABIERTA |
| BR-19 | Herramientas | `plan_status.py` cuenta como TODO una fila HECHO que dice «TODO OK» en su DoD | conciliación del 2026-12-04 | Bj | arreglo de `.claude/hooks/plan_status.py` | PENDIENTE |
| BR-20 | Verificación | Las pantallas del ciclo se aprobaron contra simulado y dobles: falta recorrerlas en un teléfono contra TEST | REV-3; PR #586 | A | prueba de Pablo en TestFlight 4 | PENDIENTE |
| BR-21 | Orquestación | La cuenta actual de Claude no tiene el entorno de nube «Pasanaku»: las ejecutoras corren en la Mac | `environment_not_found` al crear la tarea | M | crear el entorno en esta cuenta o volver a la anterior | ABIERTA |
| BR-22 | Pruebas · iOS | «Release iOS (macOS)» falla intermitente en `deep_link_test 02` («Invitación al grupo»): rojo en #580, #586, #589 y #591, verde en #587 | `gh pr checks` de esos PR (2026-12-04) | M | dueño del e2e de iOS; no bloquea los merges, como en #578 y #580 | PENDIENTE |
| BR-23 | Seguridad · dependencias | GHSA-549f-4rpc-3rw9 (spring-web 6.2.19) ponía en rojo OSV-Scanner en `dev` | aviso nuevo del 2026-12-04 | M | #592: no aplica (API JSON sin vistas); barrido + excepción hasta 2026-12-21 | HECHO (en `dev` `f9d5a5977`) |

## Cómo se ejecuta

1. **Orquestadora** (esta sesión): plan, inventario, reparto de lotes disjuntos y avisos a Pablo.
2. **Ejecutoras** (4 en paralelo en la Mac, cada una en su worktree): CORR-A (BR-01..03), CORR-B (BR-07..10), CORR-C (BR-04..06), CORR-D (BR-11). Cada una abre su PR a `dev` sin mergear.
3. **Revisoras ultraestrictas** (una por PR, sin haber escrito el código): reproducen el reporte de Pablo, buscan los caminos rotos y dan PASS o FAIL con hallazgos clasificados. Un FAIL vuelve a la ejecutora.
4. **Mergeadora**: con el PASS de la revisora y el CI en verde, mergea a `dev`, promueve a `test` desde una rama fija, sincroniza el espejo y avisa a la sesión de Kong.
5. **Build**: TestFlight 4 desde `origin/test` cuando BR-01..BR-11 estén cerrados o declarados fuera del build.
