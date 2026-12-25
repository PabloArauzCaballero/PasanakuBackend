> **AVANCE: 18 / 18 — 100 %.**

# Reporte — La persona se entera de que tiene plazo para defenderse (E12 · 66-A)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h9`, encima de `-h6` y unida a la `-h4` de E4 (16e743d5c) · Peldaño: `TESTED`
- **No entra sola ni antes que la de E4.** Si su punta vuelve a cambiar, hay que unirla otra vez y repetir las pruebas

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La cuenta del plazo hábil vive en la plataforma: fin del último día hábil, hora de La Paz | `comun-dominio:test` | PASS |
| H1.S1.M2 | Los eventos de `garantia` dicen de quién es el expediente, su código, la moneda y los días de plazo | `EventosDelExpedienteRepositorioTest` | PASS |
| H1.S1.M3 | Plazo por vencer y expediente firme, una vez cada uno; un expediente con datos rotos no frena a los demás | la misma | PASS |
| H1.S1.M4 | Recordatorio el día anterior y firmeza, encendidos, con la fecha que consta en `garantia` | la misma | PASS |
| H1.S2.M1 | El expediente abierto deja un aviso con motivo, monto, fecha límite y cómo responder, sin culpar | `AvisosDelExpedienteRepositorioTest` | PASS |
| H1.S2.M2 | Recordatorio, respuesta al descargo, firmeza y respuesta a la apelación | la misma | PASS |
| H1.S2.M3 | `garantia` recibe la constancia con la fecha que leyó la persona, también con todo suprimido | la misma y `CU80AvisosDelExpedienteKafkaTest` | PASS |
| H1.S2.M4 | La pantalla bloqueada no muestra monto ni habla de mora | `AvisoEnPantallaBloqueadaTest` | PASS |
| H1.S2.M5 | Si `garantia` publica el hecho otra vez, la persona no recibe otro aviso y la constancia repite la fecha original | `AvisosDelExpedienteRepositorioTest` | PASS |
| H1.S2.M6 | Si la fecha que leyó la persona ya venció y Riesgos pide avisar de nuevo, recibe otro aviso y el plazo corre desde ese | `AvisosDelExpedienteRepositorioTest` | PASS |
| H1.S2.M8 | Todo texto de la app entra en la bandeja con los datos más largos posibles. Antes, un expediente con código de 20 letras no dejaba aviso | `AvisoEntraEnLaBandejaTest` | PASS |
| H1.S2.M9 | A quien no puede entrar (bloqueada por seguridad) no se le avisa ningún plazo ni hay constancia; al volver, aviso nuevo y plazo entero | `AvisosDeCuentaRestringidaRepositorioTest` | PASS |
| H1.S2.M10 | «Por vencer» y «firme» salen una vez por cada plazo: si empezó de nuevo, la persona se entera otra vez | `AvisosDelExpedienteRepositorioTest.unaVezPorPlazo` | PASS |
| H1.S2.M11 | Una apelación rechazada mientras estaba bloqueada deja su constancia recién al volver. En la bandeja quedan los dos avisos | `AvisosAlRecuperarElAccesoRepositorioTest` | PASS |
| H1.S2.M7 | Quien tiene la cuenta suspendida no puede abrir la bandeja: guardar el aviso ahí no es constancia. Sale cuando el correo o el aviso al teléfono es aceptado | `AvisosDeCuentaRestringidaRepositorioTest`, `CuentasRestringidasRepositorioTest` | PASS |
| H2.S1.M1 | Un solo texto para todo aporte que no se pudo cobrar, sea cual sea el motivo | `AvisosDeMovimientosRepositorioTest` | PASS |
| H3.S1.M1–M2 | Regresión, pactos, CU-80 y reporte | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna | — | — |

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 490 0 0 0
garantia 517 0 0 0   (con la rama de E4)
identidad 984 0 0 0
comun-dominio:test BUILD SUCCESSFUL
semilla 1 rc=0 65|203|222
semilla 2 rc=0 65|203|222
```
- **Debido proceso (regla 91.4).** El plazo corre desde que el aviso se guardó. Si no se puede guardar, no hay constancia, el evento
  se reintenta y termina en la cola de fallos.
- **Entre servicios (regla 98.8).** `garantia` → `notificaciones` → `garantia`, por Kafka. Duplicado: una sola constancia. Servicio
  apagado tres días: el plazo empieza al encenderse. La vuelta se probó de los dos lados por separado: la constancia que
  sale cumple el pacto que lee `garantia`. Con el código unido, la persona responde después de cinco días corridos, dentro de la fecha
  que leyó, y vale; pasada esa fecha, no.
- **Seguridad (regla 90).** El monto va en la app y en el correo, nunca en la pantalla bloqueada. No se guardan datos nuevos.
- **Dinero (regla 91.6).** No mueve ni calcula importes.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- La vuelta completa con los dos servicios y Kafka levantados juntos.
- La pantalla «Mis expedientes», que trae la rama de E4. Hasta que E8 sume su ruta, los avisos abren el centro de avisos.
- Un teléfono y un correo reales, y el servidor de TEST.

## Desvíos del plan
- E4 cambió la cuenta: el plazo corre desde lo más tardío entre el aviso guardado y su registro. Por eso el aviso dice «al menos
  hasta» y la fecha exacta se ve en la app.
- La regla nueva de la base (no se restringe por un expediente que no está firme) dejaba en rojo cuatro pruebas de
  `RestriccionVigenteProductorContratoTest`, también en la rama de E4. Se cambió cómo arman sus datos, no lo que comprueban.
- Faltaba declarar `EXPEDIENTE_AVISOS_DE_PLAZO_HABILITADO` en `generar_compose.py`.
- El trabajo corría en una sola transacción y un expediente rechazado sin fecha hacía fallar a todos. Ahora hay una por expediente.
- Se corrigió con E4 el contrato del plazo: días hábiles en vez de una duración.

## Riesgos residuales
- **Cuenta restringida.** `identidad` publica cada cambio y repite al arrancar, y cada día, las que siguen restringidas. Entre el
  cambio y su llegada pasan segundos: un aviso guardado en ese lapso deja constancia como si pudiera abrirse. La condición está en
  un solo lugar, `AccesoDeLaCuenta.puedeAbrirSuBandeja`.
- «Aceptado» es que el proveedor tomó el mensaje, no que la persona lo leyó.
- **Expedientes ya abiertos** antes de este cambio: E4 los vuelve a publicar una vez, seis horas después, con los campos nuevos.
  Los que ya habrían vencido con la cuenta anterior los revisa una persona.
- `verificar_rol_real.py` da 1 por `PushPorHechoRolRealResilienciaTest`, que es de #978 y no de esta rama. Se resuelve al unir #978.
- Los días hábiles dependen de los feriados cargados en `catalogo.dia_no_habil`.
- Dos esquemas de eventos se escribieron a mano porque el extractor no lee cargas de más de diez campos ni campos opcionales.

## Decisiones y ambigüedades
- El plazo corre desde el aviso: lo decidió E4. Que sean cinco días **hábiles** lo indicó la orquestadora.
- Una apelación rechazada deja firme el expediente y avisa una sola vez.
