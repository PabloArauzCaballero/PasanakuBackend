> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Alarma del control diario de saldos contables (condición 68)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h17`
- Peldaño alcanzado: `TESTED`, con las reglas reales contra PostgreSQL. No se corrió el control de E15 de punta a punta.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | ALR-27 (crítica): algún saldo no da lo que suman sus movimientos. ALR-28: el control lleva más de 26 horas sin correr, o nunca corrió | [alarmas.txt](./evidencia/alarmas.txt) | PASS |
| H1.S1.M2 | ALR-29: no se puede comprobar de quién es una cuenta de cobro | [alarmas.txt](./evidencia/alarmas.txt) | PASS |
| H1.S1.M3 | Tres procedimientos y los contratos de alarmas | `comun-pruebas`, sin fallas | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
- [alarmas.txt](./evidencia/alarmas.txt). `rol_alarmas` lee cuántas cuentas difieren, no cuáles ni cuánto.
- Capturas: ninguna, sin cambio visual. No mueve dinero.

## No cubierto
- El control de E15 corriendo de verdad: las filas de la prueba son sintéticas.
- ALR-29 con el contador real: llega con la `-h11` de E5.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- El día que se instala, ALR-28 suena hasta la primera madrugada. Está dicho en su procedimiento.
- La unión con la rama de E15 trae seis fallas en `verificar_criterios.py` y una en `verificar_seguridad.py`, todas de sus archivos.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Umbrales de ALR-28 y ALR-29 | 26 horas; dos tramos de 5 minutos | Se ajustan con uso real |
