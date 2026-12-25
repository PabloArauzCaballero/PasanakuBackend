> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Avisar que se apagó el pago automático (E12 · condición 162)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h21`, encima de #1114 (`d5ea9ccec`) · Peldaño: `TESTED`
- **Sale cuando #1052 esté desplegado**: es quien publica el evento

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un aviso por persona aunque tenga varios grupos; el evento repetido no agrega otro | `AvisosQueFaltabanRepositorioTest` | PASS |
| H1.S1.M2 | Sale aunque la persona haya dado de baja los avisos, y de noche espera a las 8:00 | el mismo | PASS |
| H1.S1.M3 | Aunque llegue tres días tarde sale por el teléfono, o por correo si no hay teléfono | el mismo | PASS |
| H1.S1.M4 | «Cobré mi turno» abre la bandeja y no los movimientos de la billetera | suites de `notificaciones` | PASS |
| H1.S1.M5 | Ninguna pantalla, ayuda, tutorial, pregunta frecuente ni reglamento ofrece el pago automático a las personas | búsqueda en `dev` | PASS |

Texto: «Apagamos el pago automático de tus cuotas porque todavía no está disponible. No se te cobró nada con él. Pagá cada
cuota desde la app antes de su fecha.»

## A medias
ninguna

## Pendiente
ninguna

## Dónde se nombra hoy el pago automático
Se buscó en `apps/`, `packages/`, `contratos/`, `infra/seeders/`, `servicios/` y `docs/`, uniendo líneas y con sinónimos.
- **Backoffice, catálogo técnico de Sistemas** (`operaciones.json`, generado de `aportes.yaml`, de E1): «Encender o apagar el
  pago automatico de la cuota». Lo ve solo el equipo de sistemas; no aclara que encender hoy se rechaza.
- **CU-21** (documento interno, de E1): nombra el «débito programado» como disparador.
- **Sitio, inicio** (`producto.ts:76`): decía «Los cobros y los recordatorios los hace el sistema», que se podía leer como
  cuota que se cobra sola. Corregido: «El sistema lleva la cuenta de los pagos y manda los recordatorios».

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 545 0 0 0
```
Barrido de todos los módulos, `spotlessCheck` y los siete controles de la bóveda: 0. Esquema dos veces sobre la base común
con `dev` (`01a4a6094`): diferencia 0. Contra el `dev` de hoy da 2 líneas, por un permiso (borrar una reacción del chat) que ya está en `dev` y todavía no acá.
- Sitio: `lint` y `build` en 0, pruebas de `apps/web` en verde.
- Capturas del inicio del sitio miradas en 390, 820 y 1280, claro y oscuro: el texto entra y no hay desplazamiento lateral. Sin artifact: se tomaron en local.

## No cubierto
- Con `aportes` y `notificaciones` reales y Kafka, apagado y encendido: lo prueba T2. Acá se usó un doble del evento,
  comparado a mano con `ApagarPagosAutomaticos` de #1052.
- Teléfonos y correos reales.

## Desvíos del plan
- Se sumó la frase del sitio, pedida por F1.

## Riesgos residuales
- **Despliegue (R3):** tiene que llegar a cada base junto con #1114. La semilla no pisa filas que ya existen: si #1114 sembrara
  antes, el aviso quedaría desactivable y con el texto viejo. Por eso va dentro de #1114 y no en un PR aparte.
- «No se puede apagar y espera a las 8:00» se logra con prioridad `BAJA` en el catálogo: hasta hoy ningún obligatorio la
  tenía, así que ningún otro aviso cambia. Quien ponga `BAJA` a un obligatorio urgente lo va a demorar de noche.
- Si alguien pudiera volver a encenderlo, otra corrida lo volvería a avisar: es un hecho nuevo.

## Decisiones y ambigüedades
- **Texto**: el pedido («volvé a activarlo con tu código») era falso, porque encenderlo se rechaza y no hay pantalla.
  La orquestadora confirmó el de arriba.
- **Teléfono y correo**: como en todos los avisos (R12-08), el correo es respaldo: sale si no hay teléfono o si la entrega falla.
- **La fecha de la próxima cuota no va**: no viene en el evento.
- **Al unir con #1069**: sacar `aportes.pago_automatico_apagado` de `docs/auditoria-produccion/eventos-sin-oyente.json`.

## Unión con el tramo 1 (175ac9ab8) y con #1069 (8937731b4)
- La semilla de avisos se unió fila por fila: 69 filas de esta rama y las del tramo, sin que las dos partes tocaran la misma.
- `eventos-sin-oyente.json`: salieron el del pago automático y los diez que ya tenían oyente. Entraron cinco oyentes de esta
  rama que esperan a quien los emita (E1, E3 y E11).
- «Tu contraseña cambió» salió de la lista de avisos sin emisor: con el tramo ya lo manda alguien.
```text
testClasses de todos los módulos 0 · notificaciones 547, garantia 552, 0 fallos · barrido 0 · nueve controles 0
esquema sobre una base con datos: desde dev b5a47bbe8 y desde test e74ddb1b6, OK sin perder filas · humo 161 de 161
test:front sin Flutter: backoffice 1879, portal 156, web 129; rojo solo simulado garantia/listarExpedientesSinAviso, del tramo (lo corrige E4)
```
No corrido acá: las pruebas de la app (no hay Flutter en este contenedor). Esta rama no toca la app.
