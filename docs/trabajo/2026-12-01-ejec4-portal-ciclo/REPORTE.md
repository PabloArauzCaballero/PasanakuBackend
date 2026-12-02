> **AVANCE: 34 / 37 — 91,9 %.** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-01-ejec4-portal-ciclo/PLAN.md`; incluye 1 DESCARTADO en el total)

# Reporte — EJEC-4: el portal admin cubre su parte del ciclo central del MVP

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec4-portal-ciclo` (base `dev`) · Revisiones: REV-UX-2, REV-4 (FAIL sobre `4fb3359c`, corregido en H6)
- 37 microtareas: HECHO 34 · A MEDIAS 2 (H1.S2.M1, H1.S2.M2) · DESCARTADO 1 (H5.S1.M3) · BLOQUEADO 0.

## Peldaño por área (regla 30.5) — el del trabajo es el más bajo

| Área | Peldaño | Por qué no más |
|---|---|---|
| Mesa de entrega · rechazos reales, fondeo idempotente, fondeo con pendiente, orden ya viva | `VERIFIED` (backend real, código final, red estricta, capturas reales miradas) | — |
| Mesa de entrega · camino feliz autorizar → emitir | `TESTED` contra doble + corridas reales **parciales** anteriores a los arreglos | A y B nunca tuvieron una corrida verde completa; el turno real quedó autorizado y con orden, y no se repite (ver «A medias») |
| UX-P-01 retiros | `TESTED` contra doble (unit 29/29, E2E 4/4: correcto, inválido y dos límites) | no se ejercitó contra nucleo-financiero real |
| Recorrido del ciclo (H2) | `VERIFIED_FUNCTIONAL_ONLY` + capturas reales miradas; solo lectura | aprobar KYC solo contra doble (bandeja real vacía) |
| A-01 invitación | `TESTED` contra doble (capturas de un componente existente, sin cambios de código) | sin identidad real |
| Gates del backoffice | typecheck 0 · lint 0 · test:front 1454 ✓ · test:a11y 102 ✓ | **no** `REGRESSION_VERIFIED`: las pruebas reales no corren en CI |

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H0.S1.M1–M3 | Postgres + esquema + semillas; 8 servicios + Kafka; operadores sintéticos con TOTP | scripts de `ensayo/` (ver «Cómo reproducir») | readiness UP ×8; ingresos reales en cada corrida |
| H1.S1.M1–M4 | Mesa `/operacion/entregas`: fondear → autorizar → emitir, confirmación con ids completos, envío bloqueado, errores al campo, sin «ejecutar», ruta por permiso, a11y | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` · `…routes.spec` | 18/18 (14 + 4 a11y) → [h1-unit-mesa.txt](./evidencia/h1-unit-mesa.txt), [h1-a11y-mesa.txt](./evidencia/h1-a11y-mesa.txt), [h1-rutas.txt](./evidencia/h1-rutas.txt) |
| H1.S1.M5 | E2E contra doble, 3 niveles, red estricta | `yarn playwright test mesa-de-entrega retiro-aprobacion --retries=0` | 5/5 → [h1-e2e-doble.txt](./evidencia/h1-e2e-doble.txt) |
| H1.S2.M3 | Contra el real por API: fondeo 201; misma/otra clave → 200 mismo `entregaId`; Tesorería autoriza → 403; misma clave de orden → 200 mismo `ordenId`; C (orden ya viva → 409 traducido) | scripts + `-g "C ·"` | [h1-real-*.txt](./evidencia/), [h1-real-e2e-DC.txt](./evidencia/h1-real-e2e-DC.txt) |
| H1.S3.M1 / H6.S1.M5 | E2E real **D** re-ejecutable sobre el código final: errores por campo, fondeo rechazado (B1), fondeo idempotente (200), con pendiente sin «seguir», orden sobre entrega bloqueada (AP-CU28-01), cuenta inexistente (AP-CU28-02), autorización rechazada por otra persona (AP-CU22-03); 2 corridas verdes; capturas reales D01–D10 + 11 | `yarn playwright test -c playwright.real.config.ts mesa-de-entrega -g "D ·"` | [h1-real-e2e-DC.txt](./evidencia/h1-real-e2e-DC.txt), [h1-real-e2e-D-segunda.txt](./evidencia/h1-real-e2e-D-segunda.txt) |
| H2.S1.M1–M7 | 7 pantallas del ciclo contra los servicios reales; solo los 4xx del ingreso, declarados | `… -c playwright.real.config.ts recorrido-del-ciclo` | 3/3 → [h2-recorrido-real.txt](./evidencia/h2-recorrido-real.txt) |
| H2.S1.M8 | Aprobar un KYC **contra doble** (tres niveles) | `playwright test verificacion-de-identidad -g "correcto\|límite"` | 2/2 → [h2-kyc-aprobar-doble.txt](./evidencia/h2-kyc-aprobar-doble.txt) |
| H3.S1.M1–M3 | A-01: errores por campo, QR TOTP y carga, 18 capturas miradas (contra doble) | `playwright test visual-cuenta -g "invitación (errores\|código QR\|cargando)"` | 18/18 → [h3-a01.txt](./evidencia/h3-a01.txt) |
| H4.S1.M1–M3 | Gates con sus prerequisitos declarados; REPORTE; push; aviso a la orquestadora | ver «Evidencia» | EXIT 0 |
| H5.S1.M1–M2 | UX-P-01: el retiro se decide viendo la orden leída del servidor, con confirmación del neto; Escape no registra nada | `ng test --include='…/retiros/**'` · `playwright test retiro-aprobacion` | 29/29 · 4/4 → [ux-p-01-unit.txt](./evidencia/ux-p-01-unit.txt), [ux-p-01-e2e.txt](./evidencia/ux-p-01-e2e.txt) |
| H6.S1.M1–M7 | Correcciones de REV-4 (tabla abajo) | — | — |

### REV-4 — estado de cada hallazgo

| R4 | Estado | Dónde |
|---|---|---|
| R4-01 · separación de funciones solo en la UI | **backend** (B-12). En la UI: aviso visible en autorizar y en emitir: «el servidor no impide que quien autorizó emita…» | `textos.ts` `limitesDelServidor`; captura D09 |
| R4-02 · UX-P-01 no aplicado | corregido en `a7cf91f9` (REV-4 revisó `4fb3359c`); E2E por enlace directo SIN state: importes del servidor, diálogo con el neto, Escape → 0 POST, confirmar → 1 POST | `e2e/retiro-aprobacion.e2e.ts`; UX-P-03..10 en «Pendiente» con su ID |
| R4-02 residuo (adenda) · «no existe» por no hallarla en 10 páginas | corregido: solo se dice «no está en revisión» si se recorrió la bandeja entera; al llegar al tope con páginas por delante, «no pudimos ubicar esta orden… no la decidas a ciegas» con reintento. LÍMITE en el E2E: orden en la última página (sigue el cursor) y bandeja sin fin (pide páginas 1–10, nunca la 11). Lo que lo resuelve es `GET /billetera/retiros/{id}` (B-20) | `dominio/cu11-retiros-en-revision.ts`; captura r4 |
| R4-03 · autorizar/emitir a ciegas | **backend** (B-20, falta `GET /entregas/{id}`). En la UI: eco del id completo en cada diálogo, pozo del fondeo si vino del servidor en la sesión, aviso de lo que el contrato no deja ver | `paso-autorizacion.ts`, `paso-orden.ts` |
| R4-04 · peldaño sobre-afirmado, no reproducible | peldaños bajados (tabla de arriba); `ensayo/` con proxy, operadores, cuenta de servicio, turno y entorno (sin secretos); D re-ejecutable ×2 | `ensayo/README.md` |
| R4-05 · 4xx tapados | `e2e/apoyo/red.ts`: cada ≥400 tiene que estar declarado con su motivo, y cada declarado tiene que ocurrir; consola solo con avisos de esas respuestas. 401 `/sesion/refrescar` = restaurar sesión sin cookie al arrancar; 422 `/sesiones` = primer paso de CU-04 (AP-CU04-03). No son defectos del front | todos los E2E del trabajo |
| R4-06 · total que no suma | total = pozo; líneas = confirmado, fondo del grupo, empresa, pendiente (500 = 0+0+0+500 en D06) | `paso-fondeo.ts` |
| R4-07 · con pendiente invita a autorizar | sin «Seguir con la autorización»; acción secundaria «Consultar de nuevo el fondeo» | D06 |
| R4-08 · tipografía literal | `--t-titulo-3`, `--t-cuerpo-chico`, `--t-cuerpo-fuerte` | `paso.css`, `paso-orden.ts`, retiros |
| R4-09 · ids truncados | rejilla a una columna; diálogos con todos los ids completos | D03, D09 |
| R4-10 · capturas reales viejas | borradas y rehechas sobre el código final (D01–D10, 11) | `evidencia/capturas/` |
| R4-11 · prerequisitos no declarados | [h4-prerequisitos.txt](./evidencia/h4-prerequisitos.txt): tokens, `contratos-a-json`, clientes Angular por Gradle | — |
| R4-12 · sin step-up | **DECISION_REQUIRED** (seguridad / negocio): el contrato no lo exige y, si se exige, va primero en el servidor | — |
| R4-13 · test que consagra un mensaje equivocado | el real afirma el código `AP-CU22-06` con comentario «DEFECTO CONOCIDO B1», para que falle cuando el backend lo corrija | `mesa-de-entrega.real.ts` |
| R4-14 · A-01 con datos viejos / leyenda | prueba de otro lote (gu-c), no se tocó; anotado | — |
| R4-15 · preexistentes | casilla «−» y «Cobertura 1.000000» anotados; `ap-esqueleto` reemplazado por `getByRole('status', {name: /cargando…/})`; la espera de TOTP por paso de 30 s es por condición del reloj | — |

## A medias

### H1.S2.M1 — E2E real A (camino feliz hasta autorizar por otra persona)
- Qué anda: los pasos 1–9 pasaron contra el real en [h1-real-e2e-corrida1.txt](./evidencia/h1-real-e2e-corrida1.txt), una corrida que falló en el paso 10. Los rechazos de A se repiten verdes en D con el código final.
- Qué no anda: A no tiene una corrida verde completa, y el código cambió después.
- Qué falta: un turno nuevo con obligaciones y pagos (abrir periodo 4 en `grupos`, `generarObligacionesDelPeriodo`, pagar, fondear) y correr A+B seguidos.
- Dónde quedó: `apps/backoffice/e2e-real/mesa-de-entrega.real.ts`; compila.

### H1.S2.M2 — E2E real B (orden emitida)
- Qué anda: la orden real se emitió desde la UI (201, `16679d76…`); repetirla con la misma clave → 200 mismo id (API); con otra clave → 409 traducido (C, verde).
- Qué no anda / qué falta / dónde: igual que A.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M3 — step-up al aprobar un retiro | DESCARTADO en este carril | `EntradaAprobacionRetiro` no acepta `evidenciaMfa`; contrato de nucleo-financiero (EJEC-1/2). Un step-up solo de cliente sería falso (95.6.1) |
| UX-P-06 | TODO | `GET /entregas` con beneficiario, grupo, turno, deducciones (B-20) |
| UX-P-03 · 04/05 · 07/08 · 09 · 10 | TODO | sin tiempo en esta sesión |
| UX-P-02 | fuera de alcance | contrato de nucleo-financiero (otra sesión) |
| Media/Baja de REV-UX-2 | TODO | no revisadas una por una |

## Cómo reproducir (R4-04, R4-11)

Ver [ensayo/README.md](./ensayo/README.md). Resumen: Postgres + esquema + semillas → `operadores.py` y `cuenta_servicio.py` (secretos en `$ENSAYO_DIR`, fuera del repo) → `lanzar.py <svc>` ×8 → `generar_proxy.py` → `ng serve` con ese proxy → `preparar_turno.py` → `eval "$(python3 entorno.py)"` → E2E reales. Gates: [h4-prerequisitos.txt](./evidencia/h4-prerequisitos.txt) antes de `yarn typecheck`/`test:front`.

## Evidencia

```text
# E2E real sobre el código final (h1-real-e2e-DC.txt, h1-real-e2e-D-segunda.txt, h2-recorrido-real.txt)
✓ C · la orden ya viva no se duplica: el 409 real se traduce (21.1s)
✓ D · re-ejecutable: rechazos reales, fondeo idempotente, con pendiente sin autorizar y autorización rechazada (59.4s)
✓ D · … (segunda corrida, 52.5s)
✓ recorrido real · OP_CUM · OP_ADM · OP_TES — 3 passed
# ensayo/preparar_turno.py, segunda corrida (ensayo-preparar-turno.txt)
fondeo periodo 2: 200 {'estado': 'FONDEADO', 'esNuevo': False} · fondeo periodo 3: 200 {'estado': 'CON_PENDIENTE', 'esNuevo': False} · verificar cuenta: 200
# Idempotencia y autorización (h1-real-fondeo-idempotencia.txt, h1-real-killtest-autorizar.txt, h1-real-orden-misma-clave.txt)
misma clave / otra clave → 200 mismo entregaId · Tesorería autoriza → 403 AP-SEG-01 · orden misma clave → 200 mismo ordenId, esNueva=False
# Base (h1-real-bd.txt): 1 fondeo y 1 orden por entrega; outbox: pozo_fondeado, entrega_autorizada, desembolso_ordenado (1 c/u, PUBLICADO); 0 asientos
# Gates: typecheck EXIT 0 · lint EXIT 0 · test:front 204/1456 ✓ · test:a11y 48/102 ✓ · E2E doble 5/5
```

Capturas (miradas las indicadas): `capturas/` real final (D06 390 oscuro, D09 768 claro), `capturas-doble/` (d4 390 claro, d5 768 oscuro), `capturas-ciclo/` (h2-1 1440 claro, h2-7 390 oscuro), `capturas-ux-p-01/` (r1 390 oscuro, r2 1440 claro), `capturas-a01/` (errores móvil oscuro, QR escritorio claro, cargando tablet claro).

## No cubierto

- Gateway y NGINX (proxy por prefijo de `ensayo/generar_proxy.py`).
- Acreditación del desembolso, ENTREGADA y asientos del mayor (0 asientos): la regla 91.6 no se cumple con este trabajo; la mesa no mueve el mayor.
- Camino feliz real autorizar → emitir sobre el código final (A/B, ver «A medias»).
- KYC «aprobar» y UX-P-01 contra el backend real.
- Deducciones línea por línea (no están en el contrato vigente).
- Datos: semillas de dev sintéticas; 5 cuentas sintéticas creadas por los scripts de `ensayo/` en una base local descartable.

## Desvíos del plan

- Docker Hub 429 → imágenes por `mirror.gcr.io`; yarn 4 por `@yarnpkg/cli-dist`; Kafka local con auto-creación de temas; enfriamiento de ensayo `APORTAYA_CUENTAS_ENFRIAMIENTO=PT4M` (código: `PT24H`).
- El E2E real se partió en A/B/C/D: A y B no se repiten sobre el mismo turno; D es la parte re-ejecutable.
- A-01 con los anchos del proyecto (390/834/1440).

## Riesgos residuales y deuda (backend, para EJEC-1/2)

- **B1** «periodo sin obligaciones» llega como AP-CU22-06 («aportes no respondió»). **B2** 409 `R-DES-01` fuera de contrato. **R1/B-12** CU-28 no compara emisor con autorizador. **R2** `saldoRetenido` lo afirma el cliente. **R3/B-20** sin `GET /entregas`. **B3** `historial_estado_entrega` vacío.
- Front: chip «Sin segundo factor» cortado a 390 px (`ChipEstado`); la búsqueda del retiro recorre hasta 10 páginas de 100 y más allá dice «no se pudo ubicar» (falta `GET /billetera/retiros/{id}`, B-20).

## Decisiones y ambigüedades

- A1 sin botón «ejecutar» (410). A2 mesa por identificador. A3 sin deducciones por línea. Confirmar con el dueño de `entregas`.
- R4-12 step-up: DECISION_REQUIRED (seguridad/negocio).
- Menú: «Mesa de entrega» y «Desembolsos» agrupadas en «Entregas» (máximo ocho pestañas).
