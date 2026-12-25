> **AVANCE: 10 / 10 — 100 %.**

# Reporte — Avisar a quien le toca cobrar y no tiene cuenta de cobro (E12 · condición 170)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h22`, encima de #1114 (`21e11fb22`)
- Peldaño: `VERIFIED` en `entregas` y `notificaciones`, con `grupos` simulado; `TESTED` en la app
- **Necesita la entrega automática encendida**, como los demás avisos de la entrega: hoy lo está en TEST y no en producción

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `entregas` sigue cada período desde que se abre; también encuentra los pozos que ya esperaban | `CobroSinCuentaRepositorioTest` | PASS |
| H1.S1.M2 | Avisa hasta cinco días antes, cuando el pozo ya espera y tres días después; una vez cada uno, y nada más | el mismo | PASS |
| H1.S1.M3 | Si la cuenta está en la espera de seguridad dice desde cuándo se puede usar; si falta verificarla, lo dice | el mismo | PASS |
| H1.S1.M4 | Si el turno pasa a otra persona después del primer aviso o del recordatorio, a la nueva se le avisa desde el principio | `CobroSinCuentaOtroTitularRepositorioTest` | PASS |
| H1.S1.M5 | Los períodos vencidos sin pozo completo no le quitan el lugar al que espera | el mismo | PASS |
| H1.S2.M1 | Cinco avisos obligatorios, sin importe: en la app, por teléfono y por correo si no hay teléfono | `AvisosDeCobroSinCuentaRepositorioTest` | PASS |
| H1.S2.M2 | Si se pide el pago o se carga la cuenta con el aviso en cola, no suena | el mismo | PASS |
| H1.S2.M3 | El aviso abre «Mi cuenta de cobro» | `ruta_del_aviso_test.dart` | PASS |
| H1.S3.M1 | Recorrido con los dos servicios, Kafka y PostgreSQL | `evidencia/recorrido.txt` | PASS |
| H1.S3.M2 | Regresión | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
1. tres turnos y sus periodos abiertos; vencen en 4 dias. La persona 2 tiene la cuenta lista. notificaciones esta apagado
    persona 1: ANTES FALTA
    persona 3: ANTES FALTA
2. la persona 3 carga la cuenta y queda en la espera de seguridad; los tres pozos se completan
    persona 1: ANTES FALTA, RETENIDO FALTA
    persona 3: ANTES FALTA, RETENIDO EN_ESPERA
3. se enciende notificaciones: avisos guardados antes 0
    persona 1 · Cargá tu cuenta de cobro · 25/12/2026 12:35 · Se acerca tu turno y todavía no tenés una cuenta de cobro lista. Cargala en la app, en «Mi cuenta de cobro», para poder recibirlo.
    persona 1 · Falta tu cuenta de cobro · 25/12/2026 12:35 · Para recibir tu turno hace falta una cuenta de cobro, y todavía no tenés una lista. Cargala en la app, en «Mi cuenta de cobro».
    persona 3 · Cargá tu cuenta de cobro · 25/12/2026 12:35 · Se acerca tu turno y todavía no tenés una cuenta de cobro lista. Cargala en la app, en «Mi cuenta de cobro», para poder recibirlo.
    persona 3 · Tu cuenta de cobro está en la espera de seguridad · 25/12/2026 12:35 · Tu cuenta de cobro está en la espera de seguridad y se puede usar desde el 27/12/2026 12:35. No tenés que hacer nada.
4. los mismos eventos otra vez
    avisos guardados: 4
5. pasan tres dias (se adelanta la fecha guardada del aviso)
    persona 1: ANTES FALTA, RETENIDO FALTA, RECORDATORIO FALTA
    persona 3: ANTES FALTA, RETENIDO EN_ESPERA
    avisos guardados: 5
6. lo que ve Tesoreria: medida no expuesta sin sesion
7. colas de fallos: 0 mensajes
```
```text
entregas 526 (después de la revisión de R2), notificaciones 555, 0 fallos · barrido de todos los módulos y formato 0 · nueve controles 0
```
- **Entre servicios (regla 98.8).** `grupos` → `entregas` → `notificaciones`, por Kafka. Con `notificaciones` apagado los avisos llegan
  al encenderlo, uno cada uno. Si `grupos` no responde, no sale nada y se reintenta a la hora siguiente.
- **Dinero (regla 91.6).** No mueve ni calcula importes, y ningún texto los lleva.
- Artifact de capturas: ninguno, sin cambio de pantallas.

## Seguridad (regla 90.6)
1. **Amenaza:** que el aviso, o su falta, le diga a una persona que tiene una retención; que lo reciba quien ya no es dueño del turno.
2. **Control:** el aviso depende solo de sus cuentas (`CuentaParaCobrar`); `AvisarCobroSinCuenta` no consulta retenciones. Antes de publicar se le pregunta a `grupos` de quién es el turno.
3. **Prueba:** `otraRazonNoCambiaNada` y `cuandoNoSale`, en `CobroSinCuentaRepositorioTest`.
4. **Riesgo residual:** abajo.

## No cubierto
- El recorrido con Kafka es anterior a la corrección del cambio de titular, que se probó contra PostgreSQL.
- `grupos` real: en el recorrido lo reemplaza un doble de su consulta, y los pozos se escribieron en la base. En las pruebas, la entrega la arma el código real.
- El paso de los tres días se simuló cambiando la fecha guardada.
- Teléfonos y correos reales. En la app corrió la prueba del destino; las demás las corre CI.

## Desvíos del plan
- Se agregó el caso «falta verificar la cuenta»: el pedido no lo nombraba y decirle «cargá tu cuenta» a quien ya la cargó sería falso.

## Riesgos residuales
- Si el pago se pidió y el banco lo rechazó por la cuenta, este aviso ya no sale para ese turno: la persona recibe el de «no pudimos enviar tu entrega».
- Tesorería ve estos casos en la medida `aportaya.entregas.turnos_sin_cuenta_de_cobro` y en la lista de entregas, que muestra el estado pero no el motivo. Falta el tablero o la alarma (E6).
- Al encenderlo por primera vez avisa de todos los pozos que ya esperan, hasta 200 por hora.
- A quien tiene la cuenta suspendida también le llega: es la misma regla para todos.

## Decisiones y ambigüedades
- **Cinco días antes**, contra el último día para pagar la cuota: es un valor sintético, configurable, a confirmar con la orquestadora.
- **El enlace** abre «Mi cuenta de cobro» y no «Cobrar mi turno»: es la misma cuenta y no necesita saber el grupo.
- **El correo** es respaldo del teléfono, como en todos los avisos.
- **El recordatorio** sale solo si sigue faltando la cuenta: a quien solo tiene que esperar no se le insiste.
