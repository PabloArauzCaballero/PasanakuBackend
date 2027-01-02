# Reporte — recarga cobrada y en revisión

> **AVANCE: 6 / 6 — 100 %.** CI del PR #1304 en verde sobre `94fb87322b`; fusionado a dev.

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-recarga-en-revision-20270101 · PR #1304
- Peldaño: TESTED (hasta `866e3192f5`, corrida 53247208633; lo posterior, en la CI de este commit). Lo visual queda verificado solo funcionalmente: no hay capturas.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El servidor informa el cobro, solo al titular, sin QR en revisión | CI, corredores 1–4 | success |
| H1.S1.M2 | 40 consultas contra un pago: nunca «en revisión» con QR | CI, corredores 1–4 | success |
| H1.S1.M3 | La app muestra «en revisión», resuelta o lo de siempre | CI, Frontend (lint, pruebas, builds) y goldens | success |
| H1.S1.M4 | El aviso abre esa recarga desde la bandeja y el push | CI, corredores y Frontend | success |
| H1.S1.M5 | Acreditado gana a anulado; con la orden acreditada o reversada no se dice «no se cobró» | CI del PR #1304 | success, corrida 53255472592 |
| H1.S1.M6 | Sin QR con lo acreditado; no se suma entre monedas; en revisión se pregunta cada 30 s, 20 veces | CI del PR #1304 | success, corrida 53255472592 |

## Orden y cobros: qué ve la persona

«Normal» es la pantalla de la orden de siempre. «Pendiente» es un cobro registrado sin resolver.

| Orden / cobros | ninguno | algo pendiente | algo acreditado (y nada pendiente) | solo anulados |
|---|---|---|---|---|
| PENDIENTE | normal, con QR | en revisión, sin QR | «ya está en tu saldo», sin QR | «el banco no lo cobró»; puede recargar |
| EXPIRADA | normal: vencida | en revisión | «ya está en tu saldo» | «el banco no lo cobró» |
| ACREDITADA | normal: acreditada | en revisión | normal: acreditada | normal: acreditada |
| RECHAZADA | normal: rechazada | en revisión | «ya está en tu saldo» | «el banco no lo cobró» |
| REVERSADA | normal: reversada | en revisión | normal: reversada | normal: reversada |

En revisión nunca hay QR, pasos para pagar ni «generar otro». Una app vieja ignora el campo y muestra «normal»; el
servidor ya no le manda el QR con algo pendiente o acreditado.

Cambio de regla frente a la primera versión: antes valía la última resolución, y una anulación posterior tapaba un
cobro acreditado. La prueba que lo fijaba se cambió.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53247208633  CI: completed / success
https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/53255472592  sobre 94fb87322b: success al 2.º intento

Rojo intermitente ajeno a este PR en el 1.er intento (trabajo 164922519821): DibujanteDeQrZxingTest «sin direccion
lleva el codigo solo» con NotFoundException, 1 de 334. Se relanzaron los fallidos una sola vez. Causa y arreglo: PR #1310.
```

## No cubierto
Teléfono real, el push entregado por el proveedor, capturas de la pantalla nueva y un recorrido contra la pila.

## Desvíos del plan
Después de un reinicio de la Mac se dejó de compilar y probar en local.

## Riesgos residuales
Una app vieja no abre la ruta nueva del aviso y sigue mostrando la orden como antes.

## Decisiones y ambigüedades
- Importe distinto al de la orden: qué hacer con esa plata lo decide el dueño.
- Con cobros en dos monedas se informa uno solo de los dos importes (el de la moneda de la orden). Confirmar: dueño.
