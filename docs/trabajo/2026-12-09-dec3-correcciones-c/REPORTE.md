> **AVANCE: 3 / 7 — 42,9 %.** (plan propio de esta sesión; las 6 filas de `2026-11-21-plan-correcciones` + kong H6.S1.M10 quedan: 2 HECHO, 5 A MEDIAS)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-correcciones-c-20261209`
- Peldaño de evidencia alcanzado: H1.S4.M1 `TESTED` (suite Flutter headless en Linux; sin dispositivo) · H0.S1.M2 `VERIFIED` en stack local (readiness en los 17 servicios; sin llamadas entre servicios con credencial real) · resto `DISCOVERED`/re-verificado, sin cambio de código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S4.M1 (plan-correcciones) | `CampoMonto`: «12.50»→`12.50`, «1.250,50»→`1250.50`, inválidos→null, 35 vectores compartidos con Angular en 3 niveles | `flutter test` de `interpretar_monto`, `logica_pura`, `campo_monto_grande`, `comportamiento`, goldens de átomos claro/oscuro | PASS, 32 verdes rc=0 (`evidencia/H1S4M1-flutter-unidad.txt`) |
| H0.S1.M2 (plan-correcciones) | Stack local completo: 17 imágenes construidas, 17 servicios readiness `UP`, gateway `GET /api/v1/version` 200. Verificado en stack local; el recorrido en TEST lo hace el orquestador desde la Mac | `docker build` ×17, `docker compose up -d`, `wget …/actuator/health/readiness` por servicio | PASS (`evidencia/H0S1M2-stack-local.txt`) |
| H1.S1.M7 (este plan) | Merge de `origin/dev` y gates | `verificar_criterios.py`, 4 generadores, `spotlessApply testBarrido`, `generateOpenApiClients` | PASS (`evidencia/gates-*.txt`) |

Sustituciones declaradas de H0.S1.M2 (solo este entorno cloud, nada de esto entra al repo): MinIO y mc desde `mirror.gcr.io/bitnamilegacy` (quay.io da 401; MinIO real, otra distribución); la CA del proxy se importó al truststore de la etapa de construcción con un Dockerfile de ensayo; credenciales de cuenta de servicio SINTÉTICAS en cumplimiento, erp, garantia, organizador y publicidad (arrancan; sus llamadas entre servicios quedan denegadas por omisión).

## A medias
### H1.S2.M2 — datos de negocio del dueño, no del cliente
- Qué anda: `liquidarEntrega` (único con `EntradaLiquidacion.deducciones`) responde 410 sin efecto; el camino automático de garantia ya toma monto y días de mora del evento de `aportes`.
- Qué no anda: `declararIncumplimiento` (manual) recibe `diasMora`/`montoInvolucrado` del cliente; `EntradaDisolucion` (`totalAportado`, `totalEntregado`, `masaDisponible`, `posiciones`) fija el reparto de una disolución con importes del cliente.
- Qué falta exactamente: endpoint de servicio en `aportes` (obligación → pendiente, vencimiento) + cliente en garantia + contrato versionado + pruebas 98.8; y el cierre del reparto desde el mayor (H3.S3.M6). DECISION_REQUIRED (Pablo/contabilidad): qué importe vale en una disolución.
- Dónde quedó: sin cambios de código; `origin/dev`.

### H2.S1.M3 — esquema sin respaldo
- Qué anda: consultas sobre la base aplicada desde `sql/` en PostgreSQL 16: 0 tablas de respaldo/aval, 0 columnas retiradas, 0 reglas R-GAR-08..13; generadores sin diff (`evidencia/H2S1M3M5-consultas.txt`).
- Qué no anda: las cuentas 9.x siguen en `sql/60_semillas/22-cuentas-de-sistema.sql` porque `RESERVA_RESPALDO` es hoy la cuenta del recargo por mora.
- Qué falta exactamente: DECISION_REQUIRED (Pablo/contabilidad) sobre la cuenta del recargo (H3.S3.M4) y la consulta de asientos 9.x en TEST (acceso a TEST).
- Dónde quedó: sin cambios de código.

### H2.S1.M5 — aval retirado
- Qué anda: base sin `aval_participante`, `ejecucion_aval` ni las tres columnas vecinas (consulta = 0).
- Qué no anda: nada observable en local.
- Qué falta exactamente: `DROP COLUMN` en TEST/producción con backup restaurado (97.3.6), lo aplica Pablo.
- Dónde quedó: sin cambios de código.

### H2.S1.M6 — organizador profesional (D25)
- Qué anda: un participante con KYC crea un grupo: `grupos` integrationTest `*CU20*` 32 tests y webTest `GruposControllerWebTest` 19, 0 fallos (`evidencia/H2S1M6-grupos-cu20.txt`); `organizador` arranca (readiness UP).
- Qué no anda: siguen CU-90/91/92, tablas y rol `ORGANIZADOR` en `servicios/organizador`.
- Qué falta exactamente: DECISION_REQUIRED (Pablo) sobre CU-93, `publicidad` (consume `consultarEstadoDeOrganizador`) y `SustitucionAutomatica` de `grupos` (lee `/organizadores/*/habilitacion`); luego contrato `organizador` v2 y `CONTRAER_*` con backup. Retirar CU-90/91/92 antes de decidir rompería a esos consumidores.
- Dónde quedó: sin cambios de código.

### H6.S1.M10 (kong) — intermitente de `invitacion.e2e.ts`
- Qué anda: sobre `dev`, `--repeat-each=60` 60 passed; otros 60 con 4 bucles de CPU 60 passed; `test:e2e` completo 36 passed; sonda de la secuencia del trace de CI 0/360 bajo carga (`evidencia/H6S1M10-*.txt`).
- Qué no anda: la causa sigue sin demostrarse; no se reproduce en local, solo existe el trace de CI.
- Qué falta exactamente: probar la barrera de dos `requestAnimationFrame` en el CI con `--repeat-each=50`, con y sin ella.
- Dónde quedó: sin cambios de código (arreglo especulativo prohibido, regla 10 fase 5).

## Pendiente
Ninguna fila de la tarea quedó sin abrir. H3.S3.M8 y H3.S8.M7 son de Pablo y no se tocaron.

## Evidencia
Índice de `evidencia/`: `H1S4M1-flutter-unidad.txt`, `H0S1M2-stack-local.txt`, `H2S1M3M5-consultas.txt`, `H2S1M6-grupos-cu20.txt`, `H6S1M10-*.txt` + `H6S1M10-sonda.mjs`, `gates-generadores.txt`, `gate-generateOpenApiClients.txt`.

```text
$ flutter test …            → 00:03 +32: All tests passed!   rc=0
$ readiness ×17             → {"status":"UP"} en aportes … transparencia
$ gradle grupos CU20        → BUILD SUCCESSFUL (32 + 19 tests, 0 fallos)
$ playwright --repeat-each=60 → 60 passed (1.6m) · con carga 60 passed (2.7m) · e2e completo 36 passed
$ sonda trace CI            → capturas=360 fallos=0
```

## No cubierto
- `CampoMonto`: prueba en dispositivo físico.
- Stack local: `/actuator/health` completo (no expuesto), humo por gateway, llamadas entre servicios con credencial real, MinIO original de quay.io, recorrido en TEST.
- Flutter: goldens de otras pantallas (solo los de átomos).
- Peldaño 6 (`REGRESSION_VERIFIED`) no alcanzado en ninguna fila.

## Desvíos del plan
- H1.S4.M1 y H0.S1.M2 requirieron instalar Flutter 3.44.8 fuera del repo y construir el stack con un Dockerfile de ensayo (CA del proxy); ninguno entra al repo.
- No se tocó código: las cinco filas abiertas dependen de decisiones o de acceso que esta sesión no tiene.

## Riesgos residuales
- H1.S2.M2: el reparto de una disolución sigue saliendo de importes del cliente (regla 91.1.5) hasta H3.S3.M6.
- Las cuentas 9.x y `RESERVA_RESPALDO` conviven con el recargo por mora.

## Decisiones y ambigüedades
- Cuenta contable del recargo por mora (a Pablo/contabilidad).
- Destino de CU-93, `publicidad` y la sustitución automática tras D25 (a Pablo).
- Qué importe vale en una disolución (a Pablo/contabilidad).
- Procesos al cerrar: sin servidores ni navegadores en marcha; el contenedor `aportaya-postgres` se baja al terminar.
