> **AVANCE: 3 / 10 — 30,0 %.** (microtareas HECHO / total del plan `2026-12-10-dec7-backoffice`; H4.S1.M1 cuenta como hecha solo cuando el PR queda abierto con los gates en verde. Las 7 restantes quedan A MEDIAS, ninguna es de Pablo en persona: son trabajo de ejecución que no se alcanzó.)

# Reporte — dec7: filas abiertas de backoffice (rastro de lectura D9, cumplimiento, triage)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-backoffice-20261210` (desde `origin/pablo/tren2-20261210` + merge de `claude/dec6-backoffice-20261210` + `origin/dev`)
- Peldaño de evidencia alcanzado: `TESTED` en nucleo-financiero, identidad, garantia y comun-datos (tests dirigidos con PostgreSQL real). Ninguna fila subió a `VERIFIED`: no se corrió contra el stack de 17 servicios ni en navegador.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diseño del rastro y estado fila por fila del inventario D9 | lectura | `evidencia/h1-diseno.md` |
| H3.S1.M1 | Re-triage de las filas abiertas de los 8 planes, con causa vigente y nota en cada fila de origen | lectura | `evidencia/h3-triage.md` |
| H4.S1.M1 | Gates y PR (ver Evidencia) | ver abajo | ver abajo |

## A medias
### H1.S1.M2 — identidad filas 1, 2, 10, 11, 12, 13
- Qué anda: fila 12 (informe de accesos) deja una fila de rastro por persona listada; `CU08BajaYVencimientoTest` 7/7.
- Qué no anda: 1 y 2 (sesión de participante: la RLS no deja escribir el rastro de otra persona), 10, 11 y 13 sin rastro.
- Qué falta exactamente: repetir el patrón de la fila 12 en 10, 11 y 13; política `INSERT` de sistema (por modelo) para 1 y 2.
- Dónde quedó: rama dec7, compila, tests verdes.
### H1.S1.M3 — nucleo-financiero filas 5–9
- Qué anda: 5 (retiros), 6 (recargas) y 9 (bloqueos); `CU11BandejaTest` 8/8, `CU10BandejaDeRecargasTest` 5/5, `CU17ListadoTest` 5/5.
- Qué no anda: 7 y 8 (el afectado es un socio comercial, no una persona).
- Qué falta exactamente: decidir a qué usuario del socio se atribuye el rastro (decisión de modelo).
- Dónde quedó: rama dec7, verde.
### H1.S2.M1 — garantia 14–16
- Qué anda: 14 y 15; `CU25LecturaDeExpedienteTest` 8/8.
- Qué no anda: 16 (lo llama `grupos` con sesión de participante/organizador).
- Qué falta exactamente: política `INSERT` de sistema.
- Dónde quedó: rama dec7, verde.
### H1.S2.M2, H1.S2.M3, H1.S2.M4, H2.S1.M1
- Qué anda: nada nuevo (sin cambios de código).
- Qué no anda: grupos/organizador (RLS y D25), cumplimiento 19–22, publicidad/auditoria 24–27 y transparencia/kyc 28–30 sin rastro; PEP con cuatro ojos sin cambio.
- Qué falta exactamente: ver `evidencia/h1-diseno.md` (fila por fila) y dec5 H1.S2.M1 (decisión recomendada registrada).
- Dónde quedó: sin cambios; la rama compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| 10-24 H1.S1.M2, H1.S1.M3, H6.S1.M3 | A MEDIAS | Pablo: credencial y 2.º factor del operador de TEST |
| 10-24 H2.S0, H2.S1–S10 | A MEDIAS / TODO | levantar el stack de 17 servicios y recorrer con capturas inspeccionadas |
| dec4 H1.S4.M3 | A MEDIAS | idem, con operador sintético `TABLERO_SISTEMAS_VER` |
| dec3-cierres M6, M7, M8 | A MEDIAS | Pablo (contraer→retirar destructivo, firma D32, CU-69); traza del CI |

## Evidencia
`docs/trabajo/2026-12-10-dec7-backoffice/evidencia/`: `h1-helper-rastro.txt` (3/3 con rol `svc_garantia`), `h1-f5-retiros.txt`, `h1-f6-recargas.txt`, `h1-f9-bloqueos.txt`, `h1-f12-informe.txt`, `h1-f14-garantia.txt`, `h1-nf-webtest.txt`, `h1-identidad-webtest.txt`, `h1-garantia-webtest.txt`, `h4-barrido.txt`, `h1-diseno.md`, `h3-triage.md`.
Gates corridos: `testBarrido` BUILD SUCCESSFUL · `scripts/verificar_criterios.py` «Sin divergencias entre la boveda y el codigo» · `scripts/verificar_matriz_negativa.py` TOTAL con=220 huecos=67 sin empeorar · `spotlessApply` sin diff · generadores (postman, metadata, DDL, semillas, catálogo de datos, catálogo de operaciones) sin diff en una segunda corrida.

## No cubierto
- Regresión: nucleo-financiero `test`, `webTest`, `integrationTest` (4m29s) y identidad/garantía `test`+`integrationTest` en BUILD SUCCESSFUL (`evidencia/h4-*.txt`).
- Nada se corrió contra TEST ni con navegador; sin capturas por viewport y tema (95.7).
- Las pruebas de `CU11`, `CU10`, `CU17`, `CU25` y `CU08` corren con el rol dueño de la base del contenedor; la RLS con rol de servicio solo se demostró en `RastroDeLecturaRepositorioTest` (rol `svc_garantia`).
- Las modificaciones a las firmas (`ipOrigen`) de casos de uso no tienen prueba de contrato entre servicios: todas las llamadas son internas al servicio.

## Desvíos del plan
H1.S1.M1 se resolvió con el documento de estado por fila en vez de una tabla previa a la implementación.

## Riesgos residuales
- Las listas de 5, 6, 9, 12 y 14/15 dejaron de ser transacciones de solo lectura: un operador con `app.rol` no privilegiado fallaría cerrado (es lo buscado, pero cambia el comportamiento ante un rol mal asignado).
- Una fila de rastro por persona listada crece con el tamaño de la página (máx. el límite de paginación).

## Decisiones y ambigüedades
- **A confirmar con Pablo:** cada servicio escribe su rastro con su propio rol, una fila por persona listada, sin importes, y falla cerrado sin origen.
- **A confirmar con Pablo/Seguridad:** las lecturas de participante/organizador y servicio a servicio necesitan una política `INSERT` de sistema en `registro_acceso_datos` (cambio por modelo).
- **A confirmar con Pablo:** filas 7 y 8: a qué usuario del socio se atribuye el rastro.
