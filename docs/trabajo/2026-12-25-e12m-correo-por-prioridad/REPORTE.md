> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El correo se reparte por prioridad y no pasa su tope (E12)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h13`, encima de `-h3` (PR #1070) · Peldaño: `TESTED`
- **Tiene que estar desplegado antes de cargar `CONTACTO_LLAVES`.** Al cargarla empiezan a salir los avisos por correo

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tres prioridades: seguridad de la cuenta; obligatorios (mora, plazos, un movimiento que no llegó o se devolvió); y el resto, que queda en la app y el teléfono | `PrioridadDelCorreoTest` | PASS |
| H1.S1.M2 | Tope de 500 correos en 24 horas corridas, con 200 que solo usa la seguridad. Lleno, los obligatorios esperan en la cola | `CU83TopeDeCorreoTest` | PASS |
| H1.S1.M3 | Si Google corta por cuota, el aviso se vuelve a intentar sin gastar intentos. Antes se perdía a los pocos rechazos | `CU83TopeDeCorreoTest` | PASS |
| H1.S2.M1 | Alarma al 70 %, con su procedimiento y una métrica | `AlarmasContratoTest`; el detector contra la base | PASS |
| H1.S2.M2 | Variables en el compose y en la guía de ingreso | `generar_compose.py --coolify` | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 409 0 0 0
comun-pruebas test BUILD SUCCESSFUL
349 correos: [ALR-05] correo_cerca_del_tope: en orden
350 correos: [ALR-05] correo_cerca_del_tope: DISPARADA (350)
```
- **De dónde sale el tope** (leído el 2026-12-25). Cuenta `@gmail.com`: 500 correos por día y 500 destinatarios por correo
  (support.google.com/mail/answer/22839). Google Workspace pago: 2.000 en 24 horas corridas (support.google.com/a/answer/166852; la
  página no cargó entera y el número viene de un resumen). La página de la API no dice si el tope diario rige para sus
  envíos: se supone que sí.
- **Dinero (regla 91.6).** No mueve ni calcula importes. **SQL:** sin cambios.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Gmail real y el servidor de TEST. Los rechazos se probaron contra un doble local.
- Nadie corre hoy el evaluador de alarmas solo: hay que programarlo en el servidor. El registro del servicio avisa igual.

## Desvíos del plan
- Dos pruebas de `CU80CadenaDeRespaldoD16Test` usaban un aviso no obligatorio que caía al correo. Con la regla nueva ese aviso ya no
  sale por correo: se marcó obligatorio en esas pruebas, y se agregó otra que fija la regla nueva.

## Riesgos residuales
- Los códigos de ingreso y las invitaciones los manda `identidad` por la misma casilla y no entran en la cuenta. Para eso está lo
  reservado: si algún día pasan de 200, el tope real se puede superar.
- Un obligatorio que espera lugar en el correo no salta al teléfono mientras tanto. En la app está desde el primer momento.

## Decisiones y ambigüedades
- «Obligatorio» incluye todo aviso obligatorio del catálogo salvo siete que solo confirman que algo salió bien (por ejemplo, «te
  acreditamos la recarga»). «Te acreditamos tu turno» sí sale por correo, por decisión de la orquestadora: así se
  nota rápido un cobro indebido.
- Los 200 reservados son una estimación: hay que ajustarlos con el uso real.
