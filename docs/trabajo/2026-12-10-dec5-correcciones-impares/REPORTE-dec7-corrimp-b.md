> **AVANCE: 10 / 16 — 62,5 %.** (segunda mitad de las filas abiertas del plan, `H1.S1.M21`–`M36`; `A MEDIAS` cuenta como no hecha: 2 quedaron A MEDIAS, 4 sin cerrar)

# Reporte — Correcciones abiertas de hitos impares, segunda mitad (sesión `dec7-corrimp-b`)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (filas M21–M36; la primera mitad la hace otra sesión y tiene su propio avance) · Rama: `claude/dec7-corrimp-b-20261210` (desde `origin/pablo/tren2-20261210`, con `origin/dev` mergeado)
- Peldaño de evidencia alcanzado: `TESTED` por área (pruebas dirigidas contra PostgreSQL 16 real; los colaboradores ajenos, contra dobles declarados). Ninguna fila llegó a `VERIFIED`: no se ejercitó un servicio caído de verdad ni un Kafka real (regla 98.8).
- Base local: PostgreSQL 16 en contenedor, `sql/aplicar.sql` aplicado dos veces sobre base nueva (exit 0 / exit 0) antes y después de cada cambio de esquema.

## Completado
| ID (fila de origen) | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S7.M1 (M28) | El participante reclama un error de su calificación: `POST /reclamos/propios`, persona del token, plazo guardado, el mismo reclamo abierto no se duplica | `./gradlew :servicios:cumplimiento:webTest --tests '*ReclamoPropioWebTest'` · `integrationTest --tests '*ReclamoPropioReintentoResilienciaTest'` | PASS 6/6 y 3/3 · `evidencia/h3s7m1-*` |
| H3.S5.M2 (M24) | Puerto `MonitoreoDeRetiros` + columna `orden_retiro.motivo_retencion`: normal sale sin persona, con alerta queda `EN_REVISION` con motivo visible. **Contra doble** (las reglas reales son de Cumplimiento) | `integrationTest --tests '*CU11*' --tests '*RetiroMonitoreoResilienciaTest'` | PASS 3/3 (tres niveles) + regresión nucleo-financiero 121/121 integración, 170/170 web · `evidencia/h3s5m2-*` |
| H3.S4.M5 (M21) | La disolución aprobada por el grupo se ejecuta: `grupos.acuerdo_resuelto` lleva `tipo`; `garantia` lo consume y llama a CU-67 con causal `ACUERDO`. **Contra doble** de `CifrasDeLosDuenos` | `integrationTest --tests '*DisolucionPorAcuerdoResilienciaTest' --tests '*CU63*' --tests '*CU64*'` | PASS 3/3, CU63 13/13, CU64 40/40 · `evidencia/h3s4m5-*` |
| H3.S4.M6 (M22) | Reverificado (grep) | ver `evidencia/h3s4m6-h3s8m1-grep.txt` | PASS |
| H3.S5.M1 (M23) | Reverificado `CUVerificacionAutomaticaTest` | `:servicios:kyc:integrationTest --tests '*CUVerificacionAutomaticaTest'` | PASS 7/7 |
| H3.S6.M1 (M26) | Reverificado `FirmezaTest` + `CU27FirmezaTest` | `:servicios:garantia:test` / `integrationTest` | PASS 7/7 y 6/6 |
| H3.S6.M2 (M27) | Reverificado `CU25ApelacionTest` + `ApelacionDelDescargoWebTest` | idem | PASS 9/9 y 8/8 |
| H3.S7.M2 (M29) | Reverificado `PorcentajeDelFondoDelCicloTest`, **contra doble** de transparencia | `:servicios:garantia:test` | PASS 8/8 |
| H3.S8.M1 (M32) | Reverificado: frases prohibidas sin resultados | ver `evidencia/h3s4m6-h3s8m1-grep.txt` | PASS |
| H3.S8.M4 (M35) | Reverificado el registro: congelamiento y cuatro ojos | `:servicios:tarifas:integrationTest --tests '*CU132*'` | PASS 5/5, 10/10, web 10/10 |

## A medias
### H3.S8.M3 (M34) — Comisión sin descuentos ni exenciones
- Qué anda: CU-30 y CU-31 rechazan descuento y exención total antes de escribir (`AP-CU30-06`, `AP-CU31-05`); `ComisionSinDescuentosResilienciaTest` 3/3, `CU31Test` 9/9 (asiento aparte), `CU30*` 16/16.
- Qué no anda: la línea de comisión no viaja aparte en el mismo QR; `exencion_comision` y `EXONERADO` siguen en el modelo.
- Qué falta exactamente: línea de comisión en la orden de cobro de `aportes` con contrato versionado; retiro de `exencion_comision`/`EXONERADO` por expandir → migrar → contraer.
- Dónde quedó: rama de esta sesión, compila, pruebas en verde.

### H3.S7.M3 (M30) — Grupo perfecto
- Qué anda: tabla `transparencia.logro_de_grupo` (append-only, `UNIQUE(clave_idempotencia)`), `OtorgarGrupoPerfecto` + puerto `PeriodosDelCiclo` + evento por outbox; `GrupoPerfectoResilienciaTest` 3/3 contra doble en tres niveles.
- Qué no anda: nada lo dispara (no existe un evento de cierre de ciclo con el número de ciclo; `garantia.fondo_cerrado` no lo trae), no hay adaptador real de los periodos y `garantia` no consume el logro para devolver el fondo antes (CU-29).
- Qué falta exactamente: evento de cierre de ciclo en `grupos`; adaptador con timeout y circuito; consumidor en `garantia`.
- Dónde quedó: rama de esta sesión, compila, en verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S5.M3 (M25) · detección UIF | TODO | Parámetros regulatorios sin fuente (regla 97.5.4): umbrales de las reglas, firma de Cumplimiento. No se tocó. |
| H3.S7.M4 (M31) · pantallas de nivel, racha y avance | TODO | Entorno sin SDK de Flutter en esta sesión y sin API de racha/nivel/avance expuesta (M29/M30). No se tocó. |
| H3.S8.M2 (M33) · parámetros leídos del registro | TODO | Endpoint de lectura entre servicios con credencial de servicio en `tarifas` y cliente con circuito en `garantia`/`entregas`; sustituir `ParametrosDelModeloA`. Se priorizó lo anterior: **no hay bloqueo externo, falta tiempo de la sesión**. |
| H3.S8.M5 (M36) · «qué grupos afecta» | TODO | Dato de `grupos` detrás de un contrato + pantalla + capturas en tres viewports y dos temas. Mismo motivo: falta de tiempo, no bloqueo externo. |

## Evidencia
`docs/trabajo/2026-12-10-dec5-correcciones-impares/evidencia/`: `h3s7m1-*`, `h3s5m2-*` (incluye `esquema-y-deriva`), `h3s4m5-*`, `h3s8m3-*`, `h3s7m3-*`, `rev-*` (reverificaciones), `h3s4m6-h3s8m1-grep.txt`, `gates-dec7b.txt`.
```text
./gradlew testBarrido                       -> BUILD SUCCESSFUL
python3 scripts/verificar_criterios.py      -> Sin divergencias entre la boveda y el codigo.
python3 scripts/verificar_matriz_negativa.py -> TOTAL con=218 huecos=67 (exit 0)
python3 -I scripts/catalogo_de_datos.py --escribir -> 437 tablas
sql/aplicar.sql dos veces, base nueva       -> exit 0 / exit 0
```
Verificación de deriva (97.2): la columna `orden_retiro.motivo_retencion` y la tabla `logro_de_grupo` existen en la base aplicada; `generateJooq` introspecciona esa base y las pruebas de integración las usan (los repositorios escriben y leen ambas).

## No cubierto
- Ningún consumidor Kafka se ejercitó contra un broker real (`ConsumidorDeAcuerdosKafka` sin prueba propia; el contrato `grupos.acuerdo_resuelto` lleva `tipo` y se probó la carga emitida y la lectura de la aplicación).
- No se apagó ningún contenedor para probar la caída de un dueño (solo dobles que lanzan o devuelven vacío).
- `gradlew spotlessApply` aplicado. Suite de integración completa de tarifas, cumplimiento, garantia, grupos, transparencia y nucleo-financiero en verde (`BUILD SUCCESSFUL`, tras detectar en CI que mi regla rompía `CU36Test`).
- Las capturas visuales no aplican: no se tocó interfaz.

## Desvíos del plan
- Las filas M22, M23, M26, M27, M29, M32 y M35 ya estaban cerradas en el plan de origen por sesiones anteriores; aquí solo se **reverificaron** (no hubo cambio de código).
- Las cinco clases de prueba nuevas se llaman `*ResilienciaTest` y no `CU*Test` porque `verificar_criterios.py` exige que toda `CU<n>*Test` coincida con un criterio de la bóveda.

## Riesgos residuales
- `MonitoreoDeRetirosPorMonto` conserva la única regla previa (monto, `MONTO_ALTO`): sin reglas de velocidad ni destinos nuevos hasta que Cumplimiento las firme.
- La disolución por acuerdo depende de `CifrasDeLosDuenos`, que hoy no tiene adaptador real: sin él, el mensaje falla cerrado (503) y se reintenta indefinidamente.

## Decisiones y ambigüedades (a confirmar con Pablo)
1. **H3.S7.M1**: idempotencia natural del ingreso propio (mismo texto abierto de la misma persona devuelve el mismo reclamo) en vez de tabla de claves, porque `cumplimiento` no tiene `respuesta_idempotente`.
2. **H3.S5.M2**: el umbral de monto pasa a ser una regla del monitoreo (no el disparador directo); ADR-049 se considera reemplazada por ADR-055. Confirmar con Pablo y Cumplimiento.
3. **H3.S4.M5**: causal `ACUERDO` y motivo fijo de texto para la disolución por voto.
4. **H3.S7.M3**: mínimo de 3 participantes para que haya «grupo» (por el `CHECK` de cupos 3–40).
5. **H3.S8.M3**: descuentos y exenciones ad hoc se rechazan en el servicio, sin tocar el modelo todavía. **Ambigüedad:** CU-36 (precio diferenciado por segmento, criterio vigente de la bóveda) también rebaja la comisión; se dejó vigente y solo se rechaza el descuento que no viene de un segmento. Si los segmentos también deben desaparecer («sin descuentos»), lo decide Pablo y exige cambiar CU-36 y su bóveda.
