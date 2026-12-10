> **AVANCE: 1 / 10 — 10,0 %.** (filas de mi lista cerradas HECHO sobre el total de la lista; la fila H1.S1.M3 de dec7-corr-h12.)

# Reporte — dec9 lote7 (segunda vuelta)

- Fecha: 2026-12-10 · Rama: `claude/dec9-lote7-20261210` · Peldaño de evidencia: `TESTED` (integrationTest contra Postgres 16 real); ningún cambio de código, por lo que no hay `VERIFIED` ni `REGRESSION_VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| dec7-corr-h12 H1.S1.M3 | `publicidad` ya no consulta al servicio `organizador` (D25, decisión B); anunciante ligado a usuario ANUNCIANTE | `./gradlew :servicios:publicidad:integrationTest --tests '*CU110*' --tests '*CU112*'` | PASS 26/0 · `docs/trabajo/2026-12-10-dec7-corr-h12/evidencia/H1S1M3-publicidad-sin-organizador.txt` |

## A medias
### dec5-tanda2 H1.S1.M4 — decisiones de negocio
- Qué anda: disolución (dec8 decA) y parte del anunciante (D8-B): `AutorizacionNegativaTest` 9/0, `CU111Test` 8/0.
- Qué no anda: sustitución de las cuentas 9.x.
- Qué falta exactamente: que Contabilidad confirme los códigos (97.5.4, sin fuente).
- Dónde quedó: solo documentación; compila.
### l4l6 H1.S3.M9, l4l6 H1.S4.M4, dec7 H1.S1.M6, dec4 H1.S1.M2, atlas H1.S1.M6
- Sin cambio de código. Motivos (contratos entre servicios, Flutter/navegador/lector de pantalla ausentes, `kyc` y almacén vivos) y comandos `TEST:` anotados en cada fila de su plan.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| dec5-tanda2 H1.S1.M3 | TODO | Decisión de Pablo sobre el historial del webhook (partición hermana o quitar la FK) y migración con respaldo en TEST |
| dec5-tanda2 H1.S1.M5 | TODO | Pablo: contradicción D7 vs F2.L3.M10; cambio en 4 servicios y 2 frontends |
| dec5-tanda2 H1.S1.M6 | TODO | contratos versionados, Flutter/Angular |

## Evidencia
```text
./gradlew :servicios:publicidad:integrationTest --tests '*CU110*' --tests '*CU112*'  -> BUILD SUCCESSFUL; 26 pruebas, 0 fallos
./gradlew :servicios:publicidad:integrationTest --tests '*AutorizacionNegativaTest' --tests '*CU111Test' -> BUILD SUCCESSFUL; 17 pruebas, 0 fallos
```

## No cubierto
Gates globales del PR (testBarrido, verificar_*, generadores) no se corrieron: no hay cambios de código ni de contrato, solo documentos.

## Desvíos del plan
Esta sesión NO implementó las filas grandes: la instrucción pedía implementarlas, pero M3 es una migración con datos vivos en TEST con una decisión de diseño nueva, y el resto exige Flutter, navegador o servicios que no existen en este contenedor. Se anotó el motivo concreto en cada fila.

## Riesgos residuales
Las 9 filas restantes siguen abiertas; ninguna recibió un doble porque no hay un contrato nombrable que cierre su DoD.

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: D25/D8-B reemplaza el diseño S2 «creador del grupo con KYC».
- Ambigüedad nueva (M3): qué hacer con la FK de `historial_estado_webhook` al purgar. A confirmar con Pablo.
