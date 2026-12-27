> **AVANCE: 10 / 10 — 100 %.**

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: local, sobre `9acea03e6`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | «Mis compras» trae `categoriaCodigo`; vacío si el producto no tiene categoría | `integrationTest --tests '*CU139CompraRolReal*'` | PASS, con el rol real de la base |
| H1.S1.M2 | Publicidad 5.2.0: un campo opcional y anulable | `webTest --tests '*MisCompras*'` | PASS |
| H2.S1.M1 | Un error de validación no suelta la clave de un retiro en duda | `yarn workspace @aportaya/portal-socios test` | PASS, 175 |
| H2.S1.M2 | Ante un retiro igual, el portal pregunta y manda `esOtro` solo si la persona lo confirma | la misma y `playwright test` | PASS, 64 recorridos; capturas miradas |
| H3.S1.M1 | La prueba de dos moderadores prepara todo antes y tiene plazo | `integrationTest --tests '*ProductoCorregido*'` | PASS |
| H4.S1.M1 | El tope del paquete se contesta con su código (entregado aparte, en 9ef3ee24e) | `integrationTest --tests '*TopeDelPaquete*'` | PASS |
| H4.S1.M2 | Buscar con el carácter nulo da 400 `AP-CU140-04`, sin tocar la base | `integrationTest --tests '*CU140*'` | PASS |
| H4.S1.M3 | Núcleo mudo durante todo el plazo: la compra cerrada se sigue mirando y el saldo se devuelve cuando contesta | `integrationTest --tests '*SaldoDeCompraCerrada*'` | PASS |
| H4.S1.M4 | Dos confirmaciones a la vez de una planilla reciben la misma respuesta | `integrationTest --tests '*CU144*'` | PASS; sin el arreglo, falla |
| H4.S2.M1 | El error del formulario recibe el foco (entregado aparte) | `yarn test` del portal | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro de este plan

## Evidencia
```text
publicidad: integrationTest 446 · webTest 208 · test 137 · contractTest 23 · testBarrido 2, fallos 0
verificar_boveda, criterios, seguridad, matriz_negativa, narrativas: salida 0 · sin cambios de esquema
```
- Artifact de capturas: `portal-socios-capturas`, del CI, cuando haya PR

## No cubierto
- El ícono en la app (V1).
- `AP-CU11-25` contra núcleo real: se probó con un doble del contrato 3.33.0 de E1 (#1181).

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- El código es el de la categoría de hoy, no el del día de la compra: si el negocio la cambia, cambia el ícono.

## Decisiones y ambigüedades
ninguna

## Para retomar (2026-12-26)
- Aprobado por R2 hasta 5502edc47, que ya está en la última unión (paso 1 de TEST). Lo de encima, hasta f9bfcc68c, está probado sobre
  26e19ad9f (publicidad 162, 215 y 519; portal 182 y 70 en navegador; 0 fallas) y espera a R2 y R3 (paso 2).
- Contrato de publicidad: 5.2.0 si entra antes que lo de E7, que lleva 6.0.0.
- Falta: con la pieza de E7 en la unión, repetir el chat del negocio y el recorrido completo con
  `docs/trabajo/2026-12-25-e3-reverso-de-compra/recorrido/market.py`; poner `esOtro` encima del cambio de E9 en el retiro; medir
  el almacén de archivos detenido, congelado y lento contra el corte del gateway.
- Sin empezar: el código del reclamo (CU-176), con ficha y contrato propuesto ya escritos.
- Del usuario: correo y teléfono de contacto para el portal; plazos del reclamo.
