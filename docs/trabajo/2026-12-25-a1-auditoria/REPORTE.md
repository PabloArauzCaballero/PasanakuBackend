> **AVANCE: 31 / 33 — 93,9 %.**

# Reporte — A1: auditoría y matriz de tres escenarios

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-recorridos-20261227`
- Escrito por la sesión de cierre de recorridos, que solo ejecutó H4.S2.M1–M2, H4.S3.M2 y M11, y H4.S4.M6–M7.
  El resto del estado se toma del plan: **su evidencia no se volvió a comprobar.**
- Peldaño del trabajo: el de su fila más baja (A MEDIAS); no se declara cerrado.

## Completado
Cada fila HECHO y su salida están en el [PLAN.md](./PLAN.md). Las que corrió esta sesión (dev 84c61c883, datos sintéticos):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H4.S2.M1 | Retirar, feliz/peor/límite | `guiones/retiro_cuentas.py` | [salida](../2026-12-27-cierre-recorridos/evidencia/retiro.txt) |
| H4.S2.M2 | Pagar a un negocio | recorridos de T2 | [salida](../2026-12-27-cierre-recorridos/evidencia/pagar-negocio.txt) |
| H4.S3.M2 | Umbral de reporte por HTTP | `guiones/umbral_uif.py` | [salida](../2026-12-27-cierre-recorridos/evidencia/umbral-uif.txt) |
| H4.S4.M6 | Devolución del fondo | recorrido manual | [salida](../2026-12-27-cierre-recorridos/evidencia/fondo-devuelto.txt) |
| H4.S4.M7 | Comisión devengada y devuelta | `guiones/comision_devuelta.py` | [salida](../2026-12-27-cierre-recorridos/evidencia/comision-devuelta.txt) |

H4.S4.M5 figura HECHO **contra un doble** (CU-193 no estaba en `dev`).

## A medias
### H4.S3.M11 — Ciclo de grupo con cuota por QR externo
- Qué anda: registro del umbral al sumar y primera entrega con el pozo entero.
- Qué no anda: la cuota por QR externo no se puede iniciar en `dev`.
- Qué falta exactamente: publicar la emisión de la orden de cobro y repetir el guion.
- Dónde quedó: `2026-12-27-cierre-recorridos/guiones/grupo_umbral.py`.

### H4.S4.M8c — Seis escenarios sobre la base actualizada
- Qué anda: lo que el plan detalla en la fila.
- Qué no anda: el recorrido de recuperar la clave quedó frenado, según la fila.
- Qué falta exactamente: completar los escenarios que la fila deja abiertos.
- Dónde quedó: rama de prueba local de la sesión A1; no la tengo.

## Pendiente
ninguna

## Evidencia
La de esta sesión, enlazada arriba. La de las demás filas la cita el plan y está en parte fuera del repositorio.

## No cubierto
- Las filas que no ejecutó esta sesión.

## Desvíos del plan
- Los de H4.S2–S4 de esta sesión están en el [reporte del cierre](../2026-12-27-cierre-recorridos/REPORTE.md).

## Riesgos residuales
- Los encabezados «Estado:» de hitos y subtareas del plan están desactualizados respecto de sus filas.
- El arreglo de comisiones (`ced60d636`) todavía no está en `dev`.

## Decisiones y ambigüedades
- «Necesito un grafana y» quedó cortado en el pedido original (registrado en el plan); hay que preguntarlo a quien lo pidió.
