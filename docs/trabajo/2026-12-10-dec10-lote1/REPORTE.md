> **AVANCE: 5 / 5 — 100,0 %.** (filas de la lista de este lote, calculado como filas HECHO / filas asignadas)

# Reporte — dec10 lote1 (BOLA y matriz negativa)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec10-lote1-20261210`
- Peldaño de evidencia alcanzado: `TESTED` (organizador contra Postgres 16 real; matriz estática). Sin E2E de punta a punta entre `organizador` y un `grupos` real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| plan-correcciones H1.S2.M3 | Matriz negativa 310 con prueba, 0 huecos; BOLA de `aprobarTarea`/`anotarEjecucion` cerrado | `python3 scripts/verificar_matriz_negativa.py` | PASS, `evidencia/matriz.txt` |
| tanda2-l3l5 H1.S2.M1 | ídem (lote completo en 0 huecos) | ídem | PASS |
| dec7-corr-h12 H1.S1.M2 | ídem, tope en 0 | ídem | PASS |
| dec4-correcciones H1.S1.M3 | huecos de `grupos`, `identidad`, `inversiones`, `nucleo-financiero`, `cumplimiento`, `kyc` en 0 | ídem | PASS |
| dec6-tanda2-a H1.S1.M3 | espejo de l3l5 H1.S2.M1 | ídem | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/matriz.txt`: `TOTAL con=310 huecos=0` y `--self-test` 3 niveles PASS.
- `evidencia/organizador-tests.txt` y resultados Gradle: `:servicios:organizador:test` + `webTest`, 87 pruebas, 0 fallos.

## Hallazgo real corregido
El árbol integrado `pablo/tren5-20261210` NO compilaba: `CU96EjecutarTarea` llamaba `administradores.consultar(...)` (diseño de lote1) pero la interfaz `AdministradoresDeGrupo` era la de lote5 (`administra`). Arreglo mínimo: la interfaz ofrece ambas (`administra` y `consultar` por defecto con la respuesta de tres valores); el guardián del caso de uso omite backoffice/sistema igual que `AdministradorDelGrupo`; el doble de ensayo implementa el método nuevo. Ningún test borrado ni debilitado.

## No cubierto
- Contra un `grupos` real (solo dobles declarados y `AdministradoresDeGrupoPorHttpTest`); la matriz es estática.
- La doble guardia (controlador + caso de uso) hace dos consultas a `grupos` por operación: costo conocido, sin medir.
- Resto de gates del PR ver abajo.

## Desvíos del plan
Las filas pedían escribir pruebas de huecos; ya estaban en 0 por lotes previos, se verificó y se arregló la compilación rota.

## Riesgos residuales
Dos diseños de guardia coexisten (controlador y caso de uso); conviene dejar uno. Servicio `organizador` con retiro previsto (D25).

## Decisiones y ambigüedades
Supuesto a confirmar con Pablo: titular de la tarea = quien administra su grupo según `grupos`; backoffice y sistema no se preguntan.
