> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Quien atiende un negocio: el aviso que no se pudo aplicar

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s6-archivos-20261226`
- Peldaño: verificado con PostgreSQL y Kafka reales en pruebas; sin regresión de todo el repo ni prueba en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las dos pruebas fallan con el código anterior | `integrationTest --tests '*CU155*'` | 2 en rojo · [salida](evidencia/pruebas.txt) |
| H1.S1.M2 | Un aviso que se entiende y no se aplica deja ese acceso negado, sin avanzar la versión; los siguientes se aplican | la misma | PASS |
| H1.S1.M3 | Si tampoco se puede marcar, una **baja** se reintenta sin tope y se aplica sola al arreglarse | `test`, `integrationTest` | PASS |
| H1.S1.M4 | Regresión del servicio, cobertura, formato, barrido, bóveda, criterios, regenerar | ver evidencia | PASS |
| H1.S1.M5 | ALR-60 dice qué buscar en la bitácora y cómo se corrige | `verificar_boveda.py` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[pruebas.txt](evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- La regresión de los demás servicios (no se tocó código compartido) y una prueba en TEST
- La falla se provocó con un disparador en la base; no se ejercitó una columna o tabla ausente

## Desvíos del plan
- Iba en una rama aparte; la coordinación pidió sumarlo a la rama de este encargo

## Riesgos residuales
- Si ni siquiera se puede escribir la fila, la baja se reintenta sin tope y **demora los avisos que siguen en esa partición**;
  mientras tanto ese acceso sigue como estaba. Queda un error en la bitácora en cada intento y no suma a la cola de fallidos
- Si la lectura de la réplica también falla (tabla ausente), no hay marca posible; las consultas de acceso fallan y no dejan pasar

## Decisiones y ambigüedades
- Un alta o cambio de rol que falla sobre una fila existente también la deja negada. Confirmado por la coordinación
- No hizo falta cambiar el esquema: se usa `activo`, y el reproceso lo corrige porque la versión no avanzó
