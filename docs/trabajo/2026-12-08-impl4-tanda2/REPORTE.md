> **AVANCE: 9 / 13 — 69,2 %.**

# Reporte — Implementar lo abierto de los planes tanda2 tras las decisiones D12–D14

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl4-tanda2-20261208` (desde `origin/dev`; `git merge origin/dev` hecho al final, sin conflictos)
- Peldaño de evidencia alcanzado, por área: OTP de correo (identidad) `TESTED` con base real (Testcontainers), publicidad `TESTED` con base real, transparencia `TESTED` (webTest; la semilla se aplicó dos veces en PostgreSQL local), cierres por decisión `DISCOVERED`/citados. Ninguna área llegó a `VERIFIED` (no se levantó ningún servicio ni se ejercitó de punta a punta). El peldaño del trabajo es el más bajo: **`TESTED`**.
- Avance de los cuatro planes de origen (`plan_status.py`): L1 14/20 · L2 17/22 (antes 16) · L3L5 15/30 (antes 14) · L4L6 21/30 (antes 20). L1 no sube por conteo: su fila de canales pasó a DESCARTADO (no suma).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 (cierra L2 H1.S3.M6 · D13) | Aval retirado: ejecutarlo responde 410 `AP-CU26-08`; implementado en #790, re-corrido | `./gradlew :servicios:garantia:webTest --tests '*IncumplimientosControllerWebTest*'` | BUILD SUCCESSFUL, 3/0 + 8/0 ([evidencia](./evidencia/H1.M1-aval-410.txt)); de origen: `2026-12-08-impl3-decisiones-producto/evidencia/H2.M1-aval-410.txt` |
| H1.S1.M2 (cierra L1 H2.S1.M4) | Fila superada por D17 (se mantienen los 7 canales): DESCARTADO citando la decisión | `grep D17 docs/trabajo/2026-11-21-tanda2-l1/PLAN.md` | la fila cita D17 |
| H1.S1.M3 (L2 H1.S1.M2, parte D12) | La parte de contrato de D12 ya estaba en #790; la fila queda A MEDIAS con el paso 2 declarado (ver abajo) | `plan_status.py` | coherente |
| H1.S1.M4 (L3L5 H1.S2.M8, D14) | Decisión citada y lo implementado en #790; fila A MEDIAS con lo que falta | `plan_status.py` | coherente |
| H2.S1.M1 (cierra L4L6 H1.S3.M5) | Un OTP de correo ya consumido cuenta intentos, bloquea al agotar el tope aun con el código correcto y el reintento legítimo responde confirmado sin borrador (PII) | `./gradlew :servicios:identidad:integrationTest --tests '*CU01CodigoConsumidoTest' --tests '*CU01VerificacionCorreoTest' --tests '*BorradorOnboardingRepositorioTest'` y `:servicios:identidad:test :webTest` | CU01CodigoConsumidoTest 3/0, CU01VerificacionCorreoTest 2/0, BorradorOnboardingRepositorioTest 5/0; test y webTest BUILD SUCCESSFUL ([evidencia](./evidencia/H2.M1-otp-consumido.txt)) |
| H2.S1.M3 (cierra L3L5 H1.S1.M6) | Las 8 columnas de importe de `grupos` rechazan un negativo en la base (CHECK ya existente; sin cambio de esquema) | `psql -f evidencia/H2.M3-grupos-check.sql` | 8 de 8 RECHAZADO ([salida](./evidencia/H2.M3-grupos-check.out)) |
| H2.S1.M6 (parte de L3L5 H1.S2.M6) | Sellar la cadena exige el permiso propio `CADENA_SELLAR`; con solo `AUDITORIA_LEER` responde 403 | `./gradlew :servicios:transparencia:test :servicios:transparencia:webTest` + semilla dos veces | BUILD SUCCESSFUL; permiso 1, `rol_permiso` 180 y 180 en las dos corridas ([evidencia](./evidencia/H2.M6-semilla-cadena-sellar.txt), [suites](./evidencia/H2.M6-transparencia-suites.txt)) |
| H2.S1.M7 (parte tope de L3L5 H1.S2.M10) | El tope de la campaña se aplica en la escritura: un cargo que lo supera responde `AP-CU113-03` (422, antes 500) y no registra el clic | `./gradlew :servicios:publicidad:integrationTest --tests '*CU113*'` | CU113Test 9/0, CU113RechazosTest 2/0; test, webTest y testBarrido en verde ([evidencia](./evidencia/H2.M7-publicidad-tope.txt)) |
| H3.S1.M1 | Triage verificado anotado en las filas abiertas de los cuatro PLAN | `plan_status.py` de los cuatro | ver arriba |

> Los IDs de los archivos de evidencia usan la numeración corta del primer borrador del plan (`H2.M1`, `H2.M3`, `H2.M6`, `H2.M7`); en el PLAN son `H2.S1.M1`, `M3`, `M6`.

## A medias
### L3L5 H1.S2.M10 — publicidad (resto de la fila)
- Qué anda: el tope de la campaña en la escritura (cerrado arriba como H2.S1.M7); `verificar_boveda.py` TODO OK tras agregar `AP-CU113-03` al CU-113.
- Qué no anda: propiedad de la cuenta en cada operación (anunciante B sobre la campaña de A → 403); `UNIQUE` por impresión y clic; prueba de concurrencia sobre el tope. `AnuncianteRepositorio.sumarConsumo` quedó con la misma precondición pero nadie la llama (el tope mensual de la cuenta no está cableado).
- Qué falta exactamente: esas tres piezas, cada una con matriz negativa.
- Dónde quedó: `servicios/publicidad`, compila, gates verdes; la fila sigue A MEDIAS en el plan L3L5.

### L3L5 H1.S2.M6 — sello de la cadena
- Qué anda: el permiso propio y su 403.
- Qué no anda: el bloque se sella con hechos que manda quien llama y lo dispara una persona.
- Qué falta exactamente: calcular los hechos desde el mayor (API de saldos de `nucleo-financiero`, F4.L5.M52, no existe: regla 65, se simula su contrato en tres niveles), disparo por trabajo programado, prueba de contrato y prueba con el servicio caído.
- Dónde quedó: transparencia + semilla `CADENA_SELLAR`, compila.

### H2.S1.M2 — retiro de `cobrarAporte` (L1 H1.S1.M3)
- Qué anda: `pagarCuotaConSaldo` y el rechazo de lo que fija el servidor (#478).
- Qué no anda: `cobrarAporte` sigue en el contrato.
- Qué falta exactamente: `aportes.yaml:70-74` lo mantiene por decisión de Pablo (2026-11-23) para la app ya desplegada y pide verificar antes que ninguna versión activa lo llame; hace falta fecha de retiro y telemetría de versiones, luego borrar contrato, controlador y las 25 pruebas que lo usan de fixture.
- Dónde quedó: sin cambios.

### L2 H1.S1.M2 (D12) y L3L5 H1.S2.M8 (D14)
- Qué anda: lo de #790 (contrato de subastas fuera, `FuenteDeTipoDeCambio`, línea `TIPO_DE_CAMBIO` en CU-30).
- Qué no anda / falta: las cuatro tablas de subasta y cesión siguen (conteo de filas vivas en TEST, resolver cesiones, retirar `CesionRepositorio`, `CONTRAER_*`); falta cargar `catalogo.tipo_cambio` con fuente BCB (no se inventa, regla 97.5.4) y `CU30TipoDeCambioTest`.
- Dónde quedó: nada nuevo en código; notas actualizadas en los PLAN.

Resto de filas abiertas (triage verificado en cada PLAN, sin código en esta sesión): L1 H1.S1.M5, M13; L2 H1.S2.M4, M7; L3L5 H1.S1.M4 (503 vs 422), H3.S1.M3 (`CU132Test` 10/0 con base real, pero el consumidor de `grupo_iniciado` no existe en `tarifas`); L4L6 H2.S1.M4 (sin Flutter en el entorno).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M4 (PEP cuatro ojos, L4L6 H1.S3.M2) | TODO | dos operaciones, estado `PENDIENTE_SEGUNDA_REVISION`, CHECK vía `generar_ddl.py`, contrato nuevo sin `aprobadaPor`; coordinar clientes y simulado |
| H2.S1.M5 (controles regulatorios, L4L6 H1.S3.M8) | TODO | definir quién registra la «no objeción» (hoy sin dónde guardarse); CU-48, 49, 52, 53 y 41 sin revisar |
| L1 H2.S1.M3 (cuentas 9.x) | TODO | decisión de contabilidad (A5): códigos definitivos que reemplazan 9.x; hoy los usan `CUENTA_LOGICA_*` |
| L3L5 H1.S2.M7 (sorteo con entropías) | TODO | protocolo compromiso-revelación con aportes de participantes (hoy solo entropía del snapshot) |
| L3L5 H1.S1.M5, M7, M8; H1.S2.M1, M9, M11; H2.S1.M1, M2; H3.S1.M4 | TODO | no abordadas (cada una con su nota); M8 es la fila nueva de moneda y `monto_recaudado` |
| L2 H1.S2.M6, M8 | TODO | operación de L1 de saldo retenido / plataforma |
| L4L6 H1.S3.M9, H1.S4.M4, H2.S1.M1, M2, M3, M13 | TODO | retiros F2 y resto de F1 de L4/L6 |

## Evidencia
Índice en `evidencia/`: `H1.M1-aval-410.txt`, `H2.M1-otp-consumido.txt`, `H2.M3-grupos-check.sql` + `.out`, `H2.M6-semilla-cadena-sellar.txt`, `H2.M6-transparencia-suites.txt`, `H2.M7-publicidad-tope.txt`, `H3.S1.M3-cu132-congelamiento.txt`, `gates-finales.txt`.
```text
$ ./gradlew :servicios:{identidad,publicidad,transparencia}:spotlessCheck :test :webTest  (tras git merge origin/dev) → BUILD SUCCESSFUL in 1m 30s
$ integrationTest dirigidos (identidad CU01*, publicidad CU113*) tras el merge → BUILD SUCCESSFUL in 29s
$ python3 scripts/verificar_boveda.py → TODO OK
```
Entorno: PostgreSQL 16 local en 5433 con `sql/aplicar.sql` (reconstruido tras el merge) y `dockerd` para Testcontainers; ambos funcionaron.

## No cubierto
- Ningún servicio se levantó: sin ejercicio de punta a punta, sin consola/red, sin prueba de caída del dependido (regla 98.8). Los tres cambios de código son de un servicio cada uno; ninguno cruza servicios.
- Dinero (regla 91.6): el cambio de publicidad toca un consumo de presupuesto, no asientos del mayor; no hay asientos, ni prueba de reversa, ni cuadre contra el mayor. Idempotencia del cargo no ejercitada.
- Seguridad (regla 90.6) para `CADENA_SELLAR`: amenaza = sellar hechos arbitrarios con un permiso de solo lectura; control = `@Permiso("CADENA_SELLAR")` en `ReputacionController.sellarBloque`; test = `leerLaBitacoraNoSella` y `conElPermisoPropioPasaLaGuardia`; riesgo residual = el sellado sigue aceptando hechos entrantes.
- `integrationTest` completo de identidad, publicidad y transparencia; solo se corrieron los dirigidos. Deriva de esquema (97.2): no se cambió el esquema, el existente se aplicó limpio tras el merge.
- No se verificó cómo reacciona la app móvil al reintento de OTP sin borrador.

## Desvíos del plan
- IDs del plan renombrados a `H<n>.S1.M<n>` para que `plan_status.py` los cuente (los archivos de evidencia conservan los IDs cortos).
- H2.S1.M2, M4 y M5 del plan quedaron sin cerrar tras revisar el código (ver Pendiente): la decisión de no implementarlas en esta sesión se tomó después de leer la causa de cada una.

## Riesgos residuales y deuda
- `AnuncianteRepositorio.sumarConsumo` cambió de firma (devuelve `boolean`) sin llamadores: deuda a cablear.
- Concesión de `CADENA_SELLAR` a ADMIN_PLATAFORMA y SYSTEMS_ADMIN es un supuesto (mantiene a quienes operaban el sellado desde backoffice); quien tenía solo `AUDITORIA_LEER` ya no puede sellar.
- `scripts/generar_semillas.py` regenera y borra `24-metadata-comentarios.sql` si se lo invoca con `--help`; hay que correrlo completo (lo hace) y verificar `git status`.

## Decisiones y ambigüedades
- Supuesto: los roles que reciben `CADENA_SELLAR` (confirmar con Pablo).
- Ambigüedad: L3L5 H1.S1.M4 pide 503 con identidad caída y el código decidió 422 fail-closed (HechosCaidaTest). A confirmar con Pablo qué debe ver la persona.
- Ambigüedad: L1 H1.S1.M6 del anexo incluía moneda por importe; se separó en la fila nueva L3L5 H1.S1.M8 y la fila original se cerró por su CA binario (negativo rechazado). A confirmar con Pablo si prefiere reabrirla.
- Decisiones de Pablo usadas: D12, D13, D14 y D17 (`2026-12-08-decisiones-pablo/DECISIONES.md`).
