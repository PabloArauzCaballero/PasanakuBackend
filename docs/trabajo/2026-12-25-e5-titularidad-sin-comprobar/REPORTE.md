# Reporte — «No pudimos comprobarlo» no es «no coincide» (CU-18)

> **AVANCE: 4 / 4 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h11` (encima de `-h9`, #1086)
- Peldaño de evidencia alcanzado: `TESTED`. El `kyc` de las pruebas es un servidor HTTP local, doble declarado.

Si `kyc` no contesta al registrar una cuenta de cobro, la persona lee «No pudimos comprobar los datos ahora. Tu cuenta no cambió:
probá de nuevo más tarde». Antes leía que el titular no coincidía. En los dos casos la cuenta no se registra.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «No coincide» solo sale de una respuesta de `kyc`; con 401, 403, 422, 429, 5xx, cuerpo ilegible, caída o sin credencial sale AP-CU18-19 | `TitularPorHttpTest` | PASS |
| H1.S1.M2 | La ruta responde 503 y no llama al caso de uso | `CuentasBancariasControllerWebTest` | PASS |
| H1.S1.M3 | Métrica `entregas_titularidad_sin_comprobar_total`, con su causa y sin datos de la persona | `TitularPorHttpTest` | PASS |
| H1.S1.M4 | Texto de la app, sin señalar un campo | `cobro_adaptador_test.dart` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ ./gradlew :servicios:entregas:{test,webTest,contractTest,testBarrido,integrationTest}
BUILD SUCCESSFUL
$ flutter test test/pasanaku/cobro_adaptador_test.dart
All tests passed!  (17)
```
- Artifact de capturas: ninguno; cambia un texto dentro de un aviso que ya existe.

## No cubierto
- La suite completa de la app: la corre el CI. Se corrió la del adaptador de cobro y el análisis de lo tocado.
- Contra `kyc` desplegado.

## Desvíos del plan
ninguno

## Riesgos residuales
- **La alarma todavía no avisa a nadie.** Este cambio deja la métrica; la regla va en `despliegue/alertas`, que está cambiando
  E6. Propuesta: avisar si la métrica sube en cinco minutos seguidos, y en el acto si la causa es `http_401`, `http_403` o
  `sin_credencial`, porque esas no se arreglan solas.

## Decisiones y ambigüedades
- Un 429 de `kyc` también es «no pudimos comprobarlo».
- El valor de `Retry-After` (60 segundos) es de prueba. A confirmar: orquestadora.
