# Reporte — el ingreso que no llegaba a la billetera en modo profile

> **AVANCE: 1 / 1 — 100 %.**

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Peldaño: VERIFIED solo para el ingreso, en emulador

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Era un defecto de la prueba, no de la app | Actions, corrida 53274905248 | sin el cambio no entra; con él entra y mide |

Causa: la prueba escribía con `enterText` sin registrar el teclado simulado (`registerTestTextInput` es `false` en las
pruebas de integración). Ese texto llega con el identificador -1, que Flutter solo acepta en debug
(`services/text_input.dart`, dentro de un `assert`). En profile se descarta en silencio y los campos quedan vacíos.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/t05-perfil.txt`.

## No cubierto
Un teléfono real y el host de TEST. Los cuadros de un emulador sin GPU no miden rendimiento.

## Desvíos del plan
El experimento corrió en un flujo temporal de Actions que ya se quitó (está en el historial de la rama).

## Riesgos residuales
`t02` en adelante que escriban texto fuera de `entrar()` tienen la misma limitación en profile.

## Decisiones y ambigüedades
ninguna
