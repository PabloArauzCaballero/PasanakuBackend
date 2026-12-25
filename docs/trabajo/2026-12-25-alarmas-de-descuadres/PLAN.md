# Plan — Que un descuadre o una historia alterada llegue a alguien (condición 82)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h15` · Predecesor: #1042 (última numeración de alarmas)
- Resultado observable: cuando algo no cuadra o la historia de un grupo aparece alterada, se abre un incidente en Sistemas › Incidentes y suena una alarma hasta que alguien lo resuelve.
- Kill-test: alterar un bloque sellado en la base. Hoy nadie se entera.

## Alcance
- IN: consumidor en `auditoria` que abre el incidente; control diario de las cadenas en `transparencia`; el evento de liquidación descuadrada que se pierde en `tarifas`; reglas ALR-21 a ALR-26 con su procedimiento.
- OUT: corregir el cálculo del extracto (E15, su -h8); el control diario de saldos contra el libro (condición 68, con E15); ALR-09 y la lista de compras trabadas (esperan la -h2 de E3).

## Hechos
| Hecho | Dónde |
|---|---|
| Los cinco eventos no tienen oyente | `git grep` de cada tema en `servicios/*/src/main` |
| `tarifas` publica el descuadre y lanza en la misma transacción: el evento se pierde | `CU35CerrarLiquidacion.java:129` |
| Una cadena solo se verifica si alguien consulta la ruta pública | `PublicoController.java` |
| El extracto resta las retenciones de hoy a un cierre viejo: descuadra sin que falte nada | `ExtractoRepositorio.java:57`; corregido en la -h8 de E15 |
| Ya existe la gestión de incidentes, con causa obligatoria para cerrar | CU-159 |

## Decisiones
| Decisión | Por qué |
|---|---|
| Los cinco hechos abren un incidente; la alarma cuenta los abiertos | Dos de ellos no tienen un estado que diga «resuelto»; el incidente sí, y deja la causa escrita |
| Uno solo por hecho mientras siga abierto | Consultar un extracto diez veces no son diez problemas |
| El incidente lleva identificadores, nunca importes | Regla 90.2 |
| Un control diario recorre las cadenas sin contar como consulta pública | Si no, la alarma depende de que un curioso mire |

## H1 — Lo que no cuadra llega a alguien
**CA:** Dado un descuadre o una cadena alterada, cuando el sistema lo detecta, entonces hay un incidente abierto y una alarma encendida hasta que se resuelve. **DoD:** abajo. **Estado:** HECHO

SIMULACION-65 (E3 y E15 no subieron todavía lo suyo): aceptado = el hecho abre su incidente. limite = el mismo hecho repetido, dos a la vez, reaparece después de resuelto. invalido = evento sin sobre o de un tipo que no es de la lista.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `tarifas`: el descuadre no se pierde | El cierre se rechaza igual y el evento queda | prueba con base, rojo antes | HECHO |
| H1.S2.M1 | Origen del incidente y unicidad en la base | Un solo incidente abierto por hecho | prueba con base | HECHO |
| H1.S2.M2 | Consumidor en `auditoria` | Repetido, simultáneo y reaparecido, como en la simulación | prueba con base | HECHO |
| H1.S2.M3 | Pactos de los cinco eventos | Productor y consumidor cumplen el pacto | prueba de contrato | HECHO |
| H1.S3.M1 | Control diario de cadenas | Encuentra un bloque alterado y no toca las consultas | prueba con base | HECHO |
| H1.S4.M1 | ALR-21, 22 y 23 sobre los incidentes | Suenan con uno abierto y callan al resolverlo | base real | HECHO |
| H1.S4.M2 | ALR-24 (negocio sin avisar), ALR-25 (cotización) y ALR-26 (control de cadenas detenido) | Suenan y callan con series inventadas | `ensayo_metricas.py` | HECHO |
| H1.S5.M1 | Suites, guardias, recorrido real, reporte y PR | En verde | suites | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| Falsas alarmas por el cálculo viejo del extracto | Entra después de la -h8 de E15 |
| Choque con E10, que también agrega un control diario en `transparencia` | Archivos propios; solo se toca juntos `application.yml` |
