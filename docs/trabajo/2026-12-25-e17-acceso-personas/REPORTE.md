> **AVANCE: 44 / 48 — 91,7 %.**

# Reporte — Acceso de personas

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e17-acceso-personas-20261225`
- Peldaño de evidencia: `VERIFIED` en la recuperación de clave por correo (H1.S1 y H1.S2). La vía asistida (H1.S3) está `VERIFIED` en la rama `-h2`, en revisión de R4: sale en un PR aparte, después de los permisos de E13. Falta la regresión en CI de las dos. Lo agregado en H7 está en `TESTED`; la pasada final (H8), en `VERIFIED`.
- Decisión registrada: [ADR-099](../../Arquitectura/ADR-099%20Recuperación%20de%20clave%20de%20la%20persona.md)

## Para retomar

Todo está subido. Cada rama lleva el prefijo `claude/e17-acceso-personas-20261225`; este plan vive en la rama sin sufijo.

| Rama | Punta | Qué es | Dónde está |
|---|---|---|---|
| `-h27` | `4e693df23` | Cambio de clave propio, de a uno y con tope | En la última unión de TEST. Conforme de R4 y R5; falta R6 en esta punta y el CI |
| `-h25` | `f4ba6eaa7` | Cuota con segundo factor y cuenta suspendida | Conforme de R4. Espera la app de E2. `CUOTA_EXIGIR_SEGUNDO_FACTOR` nace apagado |
| `-h28` | `83fb8073d` | Medidas de cuenta: texto, avisos, plazos y topes por red. Contiene `-h9`, `-h20` y `-h24` | PRODUCCIÓN. Faltan R4 y R5 |
| `-h22` | `268f13c7a` | Lo que se busca de una persona no viaja en la dirección | PRODUCCIÓN. Faltan R4 y E13. Va última entre las de identidad (3.0.0) |
| `-h19` | `128b81459` | Lectura de grupos para el cobro automático | PRODUCCIÓN. La une E1 a #1061. Falta la suite de R7 |
| `-h2` | `f80e5e554` | Recuperación con ayuda de una persona | PRODUCCIÓN. Sin revisión desde `883fdeaa9`: los dos últimos commits unen dev y ajustan retención, tope por cuenta y revisión en vivo. Hay que repetir sus suites y pasarla al dev del momento |

No usar: la punta de `-h26` (trae la cuota) ni las de `-h9`, `-h20`, `-h23` y `-h24` (están dentro de otras).

Orden sugerido después de TEST: 1) vistos de `-h28` y `-h22`; 2) unir `-h28` con dev y con los oyentes de E18, y tomar ahí el
turno de la persona antes de escribir la cuenta en medidas y suspensión; 3) condiciones 177, 149, 273, 112, 122 y 107.

Antes de pasar una punta, además de `check`: `integrationTest`, `contractTest` y `testBarrido` (también los de
`:plataforma:comun-pruebas`), los `verificar_*.py`, `probar_con_el_rol.py` y `yarn workspace @aportaya/simulado build` sin diferencias.

## Completado

| ID | Qué se logró | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 a M5 | Una persona pide, desde un teléfono donde ya había ingresado, un código a su correo confirmado y elige una clave nueva. La respuesta no dice si la cuenta existe, el código es de un solo uso y se cierran todas las sesiones | `./gradlew :servicios:identidad:integrationTest --tests '*CU09ClaveOlvidada*'` | PASS, 22 pruebas con el rol `svc_identidad` |
| H1.S1.M6 | Por 24 horas no se firma ningún acto de la persona con segundo factor (retiro, transferencia, QR, compra, cambio de cuenta de cobro), ni se enrola otro autenticador, y se dice desde cuándo | `… --tests '*CU09EsperaTras*'` | PASS, 4 pruebas |
| H1.S1.M7 | El aviso sale por bandeja, teléfono y correo, una vez por canal; queda en la bitácora | `… :notificaciones:integrationTest --tests '*CU80AvisoDeClave*'` | PASS, 4 pruebas |
| H1.S1.M8 | Kong, Postman, catálogos, esquemas y criterios al día | verificadores del CI | PASS, salvo uno: ver Riesgos |
| H1.S2.M1 | Pantallas de pedido, código con clave nueva y cierre | `flutter test test/identidad/clave_olvidada_test.dart` | PASS, 9 pruebas |
| H1.S2.M4 | Circuito entero con servicios reales | [recorrido](./evidencia/h1-recorrido-servidor.txt) y `test/e2e_local/clave_olvidada_backend_test.dart` | PASS, 16 de 16 y 1 de 1 |
| H1.S3.M1 | Decidida la vía asistida | ADR-099, punto 7 | Escrito |
| H1.S3.M2 | Pedido sin sesión, con correo nuevo confirmado y tres fotos (rama `-h2`) | `integrationTest` de identidad y recorrido por HTTP | PASS, 565 y 45 de 45 (`evidencia/via-asistida-recorrido-real.txt` en `-h2`) |
| H1.S3.M3 | Dos personas distintas, cada una con su segundo factor (rama `-h2`) | el mismo recorrido, pasos 8 a 14 y 22 | PASS |
| H1.S3.M4 | Espera, aviso a la dueña y freno (rama `-h2`) | el mismo recorrido, pasos 15 a 21 | PASS |
| H2.S1.M5 | Consulta de solo lectura de cuentas con edad, fecha o nombre inválidos (rama `-h3`) | `psql -f despliegue/diagnosticos/altas_con_datos_invalidos.sql` | PASS: encuentra los siete casos sembrados y no cambia datos |
| H1.S1.M9 | Durante la espera la cuota propia se paga con código, solo en un grupo en el que ya estaba (rama `-h7`, con la mitad de aportes de E1) | `integrationTest --tests '*CuotaTrasRecuperarClave*'` y recorrido con identidad, grupos, aportes y nucleo-financiero reales | PASS, 5 pruebas y 14 pasos (`evidencia/h1-cuota-en-la-espera.txt` en `-h7`) |
| H2.S1.M1 a M4 | El alta exige 18 años, una fecha posible y un nombre, en el servidor y en la base; la ficha muestra la edad y señala a un menor (rama `-h5`, #1098) | suites de identidad y kyc, 282 pruebas y 9 e2e del backoffice | PASS |
| H3.S1.M1 a M4 | Fallos ajenos ya no dejan afuera a la dueña: espera el lugar desde donde se falla, y desde uno nuevo se entra con un código (#1163) | `integrationTest --tests '*CU04Freno*'` y recorrido con dos réplicas detrás de Kong | PASS; recorrido 20 de 20 en `849acba84` |
| H5.S1.M1 a M3 | Los correos con código se reparten por uso, y confirmar operaciones tiene lugares que no usa nadie más (#1163) | suites de identidad, kyc, notificaciones y auditoria en `99d306f56` | PASS, 2.387 pruebas, 0 fallas |
| H6.S1.M1 a M3 | La persona lee, contesta y apela la medida de su cuenta (rama `-h17`) | suite completa de identidad en `934cf308f` | PASS, 1.221 pruebas, 0 fallas |
| H4.S1.M1 y M2 | Una cuenta suspendida paga su cuota (rama `-h4`) | recorrido antes y después, en la rama `-h4` | PASS |
| H7.S1.M1 | La alarma del correo lee con su propio rol y cuenta de verdad (rama `-h18`) | `probar_con_el_rol.py` | PASS |
| H7.S1.M2 | Tope por red al pedir códigos de ingreso y de recuperación (rama `-h20`) | suites de identidad, publicidad y auditoria | PASS, 2.347 pruebas, 0 fallas |
| H7.S1.M3 | La prueba de recuperación del personal da siempre lo mismo (rama `-h21`) | `integrationTest --tests '*CU196*'` ocho veces | PASS, 8 de 8 |
| H7.S1.M4 | Con la cuenta suspendida se ven las cuotas propias y se firma solo su pago (rama `-h23`) | suites de identidad, aportes y grupos en `4ba828d9b` | PASS, 2.750 pruebas, 0 fallas; conforme de R1 y R4 |
| H8.S1.M1 | Registro, ingreso, recuperación, bloqueo y medidas en tres escenarios, con identidad, base y mensajería reales | [recorrido](./evidencia/h8-pasada-final-accesos.txt) sobre `4452dfc2a` | PASS, 51 de 51 |
| H7.S1.M5 | La firma depende del estado de la cuenta para todos los propósitos, unida con la cuota (rama `-h25`) | suites de cinco servicios en `c37968cbe` | PASS, 5.075 pruebas, 0 fallas; conforme de R4. No entra en TEST todavía: espera la app de la cuota |
| H7.S1.M6 | El cambio de clave propio va de a uno por persona, con tope y sin repetir la vigente; todos los cierres de sesión esperan al ingreso en curso (rama `-h27`) | suite de identidad en `1731913e3` | PASS, 1.341 pruebas, 0 fallas; conforme de R4 |
| H7.S1.M11 | Con el pool y los turnos de producción, inundar una cuenta no frena a las demás (rama `-h27`) | `integrationTest --tests '*SinAgotarConexiones*'` | PASS, 5 escenas |
| H7.S1.M7 y M10 | Los plazos de una medida cuentan días hábiles de Bolivia, y los ya guardados se recalculan sin acortar ninguno (rama `-h28`) | suite de identidad en `83fb8073d` y [ensayo de los guiones](./evidencia/h9-plazos-de-medida.txt) | PASS, 1.271 pruebas, 0 fallas. En revisión de R4 y R5 |
| H7.S1.M8 | El plazo corre desde lo que quedó anotado sobre cada aviso, llegue en el orden que llegue (rama `-h28`) | la misma suite | PASS. En revisión de R4. El correo como aviso nace apagado |
| H7.S1.M9 | Lo que se busca de una persona no viaja en la dirección (rama `-h22`) | suites de identidad y auditoria, y front del backoffice, en `268f13c7a` | PASS, 1.116, 336 y 1.995 pruebas, 0 fallas. En revisión de R4 y E13 |

## A medias

### H1.S2.M2 — El retiro en espera dice desde cuándo se puede
- Qué anda: el servidor responde `AP-CU09-14` con `detalle.habilitadoDesde`; la pantalla final de la recuperación muestra la fecha.
- Qué no anda: la pantalla de retiro muestra un texto genérico ante ese código.
- Qué falta exactamente: sumar el código a `fallaDelSegundoFactor` en billetera. Es de E2 y se le pidió; su rama `-h3` ya lee ese campo para otro caso.
- Dónde quedó: `apps/movil/lib/dominio/cu11_estado_del_segundo_factor.dart`, sin tocar.

### H1.S3.M5 — Pantallas de la vía asistida
- Qué anda: app y backoffice con sus estados, en tres anchos y dos temas, con las capturas miradas (visual del backoffice 18 de 18, contra respuestas simuladas).
- Qué no anda: nada conocido. No se ejercitaron las dos pantallas contra el servidor real; el servidor sí, por HTTP.
- Qué falta exactamente: publicar las capturas como artifact de CI, que sale con el PR.
- Dónde quedó: rama `-h2`, compila. Los dos permisos los siembra E13: hasta que entren, la bandeja responde 403 a todos.

### H1.S2.M3 — Capturas en tres anchos y dos temas
- Qué anda: 42 capturas generadas y miradas, sin desbordes; se corrigieron dos textos a partir de ellas.
- Qué no anda: nada observado.
- Qué falta exactamente: publicarlas como artifact del CI y enlazarlas acá.
- Dónde quedó: `test/capturas/clave_olvidada_capturas_test.dart`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M10 | TODO | La segunda barrera en `comun-web`; va después de la condición 35 |

## Evidencia

Ver [evidencia/h1-recorrido-servidor.txt](./evidencia/h1-recorrido-servidor.txt). Extracto:

```text
PASS 6 diez confirmaciones iguales a la vez: todas 200, un solo cambio · [200]
PASS 8 la sesion anterior no se renueva · 401
PASS 10 misma respuesta exista o no la cuenta
PASS 12 aviso en la bandeja por Kafka, uno por cambio · 2
PASS 13 bitacora de auditoria por Kafka, uno por cambio · 2
```

- Artifact de capturas: pendiente del CI del PR.

## Seguridad (regla 90.6)

- Amenaza considerada: tomar una cuenta por la recuperación, averiguar qué cuentas existen, agotar los pedidos de otra persona.
- Controles: `CU09PedirClaveOlvidada`, `CU09ConfirmarClaveOlvidada`, `ClaveOlvidadaRepositorio`, `EsperaTrasRecuperarClave`.
- Pruebas negativas: respuesta única, rechazo único, código ajeno, teléfono desconocido, revocado o ajeno, tope diario de errores, cuenta interna y cuenta frenada.
- Riesgo residual: quien tiene a la vez el teléfono desbloqueado y el correo de una persona puede cambiarle la clave. Lo contienen la espera, el segundo factor intacto y los avisos.

## No cubierto

- En la pasada final, las 24 horas de espera se adelantaron en la base y no se pasó por Kong ni por las pantallas. Por Kong había pasado el recorrido de #1163.
- La cuenta suspendida que paga su cuota no se recorrió con todos los servicios levantados después de la última unión.
- La cuota con segundo factor (rama `-h16`) sale junto con la app de E2; hasta entonces esa parte no está activa.
- Inversiones queda fuera de esta parte.
- El envío real por Gmail: el canal de correo fue un doble en el recorrido. El texto del correo no se vio en un cliente real.
- El recorrido por Kong: se llamó a identidad directo. Las rutas y su límite están generados y verificados, no ejercitados.
- La app en un teléfono físico o emulador.
- El aviso por correo depende de que la persona tenga su correo vinculado en notificaciones; no se encontró quién lo vincula hoy. Consultado a E12.

## Desvíos del plan

- El diseño cambió después de la primera versión: un solo canal nunca alcanza. Desde un teléfono nuevo no sale código y corresponde la vía asistida; un código nuevo invalida el anterior.
- El cambio de clave con la sesión abierta también avisa por todos los canales.
- El plan no preveía tocar `notificaciones` ni `auditoria` más allá del aviso: se sumó la bitácora, que CU-09 exige.
- El recorrido encontró que, si un tema de Kafka no existe al arrancar, auditoría tarda en descubrirlo. En los despliegues los temas se crean antes.

## Riesgos residuales

- Los feriados cargados llegan a fines de 2027. Sin los de 2028, los plazos de defensa que crucen ese año no se calculan y fallan con aviso.
- Los casos decididos o firmes antes de su plazo correcto no se reabren: los lista un guion y los mira Cumplimiento.
- `verificar_boveda.py` queda en rojo por «códigos correlativos» de CU-09: `AP-CU09-13` lo trae #993 y acá se usa el 14. Se resuelve al integrar #993; si esto entra antes, hay que renumerar.
- Hasta que exista la vía asistida, quien cambió de teléfono o reinstaló la app solo tiene soporte.
- El plazo de 24 horas se calcula al consultar: bajarlo acorta también las esperas en curso.
- Un reinicio con correos en cola los pierde; el código vence y la persona pide otro.

## Decisiones y ambigüedades

- Las 24 horas usan el parámetro que ya existía para el factor reinscrito. Confirmar con Cumplimiento.
- En la espera se frena toda salida de dinero; quedan habilitadas la recarga y la cuota propia, para no llevar a mora a quien solo olvidó su clave. Provisorio, a confirmar con el usuario, también si alcanza a pagarle a un negocio.
- La recuperación funciona solo con correo confirmado: es el único canal que hoy se verifica.
