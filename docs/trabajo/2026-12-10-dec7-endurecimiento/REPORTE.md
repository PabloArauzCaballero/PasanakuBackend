> **AVANCE: 4 / 7 — 57,1 %.**

# Reporte — Dec7: endurecimiento, filas abiertas

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-endurecimiento-20261210` (desde `origin/pablo/tren2-20261210`, con `origin/dev` mergeado)
- Peldaño de evidencia alcanzado: TESTED en simulado y backoffice (spec dirigido); VERIFIED_FUNCTIONAL_ONLY en la aceptación mock (sin inspección visual en este turno). Ninguna fila de origen cerró.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M4 | e2e de invitación (`invitacion.e2e.ts:71`) no reproduce el síntoma | `npx playwright test pruebas/e2e/invitacion.e2e.ts --repeat-each 50 --workers 1` | 250 passed, `evidencia/H1.S1.M4-repeat.txt` (no reproducible; sin causa) |
| H1.S1.M5 | PRODUCT_BUG: el generador del simulado emitía un 410 con forma equivocada para problem+json (`transparencia/publicarResena`) | `npx vitest run` en `packages/simulado` | 536/536 (antes 535/536), `evidencia/H1.S1.M5-simulado.txt` |
| H1.S1.M6 | PRODUCT_BUG de accesibilidad: el botón del menú de cuenta no tenía nombre accesible en móvil (axe `button-name`, crítico) | `ng test … menu-de-usuario.spec.ts` | 1/1, `evidencia/H1.S1.M6-spec.txt` |
| H2.S1.M1 | Gates | ver `evidencia/H2-*.txt` | testBarrido rc=0, criterios rc=0, matriz negativa rc=0, catálogo sin diff, spotless rc=0 |

## A medias
### H1.S1.M1 — entrega simulada, modo frontend (H14.S1.M5)
- Qué anda: 16 de 18 pasos PASS (`evidencia/entrega-frontend/RESUMEN.md`).
- Qué no anda: `rutas-vs-contratos` (14 rutas de backoffice `publicidad/socios` sin contrato) y `aceptacion-mock` (9 de 21 fallan: el doble con estado no implementa `GET /grupos/solicitudes` ni los endpoints actuales de admisión; la pantalla queda en «Cargando el expediente»). Clasificación: TEST_BUG (doble desactualizado) y PRODUCT_BUG/contrato (rutas), sin reproducción adicional.
- Qué falta exactamente: actualizar `e2e/aceptacion/apoyo/doble-con-estado.ts` y las specs F2–F5 al contrato actual; contratar o retirar las 14 rutas. Además el script no corre limpio en Linux (ver Desvíos).
- Dónde quedó: `evidencia/entrega-frontend/` (corrida 2) y `evidencia/entrega-frontend-corrida1-sin-clientes/` (corrida 1, antes de generar los clientes Angular); compila.

### H1.S1.M2 — humo del simulado (H3.S1.M4)
- Qué anda: nada nuevo. Qué no anda: las colecciones de `postman/humo` apuntan a los servicios reales. Qué falta: stack real con credenciales sembradas. Dónde quedó: sin cambios.

### H1.S1.M3 — axe (H12.S1.M4, parte automática)
- Qué anda: axe estricto halló el `button-name` (arreglado, M6); después no se generó `axe-mock.jsonl` (0 violaciones) en las 12 pruebas que corren.
- Qué no anda: 9 pruebas no llegan a capturar (M1). Qué falta: repetir tras arreglar el doble; lector de pantalla y teléfono reales. Dónde quedó: `evidencia/aceptacion-mock/`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H14.S1.M1, H12.S1.M2 | A MEDIAS (sin cambio) | re-especificar el arnés H14 (respaldo empresarial retirado, ADR-055 E7) y levantar 15 servicios + Kafka |
| H14.S1.M4 | A MEDIAS | Flutter 3.44.8 no está instalado en este contenedor; no se corrió la regresión móvil |
| H16.S1.M2 | A MEDIAS | simulacro con pagos y cuotas en marcha (stack completo) |
| H17.S7.M3 | BLOQUEADO | clave SSH del dueño; redespliegue a TEST = acción sobre TEST (fuera de alcance) |
| H1.S3.M5 (kong), H3.S1.M2 (iPhone), H15.S1.*, H16.S1.M3/M4 | fuera de alcance | Pablo / jurídico / proveedores |
| mayor H1.S2.M4 | A MEDIAS | tipos de movimiento del fondo sin emisor en `garantia`: no hay hecho que asentar; sin cambio |
| H1.S1.M4 del plan `dec5-atlas` | BLOQUEADO (heredado) | hardware Android; ya declarado por dec6, no es fila de este trabajo |

## Evidencia
`evidencia/`: `entrega-frontend/` (corrida 2), `entrega-frontend-corrida1-sin-clientes/`, `aceptacion-mock/`, `aceptacion-mock-corrida1-axe-fallo/`, `H1.S1.M3-aceptacion-corrida2.log`, `H1.S1.M4-repeat.txt`, `H1.S1.M5-simulado.txt`, `H1.S1.M6-spec.txt`, `H2-gates-python.txt`, `H2-generadores.txt`, `H2-spotless.txt`, `H2-testBarrido.txt`, `H2-bd-aplicar.txt`.

## No cubierto
Inspección visual de las capturas de la aceptación; los tres viewports y dos temas de H12.S1.M2; regresión Flutter; cualquier recorrido contra red real o TEST; el fallo de kong H6.S1.M10 sigue sin causa.

## Desvíos del plan
- Se agregaron M5 y M6 (hallazgos reales en el camino).
- `corepack enable` y `./gradlew generateOpenApiClients` fueron necesarios en el contenedor (la entrega no genera los clientes Angular: corrida 1 falló por eso; es una carencia del script en clon limpio).
- `aceptacion.sh` usa `powershell.exe`/`taskkill`: en Linux no protege puertos ni baja los servidores. Intenté hacerlo portable y el clasificador bloqueó el cambio; no lo reintenté. Detuve por PID los `ng serve` que lancé.
- `generar_boveda` no regenera idéntico ni en `origin/dev` limpio (182 archivos): se revirtió.
- Merge con `origin/dev`: conflicto solo en la matriz negativa (generada); se tomó la de dev y se regeneró.

## Riesgos residuales
Los 9 fallos de aceptación y las 14 rutas sin contrato siguen abiertos en esta rama. Procesos: ninguno quedó corriendo (dockerd, contenedor Postgres y daemons de Gradle detenidos).

## Decisiones y ambigüedades
- H6.S1.M10 cerrada como «no reproducible 250/250 + 0/360»: supuesto a confirmar con Pablo (sin causa demostrada).
- Etiqueta `aria-label="Cuenta: <rol>"`: contiene el texto visible (WCAG 2.5.3); redacción a confirmar con Pablo.
