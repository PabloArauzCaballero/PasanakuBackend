# Plan — Transferir dice la verdad cuando no puede, y un aviso si cambia la cuenta del negocio

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: #1052 · Origen: tres P2 de A1, la condición 79 (T1) y el acuerdo con E12
- Resultado observable: quien transfiere entiende por qué no se pudo; una transferencia ya no se lleva la plata de una cuota que sigue impaga; el negocio se entera si cambia la cuenta donde cobra.
- Kill-test: transferir diciendo qué cuota se paga mueve la plata y la cuota sigue pendiente.

## Alcance
- IN: los seis casos de abajo; el contrato 3.1.0 de `nucleo-financiero`.
- OUT: las pantallas (E2) y el envío del aviso (E3 y E12).
- Decisión provisional de la orquestadora (condición 83, 2026-12-25; ella la informa al usuario): transferir a un **grupo** se rechaza antes de mover nada, con un mensaje que lleva a pagar la cuota. Las viejas se listan, no se tocan.
- Quién lo usaba (buscado en el repo): solo la app, en la pantalla de transferir (`pantalla_transferir.dart`, opción «Grupo»); E2 la retira. No lo usan la web, el backoffice, ningún otro servicio, ninguna tarea programada ni el guion de carga (usa alias).

## H1 — Ningún mensaje falso y ninguna plata sin destino
**CA:** Dada una transferencia que no puede hacerse, entonces la persona lee el motivo real y su saldo no cambia. **DoD:** pruebas con el rol real y regresión. **Estado:** HECHO

### H1.S1 — Los casos
**CA:** cada uno con su código y sin mover saldo. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | «No se pudo comprobar» no es «no existe» | AP-CU12-19 si `grupos` no contesta; AP-CU12-02 solo si contestó que no existe | `*ResolverDestino*`, `*HechosPorHttpAlias*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Transferirse a una misma | AP-CU12-21 | `*CU12TransferenciaConfirmada*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Importe cero y texto con caracteres de control | AP-CU12-22 y 400 | `*CU12TransferenciaConfirmada*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Transferencia que dice qué cuota paga (condición 79) | AP-CU12-23, sin mover nada; ningún cliente manda ese campo | `*CU12Test*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Aviso al registrar o cambiar la cuenta del negocio | Uno por alta y uno por cambio; ni el reintento ni el rechazo avisan; sin número ni titular | `*CU149CuentaDelNegocio*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M6 | Transferir a un grupo (condición 83) | AP-CU12-24 al consultar y al enviar, aun confirmada; repetir una vieja devuelve la original; consulta para Tesorería en `docs/operacion/transferencias-a-grupos-sin-cuota.md` | `*CU12TransferenciaConfirmada*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M7 | Regresión de `nucleo-financiero` | 0 fallas | los cinco corredores | HECHO (`evidencia/pruebas.txt`) |
