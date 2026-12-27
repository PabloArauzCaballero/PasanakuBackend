> **AVANCE: 9 / 9 — 100 %. El correo entra apagado hasta que esté en dev la operación de E13.**

# Reporte — Que alguien se entere si las alarmas dejan de andar (condición 173)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h24`, encima de #1123 (`-h22`)
- Peldaño de evidencia alcanzado: `VERIFIED` para la campana, el vigía y la prueba; `TESTED` para el correo

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El evaluador deja una señal en `notificaciones` y solo su cuenta puede hacerlo | `:servicios:notificaciones:integrationTest`, `webTest` | PASS, 235 / 68 |
| H1.S1.M2 | A los 10 minutos sin señal, `notificaciones` avisa a Sistemas; lo repite cada 4 horas, hasta 6 veces, y avisa cuando vuelve. Con ocho réplicas sale un aviso por rol | mismo comando, con el rol `svc_notificaciones` | PASS |
| H1.S1.M3 | Cada aviso guarda quién lo vio primero (`leido_por`) | mismo comando | PASS |
| H1.S1.M4 | La señal sale solo tras una vuelta en la que todo se evaluó y se entregó | `python3 -B despliegue/alertas/test_avisos.py` | PASS, 40 |
| H1.S1.M5 | Alarma de prueba a pedido (ALR-43), que se apaga sola a los 5 minutos | mismo comando | PASS |
| H1.S1.M6 | Las críticas de una misma vuelta van en un solo correo, de a 20: al dispararse, a las 24 horas y al resolverse. La prueba va marcada como prueba | mismo comando | PASS |
| H1.S1.M7 | Recorrido con procesos reales | [recorrido-real.txt](./evidencia/recorrido-real.txt) | PASS |
| H1.S1.M8 | Una alarma `reservada` llega entera solo a Cumplimiento. Si a las 4 horas sigue sonando, a ADMIN_PLATAFORMA y al correo les llega «hay una alarma reservada de Cumplimiento sin atender», sin código ni cantidad (uno solo para todas, con los mismos recordatorios que cualquier alarma: hasta 6); el log tampoco los dice. Toda regla declara `reservada`; si falta, se la trata como reservada | `python3 -B despliegue/alertas/test_avisos.py`; `AlarmasContratoTest` | PASS, 53; contrato en verde |
| H1.S1.M9 | El primer aviso de un episodio siempre sale por correo, aunque `notificaciones` también haya estado caído, y se avisa que volvió. Que falle el correo no calla los recordatorios de la campana ni hace sonar ALR-44, y el primer correo se reintenta. Al arrancar se esperan 10 minutos antes de acusar al evaluador | `test_avisos.py`; `:servicios:notificaciones:integrationTest` | PASS, 53 / 237 |

## A medias
Ninguna.

## Pendiente
- Encender el correo (`ALARMAS_CORREO_HABILITADO=true`) cuando la operación de E13 (`0816491d8`) esté en dev.
- Texto propio en el correo para `ALR-00` (el código con que viaja el aviso genérico): lo escribió E13 (`0475ccc80`), en revisión. Hasta que esté desplegado ninguna alarma reservada se enciende. Hoy no hay ninguna en esta rama: ALR-40 y 42 (E18) y ALR-50 (E7) llegan con sus ramas y tienen que sumar `reservada: true`.

## Evidencia
[recorrido-real.txt](./evidencia/recorrido-real.txt): la prueba llega y una operadora la marca como vista; se apaga el contenedor `alarmas` y a los 10 minutos
y 36 segundos de la última señal avisa el vigía; vuelve el contenedor y llega el segundo aviso; con el código de E13, identidad acepta el correo
para tres personas. Segunda corrida, con su contrato final: la prueba viaja marcada, y «las alarmas dejaron de revisarse» (ALR-44) llega a identidad por un
evento, una vez por situación.

Esquema sobre una base que ya existe, desde dev y desde test, con datos: OK las dos. Artifact de capturas: ninguno, sin cambio visual.

**Seguridad (90.6).** Amenaza: que cualquiera deje la señal y esconda que las alarmas están caídas. Control: `ALARMA_EMITIR` en
`AvisosInternosController.registrarSenalDeAlarmas`. Prueba: sin sesión 401; `ADMIN_PLATAFORMA` y `SOPORTE`, 403. Riesgo residual: quien robe la cuenta de las
alarmas puede dejar la señal.

**Entre servicios (98.8).** Saltos: `alarmas` → `identidad` (sesión y correo) y `alarmas` → `notificaciones` (aviso y señal). Duplicado: la clave de cada aviso lo
hace único, y el evento sale una vez por episodio. Contrato: `contratos/pactos/notificaciones-identidad-alarmas-sin-revisar.json`. Caída del dependido: se apagó `alarmas` y avisó `notificaciones`; con `identidad` reiniciándose, el evaluador lo dijo en su log y siguió al volver.

## No cubierto
- Un correo de verdad saliendo a una casilla, y el oyente de E13 en `notificaciones` que lo manda.
- El servidor de TEST: lo prueba la operadora con ALR-43.

## Desvíos del plan
- Se separaron los avisos internos en `AvisosInternosController`: el controlador ya estaba en el límite de 300 líneas.
- La prueba con el rol real encontró que «volvieron a revisarse» no salía nunca, porque la seguridad por fila le esconde esos avisos a la cuenta de las alarmas.
  Esa parte corre como sistema.

## Riesgos residuales
- Si cae `notificaciones`, caen juntos la campana y el vigía. Quedan el correo de las críticas y el contenedor `alarmas` «no sano».
- Si un pedido de correo se acepta pero la respuesta se pierde, y en la vuelta siguiente se suma otra crítica, la primera puede llegar repetida.
- Una regla que no se puede evaluar durante 10 minutos también hace sonar ALR-44: es a propósito, y el procedimiento lo dice.

## Decisiones y ambigüedades
- Los recordatorios de cada 4 horas no van por correo: identidad admite 40 correos por día y así quedan para lo nuevo. En la campana salen todos.
- La prueba se pide desde el servidor, no desde el backoffice.
- 10 minutos lo fijó la orquestadora. Repetir cada 4 horas y hasta 6 veces es lo que ya hacen las demás alarmas.
