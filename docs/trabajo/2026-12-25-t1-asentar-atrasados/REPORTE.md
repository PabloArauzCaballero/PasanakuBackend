> **AVANCE: 7 / 7 — 100,0 %.**

# Reporte — Volver a asentar hechos viejos que Kafka ya no guarda

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h21`
- Peldaño de evidencia: `VERIFIED` en local. Faltan la revisión de R5, el CI y el ensayo en un ambiente completo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contar no escribe nada; sin el número exacto, quién y motivo, no se publica ninguno | `ReenvioDeAtrasadosRepositorioTest` | PASS |
| H1.S1.M2 | El mensaje original venció en un Kafka real por su retención y volvió desde la bandeja con el mismo sobre, a su tema propio | ídem | PASS |
| H1.S1.M3 | Cortada una y dos veces, sigue donde quedó, sin saltear ni repetir; 1.203 en orden | `ReenvioCortadoRepositorioTest` | PASS |
| H1.S1.M4 | Solo los tres oyentes de asientos leen esos temas, y lo que se puede reenviar es exactamente lo que se lee | `AtrasadosContratoTest` | PASS |
| H1.S1.M5 | De la bandeja al asiento con servicio, rol, broker y base reales: un asiento por hecho, también al repetir | `CU24AtrasadosKafkaTest` | PASS |
| H1.S2.M1 | Tabla `corrida_de_atrasados`; quién, por qué y qué no se reescriben | `esquema_sobre_base_existente.sh` desde dev `09133123a` | iguales |
| H1.S2.M2 | Procedimiento con la consulta previa; 9 temas y sus 9 `.DLT` provisionados | `listar_topicos.py` | 18 |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
comun-mensajeria: check verde
integrationTest completos: nucleo-financiero 978/0 · tarifas 224/0 · garantia 278/0 · entregas 286/0 (pruebas/rojas)
sabotajes: 8 de 8 en rojo (evidencia/sabotajes.txt)
```
**Regla 91.6.** Asiento generado en `CU24AtrasadosKafkaTest`: debe 10,00 a comisiones por cobrar, haber 10,00 a ingreso; suma 10,00 = 10,00.
Idempotencia: el mismo hecho enviado dos veces deja un asiento y una marca. Cuadre: la suma se lee del mayor. Reversa: la hace el
oyente de siempre, sin cambios; acá solo cambia el tema por el que llega. Redondeo: no se calcula ningún importe.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El proceso completo contra un servidor: lo ensaya D1/T1 en el ensayo del pase.
- De punta a punta se probó la comisión devengada; los otros ocho temas, por contrato (mismo oyente, mismo método).
- Una reversa y su hecho reenviados a la vez: el procedimiento pide mandarlos por separado.

## Desvíos del plan
- El reproceso de la cola muerta rechazaba los temas `.atrasados`: se amplió, con su prueba.
- `nucleo-financiero` necesitó `commons-codec` en pruebas para levantar Kafka, igual que otros cinco servicios.

## Riesgos residuales
- Dos corridas del mismo rango a la vez no duplican asientos, pero pierden el orden.
- Si el consumo de asientos sigue apagado, lo reenviado también vence en el tema nuevo: el procedimiento lo pide antes.

## Decisiones y ambigüedades
- El asiento queda con la fecha en que se asienta, no con la del hecho. Lo confirma contabilidad antes de usarla.
- Un tema por tipo y no uno solo: cada oyente recibe solo lo suyo, y `fondo_devuelto` le llega a los dos que corresponde.
