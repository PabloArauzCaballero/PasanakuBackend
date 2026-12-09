> **AVANCE: 8 / 12 — 66,7 %.** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec3-cierres/PLAN.md`). Las 4 restantes están A MEDIAS con causa: vacíos por pantalla (contenido), organizador (orden contraer→retirar), pausa del piloto (decisión CU-69 de Pablo) e intermitente de CI (sin demostrar).

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-cierres-20261209` (desde `origin/dev`, con `origin/dev` mergeado sin rebase)
- Peldaño de evidencia, por área: tests dirigidos sobre `dev` (cumplimiento, transparencia, grupos, identidad, nucleo-financiero) `TESTED` · portal del socio (7 E2E) y recorrido de 56 rutas del backoffice contra el stack local real `VERIFIED_FUNCTIONAL_ONLY` (sin prueba visual por viewport/tema) · no es `REGRESSION_VERIFIED` en ninguna área: no se corrió regresión de módulo.
- Avance de los 10 planes tocados (fórmula HECHO/total): recorridos 7/9 (era 5/9) · cierre-tanda2 1/5 · produccion-beta 6/8 · organizador 7/9 · impl3-decisiones-producto 12/13 (era 10/12; una fila nueva) · impl-backoffice-viejos 3/4 (era 2/4) · kong-capturas 83/99 · correcciones-resto 3/4 · portal-socios-e2e-test 8/8 (era 7/8) · deep-link-intermitente 15/16.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `POST /cumplimiento/comites/sesiones` (D17 no aplica; #788 ya en `dev`) | `./gradlew :servicios:cumplimiento:webTest --tests '*SesionDeComiteWebTest*' --no-daemon -q` | PASS rc=0, 6/6 · `2026-12-08-impl-backoffice-viejos/evidencia/H1S1M3-sesionar-comite.txt` |
| H1.S1.M2 | Paso 2 de la contracción de tablas (D12) declarado con la lectura viva | `grep -rn cesion_derecho servicios/*/src/main --include=*.java` | PASS · solo `entregas/.../CesionRepositorio.java:22` |
| H1.S1.M3 | Repositorio de agregados de reputación contra Postgres real (D10) | `./gradlew :servicios:transparencia:integrationTest --tests '*AgregadosRepositorioTest*'` | PASS rc=0, 6/6 · `2026-12-08-impl3-decisiones-producto/evidencia/H1-integracion-repositorio.txt` (el plan decía 7 casos; el archivo tiene 6) |
| H1.S1.M5 | Recuento de tanda2 L1/L2/L3L5/L4L6 en las 4 filas | `plan_status.py` por plan | 15/20 · 22/27 · 17/30 · 21/30; las filas origen siguen A MEDIAS (TEST, respaldo o decisión de contabilidad) |
| H1.S1.M9 | Importación del portal con almacén S3 real (portal-socios H2.S1.M3, recorridos H2.S2.M2) | `yarn playwright test -c playwright.local-env.config.ts e2e-test/perfil-productos-importacion e2e-test/retiro-con-segundo-factor` | PASS 7/7 · `2026-12-07-portal-socios-e2e-test/evidencia/H2S1M3-importacion-local-real.txt` (+ listado del bucket) |
| H1.S1.M10 | Sesión real local y recorrido de las 56 rutas estáticas del backoffice (recorridos H2.S3.M1) | `yarn playwright test -c playwright.real.config.ts recorrido-de-rutas` (×4 operadores) | PASS · 45 limpias, 11 sin acceso, 0 con error · `2026-12-09-dec2-recorridos/evidencia/H2S3M1-matriz-de-rutas.md` |
| H1.S1.M11 | Carril A H7.S4.M1 (D7) y H7.S5.M1 (D9) sobre `dev` con #792 dentro | `./gradlew --continue :servicios:grupos:integrationTest --tests '*CU68Escalamiento*' :servicios:grupos:webTest --tests '*GruposBandejaWebTest*' :servicios:identidad:integrationTest --tests '*CU134*' :servicios:nucleo-financiero:integrationTest --tests '*CU15Test*'` | PASS rc=0 · 4/4, 10/10, 3/3+8/8+…, 11/11 · `2026-10-16-backoffice-carril-a/evidencia/cierre-2026-12-09/` |
| H1.S1.M12 | Gates | `python3 scripts/verificar_criterios.py` → «Sin divergencias»; `generar_ddl.py`, `catalogo_de_datos.py --escribir`, `inyectar_metadata.py`, `matriz_de_pruebas.py` rc=0 sin diff; `./gradlew spotlessApply testBarrido generateOpenApiClients --no-parallel --no-build-cache -q` rc=0 sin diff; `yarn --cwd apps/backoffice lint` OK | PASS |

## A medias
### H1.S1.M4 — Vacíos por pantalla (impl-backoffice-viejos H1.S1.M2)
- Qué anda: `ap-listado` ya no deja el vacío mudo (deduce el porqué por motivo) y su spec pasa.
- Qué no anda: la deducción es genérica y `sinDatos` no ofrece qué hacer; los ~49 sitios no tienen un porqué propio.
- Qué falta exactamente: redactar porqué y acción de cada pantalla (contenido de producto) y un spec que recorra las rutas.
- Dónde quedó: solo documentación.
### H1.S1.M6 — Organizador (H2.S1.M2, H4.S1.M2)
- Qué anda: nada nuevo en código; triage escrito en el plan origen.
- Qué no anda: los CU-90/91/92 siguen en el servicio y en `docs/CasosDeUso`.
- Qué falta exactamente: contracción con backup restaurado + decisión sobre `publicidad` y CU-93 (D25 no lo nombra) → contrato `organizador` v2 → retirar casos de uso → retirar los documentos.
- Dónde quedó: solo documentación.
### H1.S1.M7 — Producción beta (H2.S1.M3)
- Qué anda: con el stack integrado, `grupos` e `identidad` arrancan con los topes en 0 y los conteos (grupos 3, cupos 12, obligaciones 19, asientos 25, usuarios 25) no cambian (`2026-12-09-dec2-produccion-beta/evidencia/H2.S1.M3-pausa-integrada-local.txt`).
- Qué no anda: no se ejercitó el rechazo de una alta contra el servicio vivo ni pagos en marcha durante la pausa.
- Qué falta exactamente: decisión de Pablo sobre si «pausar» debe frenar CU-69 (DECISION_REQUIRED); correr un alta con correo verificado contra el stack.
- Dónde quedó: solo documentación. **H3.S1.M1 (firma de parámetros D32) no se tocó: es de Pablo.**
### H1.S1.M8 — Intermitente de `invitacion.e2e.ts` (kong H6.S1.M10)
- Qué anda: primer trace real (artifact de la corrida de CI 48196672466) analizado: falla la primera captura (móvil/light) justo después de `setViewportSize` + `evaluate(data-theme)`; `evidencia/H6.S1.M10-3-trace-ci-2026-12-09.txt`.
- Qué no anda: la causa no está demostrada (una sola ocurrencia, no reproducible en local); no se aplicó arreglo especulativo.
- Qué falta exactamente: `--repeat-each=50` en un job manual de CI con y sin barrera de dos `requestAnimationFrame` y comparar tasas. **H1.S3.M5 (ticket a GitHub y reclonado) no se tocó: es de Pablo.**
- Dónde quedó: solo documentación.
### correcciones-resto H1.S1.M4 — stack local con healthchecks
- Qué anda: los 17 servicios de negocio con JAR responden readiness UP sobre Postgres 16, Kafka y MinIO real (`h0s1m2-stack-local-jars-2026-12-09-dec3.txt`).
- Qué no anda: la fila pide `docker compose ps`; las 17 imágenes no se construyeron y la imagen de MinIO del compose (`quay.io`) no se alcanza.
- Qué falta exactamente: `docker compose … --profile todo up -d --build --wait` en una máquina con `quay.io` y ≥ 15 GB libres.
- Dónde quedó: solo documentación.
### recorridos H2.S1.M2 y H2.S4.M1
- H2.S1.M2: sigue A MEDIAS (ningún operador sembrado con COMERCIAL: 422 AP-CU08-10; sin Prometheus local). H2.S4.M1: triage escrito; 60 filas de campania, alta-atlas, acceso-por-correo, backoffice-como-atlas y portar-atlas NO revisadas.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| 2026-09-28-testflight-ios | TODO (no tocado, por pedido) | iPhone de Pablo |
| deep-link H3.S1.M2 | A MEDIAS | iPhone real de Pablo |
| produccion-beta H3.S1.M1 | A MEDIAS | firma de Pablo (D32) |
| kong H1.S3.M5 | A MEDIAS | Pablo: ticket en support.github.com y reclonado |
| impl3 H3.S1.M5 (fila nueva) | A MEDIAS | conteo de filas vivas en TEST con respaldo restaurado |
| carril-a H7.S5.M2 (fila nueva) | A MEDIAS | inventario exhaustivo de lecturas sensibles |

## Evidencia
Salidas literales en las carpetas `evidencia/` citadas arriba. Capturas y trazas de Playwright quedan en `.playwright/` (no versionadas, efímeras); las capturas del portal y del backoffice no se inspeccionaron esta sesión (no se tomaron: ver No cubierto).

## No cubierto
- Prueba visual (3 viewports × 2 temas × estados) del portal y del backoffice: el recorrido verificó HTTP, consola y encabezado, no el aspecto → `VERIFIED_FUNCTIONAL_ONLY`.
- 11 rutas del backoffice sin operador con permiso (compras, presupuesto, publicidad×8, tablero/comercial).
- Gateway Kong: el proxy fue por prefijo (declarado). Móvil/Flutter: no hay SDK en el contenedor.
- Imágenes de servicio y `docker compose ps`; la imagen oficial de MinIO (se usó `bitnamilegacy/minio`, MinIO real de otra distribución).
- Regresión de módulo y E2E contra TEST.

## Desvíos del plan
- Se sumaron H1.S1.M10 y H1.S1.M11 (recorrido de rutas y carril A) porque la lista de H2.S4.M1 de recorridos las incluía y el stack ya estaba arriba (regla 20.6.6).
- `gradlew.bat` tenía un cambio solo de fin de línea en el árbol inicial: quedó guardado en `git stash` (no se perdió ni se commiteó).

## Riesgos residuales y deuda
- Los clientes Angular (`clientes/angular/*`, gitignorados) pueden quedar viejos si Gradle los da por actuales: hizo falta `--rerun-tasks` (documentado en `ensayo/README.md`).
- Los scripts del ensayo quedan en `2026-12-09-dec3-cierres/ensayo/`; `lanzar.py` de EJEC-4 no se modificó (se envuelve).
- La base de dev siembra un correo de operador con aspecto de personal; no se copió a ningún reporte, pero conviene revisarlo (regla 97.6).

## Decisiones y ambigüedades
- Se decidió dejar `H6.S1.M10` sin arreglo hasta tener la tasa medida en CI (a Pablo/equipo de CI para autorizar el job manual).
- H7.S5.M1 se cerró citando D9, y se abrió H7.S5.M2 para el inventario exhaustivo (a confirmar con Cumplimiento).
- Ninguna fila de negocio se resolvió por conveniencia; CU-69 y CU-93 quedan como `DECISION_REQUIRED` para Pablo.
