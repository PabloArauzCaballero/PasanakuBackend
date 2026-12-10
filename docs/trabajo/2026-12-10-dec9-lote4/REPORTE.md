> **AVANCE: 1 / 10 — 10,0 %.** (filas de este lote cerradas HECHO / filas del lote; `A MEDIAS` cuenta como no hecha)

# Reporte — dec9 lote4

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (solo apunta a las filas; viven en sus planes de origen) · Rama: `claude/dec9-lote4-20261210` (sobre `pablo/tren4-20261210`, fusionada con `origin/dev`)
- Peldaño de evidencia alcanzado: **TESTED** para H1.S1.M2 (pruebas dirigidas contra Postgres 16 real y doble del puerto hacia `grupos`; no hay prueba contra el proceso real de `grupos`). El resto de las filas queda en `UNKNOWN`/`DISCOVERED` (sin cambio de código).

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec5-correcciones-impares H1.S1.M2 | Matriz negativa de autorización 12 → 0 huecos. Los tres últimos eran un hueco BOLA real: `programarTarea`, `aprobarTarea` y `anotarEjecucion` de `organizador` dejaban a cualquier `ORGANIZADOR` operar la tarea de cualquier grupo; ahora `AdministradorDelGrupo` le pregunta a `grupos` (404 `AP-CU96-07` / 503 `AP-CU96-08`). `verificarSocioComercial` (publicidad) con prueba negativa real | `python3 scripts/verificar_matriz_negativa.py` · `./gradlew :servicios:organizador:{integrationTest,webTest,test}` · `:servicios:publicidad:webTest` | PASS · `evidencia/h1s1m2-matriz.txt`, `h1s1m2-junit.txt`, `regresion-postmerge.txt` |

## A medias

### dec5 H1.S1.M1 — datos de negocio leídos de su dueño
- Qué anda: puertos `SaldoDelPozoEnElMayor` y `DeudaConElFondo` con doble en tres niveles.
- Qué no anda: `diasMora`/`montoInvolucrado`/posiciones (garantia) y `deducciones` (entregas) siguen viniendo del cliente.
- Qué falta exactamente: endpoints dueños en aportes/nucleo-financiero, adaptadores HTTP reales y contrato nuevo que retira los campos (96.4). El de solvencia por grupo depende de la DECISION_REQUIRED de H1.S1.M16 (¿cuenta contable por grupo o libro auxiliar?).
- Dónde quedó: sin cambios de código; compila.

### dec5 H1.S1.M7 — entrega sin pasos humanos
- Qué anda: saga `EntregaAutomatica` hasta el fondeo.
- Qué no anda: autorización y emisión siguen siendo actos de operador (cuatro ojos + segundo factor).
- Qué falta exactamente: camino SISTEMA en `CU22`/`CU28`, encadenado, 410 en endpoints manuales, reescribir 40+ pruebas. No se hizo: retira un control de dinero (91.3.3) bajo un supuesto de dec7 aún sin confirmar por Pablo y pisa los archivos de `entregas` de H2.S1.M8 (70.4.2).
- Dónde quedó: sin cambios de código; compila.

### dec5 H1.S1.M30 — rachas / «Grupo perfecto»
- Qué anda: `RachaDePuntualidad`, `GrupoPerfecto` 9/9, `transparencia.logro_de_grupo`, `OtorgarGrupoPerfecto` contra doble.
- Qué no anda: nada lo dispara. Hallazgo nuevo: ningún código mueve un grupo a `FINALIZADO` ni cierra su último periodo (`grep` en `servicios/*/src/main` y `sql/`: solo lecturas), así que el «evento de cierre de ciclo» no tiene origen.
- Qué falta exactamente: decisión de negocio de qué es y cuándo cierra un ciclo (supuesto propuesto: ciclo 1 = vida del grupo, cierra al liquidarse el último periodo); en `grupos`, transición a `FINALIZADO` + evento `grupos.ciclo_cerrado` por outbox; adaptador real de `PeriodosDelCiclo`; consumidores en `transparencia` y `garantia` (CU-29, dinero, 91.6).
- Dónde quedó: sin cambios de código; compila.

### dec5 H1.S1.M34 — comisión como línea aparte del QR
- Qué anda: CU-30/CU-31 rechazan descuento y exención; asiento de comisión (D21).
- Qué no anda: la comisión no viaja como línea aparte; `exencion_comision`/`EXONERADO` siguen en el modelo.
- Qué falta exactamente: cliente `aportes→tarifas` (aportes hoy no lee tarifas), línea en la orden de cobro (modelo→DDL→jOOQ, contrato versionado) que cambia el monto del QR y la conciliación del webhook; contraer `exencion_comision` es expandir-migrar-contraer sobre tabla viva de TEST (acción destructiva, para Pablo con respaldo verificado).
- Dónde quedó: sin cambios de código; compila.

### cierre-tanda2 H1.S1.M4 y H1.S1.M5 — recuento de L3L5 / L4L6
- Qué anda: recuento vigente con `plan_status.py --path`: L3L5 26/34 (76,5 %), L4L6 28/30 (93,3 %).
- Qué no anda: L3L5 conserva 8 TODO (H1.S1.M7, M17, H1.S2.M1/M9/M11, H2.S1.M1/M2, H3.S1.M4); L4L6 conserva H1.S3.M9 y H1.S4.M4 (hardware/plataforma).
- Qué falta exactamente: que cada una cierre en su plan; no son filas de este lote.
- Dónde quedó: solo texto de las filas.

### testflight-ios H1.S6.M3 — iPhone abre sin cartel de bloqueo
- Qué anda: instalada (salida 0). Qué no anda: sin lanzar/confirmar. Qué falta: lanzar y mirar la pantalla. Dónde quedó: sin código.
- `TEST:` escrito en la fila: `xcrun devicectl device process launch …` + `screenshot` en la Mac de Pablo. Hardware físico: no se puede desde el contenedor.

### dec2-organizador H2.S1.M2 — retirar CU-90/91/92 de `docs/CasosDeUso`
- Qué anda: `organizador` 2.0.0 ya no los expone; `verificar_criterios.py` «Sin divergencias».
- Qué no anda: siguen en `docs/CasosDeUso` (moverlos rompe `verificar_boveda.py` mientras existan las tablas y R-ORG).
- Qué falta exactamente: DROP de las tablas de habilitación y retiro de R-ORG, que D25 no autoriza (acción destructiva, para Pablo, con respaldo restaurado).
- Dónde quedó: sin cambios.

### dec3-cierres H1.S1.M8 — intermitente de `invitacion.e2e`
- Qué anda: primer trace analizado. Qué no anda: causa sin demostrar; sin trace nuevo; no se arregla a ciegas (80.5.3).
- Qué falta exactamente: reproducir con trazas. `TEST:` escrito en la fila: `yarn playwright test invitacion.e2e --repeat-each=30 --workers=1 --trace on --retries=0` en el host.
- Dónde quedó: sin cambios.

## Pendiente

Ninguna fila del lote en `TODO` o `BLOQUEADO` sin triage; las abiertas están en «A medias» con su destrabe: decisión de Pablo (M30 definición de ciclo, M7 supuesto de dec7, M1/M16 cuenta por grupo), acción destructiva autorizada (M34 contracción, H2.S1.M2 DROP) y hardware/CI (H1.S6.M3, M8).

## Evidencia

Índice de `evidencia/`: `h1s1m2-matriz.txt` (matriz, `TOTAL con=303 huecos=0`), `h1s1m2-junit.txt` (5/5 `CUAdministradorDelGrupoTest` contra Postgres 16 real, 4/4 `AdministracionDelGrupoWebTest`, 5/5 `AdministracionPorHttpTest`, 4/4 `VerificacionDeSocioWebTest`), `gates-python.txt`, `gates-gradle.txt` (`spotlessApply testBarrido` BUILD SUCCESSFUL), `regresion-postmerge.txt`.

Gates corridos tras el merge con `origin/dev`: `verificar_matriz_negativa.py` (0 huecos), `verificar_criterios.py`, `verificar_boveda.py` («TODO OK»), `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` (rc 0): sin diff en generados; `spotlessApply` y `testBarrido` de todos los módulos: BUILD SUCCESSFUL.

### Seguridad (90.6) de H1.S1.M2
1. Amenaza: un usuario con el permiso `ORGANIZADOR` aprueba, ejecuta o programa tareas automatizadas (alguna sensible, p. ej. aplicar mora o ejecutar entrega) de un grupo que no administra (BOLA, 90.1.3).
2. Control: `organizador/aplicacion/AdministradorDelGrupo.java` + `AutomatizacionController` (llama al guardia antes del caso de uso); pregunta a `grupos` por `listarMisParticipaciones` (`AdministracionPorHttp`, con timeout y circuito; pacto `contratos/pactos/organizador-grupos-administracion-del-grupo.json`). Ajeno o inexistente = 404 `AP-CU96-07`; `grupos` caído = 503 `AP-CU96-08` (falla cerrado). Contrato `organizador` 2.2.0 (aditivo).
3. Test: `CUAdministradorDelGrupoTest.tareaDeOtroGrupo` y siguientes; `AdministracionDelGrupoWebTest`; `VerificacionDeSocioWebTest.socioAjeno`.
4. Resultado: ver `h1s1m2-junit.txt`.
5. Riesgo residual: sin prueba contra el proceso real de `grupos`; backoffice y sistema no se preguntan (igual que `garantia`); `programarTarea` no estaba en la matriz (la ruta no lleva `{id}`) y se cubrió igual por ser el mismo hueco.

## No cubierto

- El guardia no se ejercitó contra `grupos` real ni con Kong. `docker-compose.coolify.yml` (generado por `generar_compose.py --coolify`, lo exigía el CI) ahora pasa `URL_GRUPOS` a `organizador`; no se desplegó nada.
- Ninguna fila A MEDIAS cambió de código; sus estados salen de lectura y `grep`, no de ejecución.
- No se corrió la regresión de todos los módulos (solo `organizador`, `publicidad` y `testBarrido` global).

## Desvíos del plan

- Sin plan propio (regla 1 de la tanda); solo se editaron filas de planes de origen.
- Se agregó el mock de `PropiedadDeAnunciante` en `ResenasAjenasWebTest` y `RecursoAjenoDeResenasWebTest` (publicidad): estaban en rojo en `pablo/tren4-20261210` (`git show origin/pablo/tren4-20261210:…` → el controlador depende de `PropiedadDeAnunciante` y los tests no la mockean; clase `TEST_BUG`). Corrección mínima, sin debilitar aserciones.
- Se agregó el vínculo declarado de tres operaciones en `scripts/verificar_matriz_negativa.py` (solo vínculos; `EXCEPCIONES` intacto).

## Riesgos residuales y deuda

- `organizador` ahora depende de `grupos` en tiempo de ejecución para tres operaciones: si `grupos` cae, esas operaciones responden 503 (declarado).
- M30/M34/M7/M1 siguen sin código; ver sus bloqueos arriba.

## Decisiones y ambigüedades

- Supuesto a confirmar con Pablo: «administra el grupo» = `esOrganizador` en `grupos` (D25: el creador). A: Pablo.
- Supuesto propuesto a confirmar con Pablo (M30): ciclo = vida del grupo, cierra al liquidarse el último periodo.
- Pendiente de Pablo: supuesto de dec7 sobre actor SISTEMA en desembolso (M7); cuenta contable por grupo del fondo vs libro auxiliar (M16, impacta M1); DROP autorizado de tablas de habilitación (H2.S1.M2) y contracción de `exencion_comision` (M34).
