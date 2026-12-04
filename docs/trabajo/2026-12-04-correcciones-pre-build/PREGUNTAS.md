# Preguntas para Pablo — correcciones antes de TestFlight 4

Ya respondidas el 2026-12-04: marketplace = mercado de turnos en el grupo + tienda de aliados (D1);
web = ciclo central en este build (D2); cuenta de cobro = una, cambio con espera (D3); ejecutar con
esta cuenta (D4).

| # | Pregunta | Por qué importa | Supuesto mientras tanto |
|---|---|---|---|
| P1 | Tienda de aliados: cuando alguien compra con su saldo, ¿la plata va al aliado en el momento, al final del periodo o contra la entrega del producto? ¿Se puede devolver? ¿Hay comisión para AportaYa? | Es un movimiento de dinero: sin estas reglas no se puede escribir el asiento contable ni la reversa (regla 91). | Se muestra el catálogo; el pago queda como «Próximamente» si no existe el contrato. |
| P2 | En TEST, ¿querés un código de correo fijo para poder probar el alta sin buzón? Solo en TEST, nunca en producción. | Hoy cada prueba del alta necesita un correo real que reciba el código. | No se cambia: se prueba con un correo tuyo. |
| P3 | Días de espera después de cambiar la cuenta de cobro. | Lo pide la regla 91.3.3; no se puede inventar. | Valor configurable; se usa el que ya exista en el repo, si existe. |
| P4 | ¿Qué saldo usa la tienda: tu billetera personal o tu parte del pozo del grupo antes de cobrarla? | Gastar la parte del pozo antes de que te toque es otro producto (es un adelanto). | Billetera personal. |
| P5 | ¿Los aliados de TEST pueden ser de demostración (sintéticos y declarados como tales), o tenés aliados reales para cargar? | La regla 97.4 prohíbe presentar comercios inventados como reales. | Sintéticos, con la etiqueta de demostración. |

## Respuestas de Pablo (2026-12-04, AskUserQuestion)

- P1: **contra entrega**: el saldo queda retenido al comprar, se le paga al aliado cuando confirma la entrega, y si no entrega se libera. Comisión: **definirla después**: sin comisión ahora, con el cálculo preparado para agregarla.
- P2: **código de correo fijo solo en TEST**; en producción sigue aleatorio. Asignado a CORR-B.
- P4: **billetera personal**, nunca la parte del pozo.
- P3 (días de espera de la cuenta de cobro) y P5 (aliados reales o de demostración): sin respuesta todavía. Rigen los supuestos de la tabla.
