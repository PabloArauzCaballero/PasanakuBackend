> **AVANCE: 0 / 14 — 0,0 %.** (ninguna de las 14 filas llegó a HECHO; una avanzó: H2.S1.M4, huecos 16→2)

# Reporte — dec8 lote5

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec8-lote5-20261210` (desde `origin/pablo/tren3-20261210`)
- Peldaño de evidencia alcanzado: `TESTED` para H2.S1.M4 (pruebas dirigidas contra PostgreSQL real, `testBarrido` y gates en verde); el resto `UNKNOWN`/sin cambio.

## Completado
Ninguna.

## A medias
### H2.S1.M4 (dec6-corr-h12) — huecos de la matriz negativa
- Qué anda: huecos 16→2, tope bajado. Pruebas reales nuevas: `CU69CanjeTest#canjeAjenoNoSeApropiaLaInvitacion` (recibo de otra persona o de otro grupo: 422 AP-CU69-05, sin solicitud, invitación intacta, el canje legítimo sigue) y `CU143DocumentosDelExpedienteTest#expedienteAjeno` (socio inexistente 404; clave de otro socio no escribe). 9 vínculos declarados a pruebas existentes que ya rechazan al ajeno contra la base (evidencia/h2s1m4.txt). No se tocó `EXCEPCIONES`.
- Qué no anda: `organizador` `aprobarTarea` y `anotarEjecucion` no tienen prueba negativa porque el código no valida propiedad: `tarea_automatizada` tiene `grupo_id` pero `organizador` no sabe qué grupos administra una persona; cualquier ORGANIZADOR puede aprobar/anotar cualquier tarea (hallazgo real, no probado con un test rojo).
- Qué falta exactamente: decisión de negocio (DECISION_REQUIRED, a confirmar con Pablo): puerto `AdministradoresDeGrupo` hacia `grupos` (igual que S2) o dejarlo a la función del planificador; luego implementar y escribir el test negativo.
- Dónde quedó: rama arriba, compila, gates en verde.

### Filas sin cambio de código (re-verificadas, motivo real)
- H1.S3.M1, H1.S6.M3, H1.S8.M4 (testflight), H1.S1.M4 (face-id): iPhone de Pablo.
- H7.S2.M3, H7.S2.M4 (recarga): sin Flutter/Patrol/emulador y TEST no responde (código 000).
- H1.S1.M5, H1.S1.M6 (atlas): exigen pila viva; mockear el backend no cierra (80.5.10).
- H3.S1.M5 (impl3): conteo y contract en TEST = acción destructiva sobre algo compartido.
- H1.S1.M2, H3.S1.M1, H4.S1.M1, H5.S1.M2 (corr-h12): no se cerraron por tamaño/dependencia (ver fila de cada una); NO es un bloqueo de iPhone/regulatorio, quedó trabajo hacible pendiente: H5.S1.M2 (endpoint en `grupos` + puerto + doble en tres niveles), H4.S1.M1 y H3.S1.M1 (contrato/consumidor modelo A) y H1.S1.M2 (retiro coordinado con `CONTRAER_*`).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| las 14 filas | A MEDIAS / TODO | ver arriba |

## Evidencia
Ver `evidencia/h2s1m4.txt`. Gates: `testBarrido` OK, `verificar_criterios.py` sin divergencias, `verificar_boveda.py` TODO OK, `verificar_matriz_negativa.py` 287 con / 2 huecos, `spotlessApply` sin diff, catálogos regenerados sin diff.

## No cubierto
Cadena mockeada de los 9 vínculos: no se re-ejecutaron todas las suites de publicidad, solo CU141/142/143. `generar_postman.py` imprimió una línea de detalle y no cambió el árbol.

## Desvíos del plan
Ninguno.

## Riesgos residuales
BOLA potencial en `organizador` (arriba).

## Decisiones y ambigüedades
`aprobarTarea`/`anotarEjecucion`: quién es el dueño de una tarea — confirmar con Pablo.
