# Plan — El ensayo de alarmas vuelve a decir la verdad

- Fecha: 2026-12-26 · Repos afectados: este · Predecesor: condición 266 (E18), `8957640a2`, que ya tocó este archivo
- Resultado observable: `ensayo_alarmas.sh` termina en PASS con todo en orden y falla solo si una alarma anda mal.
- Kill-test: correrlo sobre una base recién sembrada.

## Alcance
- IN: los datos de partida de `despliegue/ensayos/alarmas/ensayo_alarmas.sh`.
- OUT: las reglas de las alarmas, sus umbrales y lo que el ensayo exige.
- Causa: ALR-06, ALR-25 y ALR-28 son posteriores al ensayo y suenan con razón. La base sembrada no trae correo confirmado, cotización ni control de saldos.

## H1 — Ensayo en verde sin aflojarlo
**CA:** Dada una base recién sembrada, cuando se corre el ensayo, entonces no suena nada antes de los incidentes y después suenan solo los inyectados.
**DoD:** M1 y M2.
**Estado:** HECHO

### H1.S1 — Datos de partida
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Agregar los tres datos | El ensayo termina en PASS | `ensayo_alarmas.sh` → rc 0 | HECHO |
| H1.S1.M2 | Comprobar que sigue detectando | Sacando cada dato suena solo su alarma | tres corridas del evaluador | HECHO |
