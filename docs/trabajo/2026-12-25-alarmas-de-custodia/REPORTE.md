> **AVANCE: 4 / 5 — 80 % (la quinta, descartada). ALR-33 y ALR-34 entran APAGADAS.**

# Reporte — Alarmas de custodia (ALR-33 y ALR-34)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h22`, sobre `-h17` (`d166e2150`) y la de E16 (`170d3a8f9`)
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una regla puede fijar su tiempo sostenido: estas dos avisan a las 15 vueltas seguidas y no a las 14 | `python3 -B test_avisos.py` | PASS, 34 pruebas |
| H1.S1.M3 | ALR-33 (crítica) y ALR-34 (alta), a Tesorería y Contabilidad, con su procedimiento | `:plataforma:comun-pruebas:test`, `contractTest`, `testBarrido` | PASS, 70 / 26 / 10 |
| H1.S1.M4 | Suenan y se apagan contra la base real, contando como `rol_alarmas` | `bash despliegue/ensayos/alarmas/ensayo_custodia.sh` | PASS, [ensayo.txt](./evidencia/ensayo.txt) |
| H1.S1.M5 | Una regla con `apagada: <motivo>` no se evalúa ni avisa, y el log lo dice al arrancar | `python3 -B test_avisos.py` | PASS |

## A medias
Ninguna.

## Pendiente
- **Encender ALR-33 y ALR-34.** Falta que R1 apruebe el cálculo corregido de E16 (`170d3a8f9`), que ya descuenta 1.2.02 y no deja que una
  cuenta en negativo tape el faltante de otra; los dos casos están en el ensayo. Se encienden borrando las dos líneas `apagada`.
- H1.S1.M2, `DESCARTADO`: una variable decidía si lo cobrado en camino respalda. E16 definió que respalda siempre y se sacó.
- ALR-35 (devoluciones de más): espera la función de E11.

## Evidencia
[ensayo.txt](./evidencia/ensayo.txt): libro vacío, cuadrado con comisión, cuota cubierta por el fondo, fondo que cubre sin tener plata, fondo sobregirado, pago del moroso en camino, falta un centavo, sobra un centavo y
contraasiento. Artifact de capturas: ninguno, sin cambio visual.

[esquema-sobre-base-existente.txt](./evidencia/esquema-sobre-base-existente.txt): el esquema de toda la cadena (#1092, #1094 y esta) se aplica sobre una base de dev y una
de test con datos. R1 encontró que no se podía: `incidente_operativo.origen_evento` y `origen_id` no estaban en `COLUMNAS_AGREGADAS`.

**Seguridad (90.6).** Amenaza: que la alarma revele importes o abra las cuentas. Control: la función devuelve cuántas monedas, y `rol_alarmas` no
puede leer las cuentas (prueba de E16, `CU24DiferenciaDeCustodiaTest`). Riesgo residual: ninguno conocido.

**Dinero (91.6).** No mueve plata: lee saldos que el libro ya tiene.

## No cubierto
- El aviso llegando a la campana con los servicios levantados: el envío es el mismo que ya usan las demás alarmas.
- El correo a los superusuarios: sigue apagado hasta que identidad tenga la operación.

## Desvíos del plan
Se agregó H1.S1.M5: la orquestadora pidió que entren apagadas hasta aprobar el cálculo.

## Riesgos residuales
- Mientras lo cobrado en camino respalde, un faltante del recaudador que nunca liquida no se ve con esta alarma.
- Los que declara E16 en su función: el traspaso de comisiones a la empresa y el cierre de año.

## Decisiones y ambigüedades
- Los 15 minutos los pidió E16; son provisorios como los demás límites.
- Lo cobrado en camino respalda en todos los ambientes (E16). A confirmar con Contabilidad.
