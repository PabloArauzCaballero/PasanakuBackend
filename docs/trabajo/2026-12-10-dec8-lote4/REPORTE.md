> **AVANCE: 1 / 14 — 7,1 %.** (filas del lote 4 en `HECHO`; las otras 13 siguen `A MEDIAS` con sus cuatro respuestas en su plan.)

# Reporte — dec8 lote4

- Fecha: 2026-12-10 · Rama: `claude/dec8-lote4-20261210` (sobre `pablo/tren3-20261210`) · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: H1.S1.M7 `VERIFIED` (stack observado sano); H1.S1.M3 `TESTED` (pruebas dirigidas verdes + 1 hallazgo rojo no commiteado); el resto sin cambio de código.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M7 | Stack local: 17 servicios + gateway `healthy` | `bash despliegue/ensayos/ciclo_central_stack.sh --sin-build` · `docker compose ps` | rc=0, «servicios healthy: 18/18»; `evidencia/H1.S1.M7-*` |

## A medias
### H1.S1.M3 — matriz negativa (12 → 2 huecos)
- Qué anda: `auditoria.descargarExportacion` (`CU58DescargaAjenaTest` 1/1, base real), `grupos.canjearInvitacion` (`CU69CanjeTest` 11/11 base real; `CU69CanjeOrdenWebTest` 4/4), 7 de `publicidad` (`RecursoAjenoDeResenasWebTest` 6/6, `RecursoAjenoDelSocioWebTest` 2/2; caso de uso sustituido, declarado). `verificar_matriz_negativa.py`: 287 con prueba / 2 huecos; tope bajado.
- Qué no anda: `organizador` `aprobarTarea` y `anotarEjecucion` — BOLA real (otro usuario aprueba/anota en la tarea ajena). Prueba real escrita, falló 2/2, no se commiteó (`evidencia/H1.S1.M3-hallazgo-organizador.md`).
- Qué falta exactamente: decisión de Pablo sobre el dueño de la tarea (¿organizador del grupo?, dato en `grupos`) y luego el control + la prueba.
- Dónde quedó: rama arriba, compila.

### H14.S1.M1 — ciclo feliz
- Qué anda: stack sano; `ciclo_central_recorrido.py` P1 (alta+KYC) PASS.
- Qué no anda: P2 `POST /grupos` → 403 AP-SEG-01. `GRUPO_CREAR` solo lo tiene el rol ORGANIZADOR (`sql/60_semillas/10-roles-y-permisos.sql:185`; consulta en `evidencia/H14.S1.M1-quien-tiene-GRUPO_CREAR.txt`) y tras D25 nada lo asigna. Hallazgo de producto/permisos.
- Qué falta exactamente: decisión de permisos (Pablo); luego P2–B-58 y la re-especificación del arnés H14 (respaldo retirado).
- Dónde quedó: sin cambios de producto.

### Resto (H3.S1.M4, H12.S1.M2, H12.S1.M4, H14.S1.M4, H14.S1.M5, H2.S2.M2, H3.S3.M1, H4.S1.M1, H6.S3.M4, deep-link H3.S1.M2, recarga H3.S1.M3)
Sin cambio de evidencia; motivo por fila en su plan: hardware/iPhone de Pablo (H12.S1.M4, H2.S2.M2, deep-link, recarga), clientes/capturas/Flutter/Prometheus/navegador no ejercitados en esta tanda (resto). No se hizo trabajo de navegador ni Prometheus por tiempo, no por bloqueo externo.

## Pendiente
Ninguno fuera de lo anterior.

## Evidencia
`docs/trabajo/2026-12-10-dec8-lote4/evidencia/`: `H1.S1.M7-docker-compose-ps.txt`, `H1.S1.M7-stack-sin-build.log`, `H14.S1.M1-recorrido-*.txt`, `H1.S1.M3-hallazgo-organizador.md`. Pruebas dirigidas: `integrationTest` auditoria (1/1), grupos (`CU69CanjeTest` 11/11), `webTest` publicidad (8/8) y grupos (4/4).

## No cubierto
Gates globales: ver sección siguiente. Ningún cliente, captura ni Prometheus. La prueba de publicidad usa el caso de uso sustituido (mapeo HTTP), no la base.

## Desvíos del plan
Se tocó `despliegue/ensayos/ciclo_central_stack.sh` (faltaban transparencia/kyc/conversaciones, contador fijo, JWKS en el gateway). Las dos pruebas de organizador no se commitearon.

## Riesgos residuales
BOLA abierto en `organizador` (2 operaciones). Rol/permiso `GRUPO_CREAR` inalcanzable para un creador con KYC (rompe D25 en el stack real).

## Decisiones y ambigüedades
- ¿Dueño de `tarea_automatizada`? Supuesto: ninguno tomado. Confirmar con Pablo.
- ¿Quién recibe `GRUPO_CREAR` tras D25? Ninguno tomado. Confirmar con Pablo.
- JWKS: se verifica en identidad, no en el gateway (supuesto por ADR-060; confirmar).
