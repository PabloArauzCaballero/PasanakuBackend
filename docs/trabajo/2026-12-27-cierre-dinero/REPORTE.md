> **AVANCE: 13 / 14 — 92,9 %.**

# Reporte — Cierre de dinero: votación frenada, transferencias, cuenta suspendida y avisos

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-dinero-20261227`, con `dev` 84c61c883 unido. Sin PR
- Peldaño de evidencia: `TESTED`. No se recorrió con todos los servicios juntos.

## Completado
| ID | Qué se logró | Evidencia | Resultado |
|---|---|---|---|
| H1.S1.M0 | La condición 195 traída: una votación la cancela solo quien la propuso, y sin votos | `m1-m5-votacion-frenada.txt` | PASS |
| H1.S1.M1 a M3 | Soporte o Riesgos frenan una votación con permiso propio (`VOTACION_FRENAR`) y motivo; queda quién y cuándo, y se avisa a todo el grupo sin nombres ni motivo | la misma | PASS |
| H1.S1.M4 | La buscan y la frenan en `/soporte/votaciones` | la misma | PASS |
| H1.S1.M5 | La app avisa antes de votar que después no se puede cancelar | la misma | PASS |
| H1.S1.M6 | Al transferir, «no se pudo comprobar» no es «no existe»; a una misma se rechaza; importe cero y texto inválido, claros. La parte del servidor ya estaba en `dev` | `m6-transferir.txt` | PASS |
| H1.S1.M7 | El correo del código dice qué se autoriza, sin cuenta ni importe | `m7-correo.txt` | PASS |
| H1.S1.M8 y M9 | Una cuota en proceso ofrece «Ver cómo va»; el botón de soporte sale solo si el servidor lo tiene encendido | `m8-m9-cuenta-suspendida.txt` | PASS |
| H1.S1.M10 | El enlace del grupo avisa si ya hay un pedido tuyo | `m10-enlace.txt` | PASS |
| H1.S1.M11 | La persona se entera de que la restringieron por una deuda, de que pagar sigue abierto, y de que se la levantaron | `m11-m12-restriccion-y-recargo.txt` | PASS |
| H1.S1.M12 | Se entera de cada recargo una vez, con el importe en la app y el correo | la misma | PASS |

## A medias
### H1.S1.M13 — Cierre
- Qué anda, con `dev` 84c61c883 unido (`m13-cierre.txt`): `garantia` y `aportes` enteros; unitarias, web y contratos de los servicios tocados; la base de los avisos y de los reclamos; los `scripts/verificar_*.py`; la base desde cero con 197 comprobaciones de humo; semillas dos veces.
- Qué no anda: `CU83TopeDeCorreoTest` («cupo de los avisos lleno») falló una vez en cinco corridas y no se encontró la causa. Este trabajo no toca el despacho de correo.
- Qué falta exactamente: después de la unión, las pruebas de base de `grupos`, `identidad` y `organizador`, y las suites enteras de la app y del backoffice. Antes de la unión pasaron las de `grupos` y las carpetas tocadas de la app y del backoffice.
- Dónde quedó: esta rama, compila.

## Pendiente
ninguno

## Evidencia
Carpeta [`evidencia/`](./evidencia/). Cada prueba nueva se vio en rojo sin su cambio; el detalle está en cada archivo.
Las capturas se miraron y no se versionan.

## No cubierto
- Un recorrido con todos los servicios y Kafka juntos.
- La app no tiene pantalla para que el resto del grupo vote: el aviso previo se ve donde hoy se vota.
- No se comprobó en la app que «Tus casos» muestre el motivo y la fecha de una restricción; el aviso manda ahí.

## Desvíos del plan
- `pantalla_solicitudes_del_grupo.dart` se partió en dos: con lo traído de la 288 pasaba de 200 líneas. Sin cambio de comportamiento.
- Se unieron las ramas `e12…-h28`, `e12…-h18`, `e4…-h6` y `e4…-h23`, que no estaban en `dev`.

## Riesgos residuales
- Soporte para cuentas suspendidas sigue apagado en el servidor: hasta encenderlo, el botón no se ve.
- El servidor todavía no publica la lectura de la medida propia (`GET /identidad/medidas-cuenta/mia`): la pantalla cae al texto neutro.
- Una restricción que vence por fecha no manda otro aviso: la fecha ya iba en el primero.
- De una cuota cuyo dueño `aportes` no conoce, el recargo no se avisa.
- `identidad.medida_cuenta_firme` ya tiene quien lo escuche (el aviso) y salió de `eventos-sin-oyente.json`. Sigue sin confirmarse quién registra el evento de reputación que pide CU-134.

## Decisiones y ambigüedades
- CU-27 pide avisar con el motivo y el monto. El aviso no los lleva: el motivo es texto libre de quien gestiona y puede nombrar a otra persona. Manda a verlos en la app. A confirmar.
- Los avisos de reclamo respondido, prorrogado y resuelto que traía `e12…-h18` quedan fuera. `EventosReservadosContratoTest` solo admite cuatro eventos de `cumplimiento` con persona, y estos tres no están. Propuesta para avisar sin sumarla: el evento sigue llevando solo el identificador del reclamo, y `notificaciones` le pide a `cumplimiento` de quién es, su código y el resultado, por HTTP interno y con su credencial de servicio (el mismo camino que ya usa con `grupos` para los destinatarios de un aviso). Hacen falta: esa lectura en `cumplimiento`, solo para `SERVICIO_NOTIFICACIONES` y con rastro; su pacto; y que, si no responde, el evento se reintente en vez de perderse. Los textos ya escritos están en `…-h18`.
- Las restricciones anteriores a este cambio no se avisan: su levantamiento no decía de quién era.
