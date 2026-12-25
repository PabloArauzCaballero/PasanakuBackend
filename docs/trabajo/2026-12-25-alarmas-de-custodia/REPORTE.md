> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Alarmas de custodia (ALR-33 y ALR-34)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h22`, sobre `-h17` (`d166e2150`) y la de E16 (`6d3660843`)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una regla puede fijar su tiempo sostenido: estas dos avisan a las 15 vueltas seguidas y no a las 14 | `python3 -B test_avisos.py` | PASS, 36 pruebas |
| H1.S1.M2 | Lo cobrado en camino respalda solo con `ALARMAS_EN_CAMINO_RESPALDA=true`; vacío o mal escrito, no | mismo comando | PASS |
| H1.S1.M3 | ALR-33 (crítica) y ALR-34 (alta), a Tesorería y Contabilidad, con su procedimiento | `:plataforma:comun-pruebas:test`, `contractTest`, `testBarrido` | PASS, 70 / 26 / 10 |
| H1.S1.M4 | Suenan y se apagan contra la base real, contando como `rol_alarmas` | `bash despliegue/ensayos/alarmas/ensayo_custodia.sh` | PASS, [ensayo.txt](./evidencia/ensayo.txt) |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan. ALR-35 (devoluciones de más) espera la función de E11.

## Evidencia
[ensayo.txt](./evidencia/ensayo.txt): libro vacío, cuadrado con comisión, cobrado en camino con y sin la variable, falta un centavo, sobra un centavo y
contraasiento. Artifact de capturas: ninguno, sin cambio visual.

**Seguridad (90.6).** Amenaza: que la alarma revele importes o abra las cuentas. Control: la función devuelve cuántas monedas, y `rol_alarmas` no
puede leer las cuentas (prueba de E16, `CU24DiferenciaDeCustodiaTest`). Riesgo residual: ninguno conocido.

**Dinero (91.6).** No mueve plata: lee saldos que el libro ya tiene.

## No cubierto
- El aviso llegando a la campana con los servicios levantados: el envío es el mismo que ya usan las demás alarmas.
- El correo a los superusuarios: sigue apagado hasta que identidad tenga la operación.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Si TEST no carga `ALARMAS_EN_CAMINO_RESPALDA=true`, ALR-33 suena siempre en TEST.
- Los que declara E16 en su función: el traspaso de comisiones a la empresa y el cierre de año.

## Decisiones y ambigüedades
- Los 15 minutos los pidió E16; son provisorios como los demás límites.
- Si lo que va en camino respalda en producción: hoy no. A confirmar con Contabilidad.
