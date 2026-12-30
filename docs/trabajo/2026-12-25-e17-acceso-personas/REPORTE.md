> **AVANCE: 30 / 30 — 100 %.** Al 2026-12-30; ver «Cierre del 2026-12-30».

> [!warning] Cierre del 27-12
> En `ed74a9484e`, `RutasPorRolContratoTest` (roles de `RolesParaPersonalInterno`) y `contrato_completo_test.dart` (`consultarTitularDelTicket`) están en rojo por cambios de otros lotes. No se tocaron.

# Reporte — Acceso de personas

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e17-acceso-personas-20261225`
- Peldaño de evidencia: `VERIFIED` en la recuperación de clave por correo (H1.S1 y H1.S2). La vía asistida (H1.S3) está `VERIFIED` en la rama `-h2`, en revisión de R4: sale en un PR aparte, después de los permisos de E13. Falta la regresión en CI de las dos.
- Decisión registrada: [ADR-099](../../Arquitectura/ADR-099%20Recuperación%20de%20clave%20de%20la%20persona.md)

## Cierre del 2026-12-30

H3.S1.M1 a M4 están en HECHO: la rama `-h8` entró y los casos de cada fila, con su prueba, están en [PLAN.md](./PLAN.md);
salida en `evidencia/h3-casos-20261230.txt`. Las clases `IntentosPorDispositivo`, `IntentosRepartidos` y `DestrabarConCodigo`
que nombra el DoD no existen. La fila de «Pendiente» sobre H3.S1 quedó vieja.

No cubierto: el tope por origen con la entrada delante y con muchas personas detrás de una misma dirección.

### Pregunta para el dueño
El freno de ingreso queda como está. ¿Se confirman sus valores? Recomendación: revisarlos con datos de TEST.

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
| H4.S1.M1 y M2 | Una cuenta suspendida paga su cuota (rama `-h4`) | recorrido antes y después, en la rama `-h4` | PASS |

### Integrado el 27-12 sobre la base de cierre de roles

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S3 | La vía asistida entra en la base, con el cupo de correos, el rol real del servicio en sus pruebas y el texto de sus avisos (`bfdea24dfb`) | `:servicios:identidad:integrationTest`, `:servicios:notificaciones:integrationTest` | identidad `integrationTest` y `test` completos en verde sobre `ed74a9484e`; notificaciones en verde |
| H1.S1.M10 | Cada ruta que cambia estado donde se mueve plata está declarada: con segundo factor, exceptuada con motivo o sin salida | `:plataforma:comun-pruebas:contractTest --tests '*SalidasDeDineroContratoTest'` | 5 de 5 |
| H1.S2.M2 | La pantalla de retiro dice desde cuándo se puede ante `AP-CU09-14` | `bash apps/movil/scripts/test_front.sh` | 2718 en verde antes de la última unión; después, en rojo solo `contrato_completo_test.dart` |
| H1.S2.M3, H1.S3.M5 | Tres anchos y dos temas, miradas, sin desbordes | generadores de capturas y `playwright test e2e/visual-recuperaciones-asistidas.e2e.ts` | 132 de la app; 30 de 30 del backoffice |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 a M4 | TODO en esta rama | En la rama `-h8`: escrito, con pruebas en verde; falta la regresión, el recorrido real y R4 |

## Evidencia

Ver [evidencia/h1-recorrido-servidor.txt](./evidencia/h1-recorrido-servidor.txt). Extracto:

```text
PASS 6 diez confirmaciones iguales a la vez: todas 200, un solo cambio · [200]
PASS 8 la sesion anterior no se renueva · 401
PASS 10 misma respuesta exista o no la cuenta
PASS 12 aviso en la bandeja por Kafka, uno por cambio · 2
PASS 13 bitacora de auditoria por Kafka, uno por cambio · 2
```

- Artifact de capturas: pendiente del CI del PR. Las del 27-12 se miraron en `/tmp/capturas-A/` (no se versionan).

## Seguridad (regla 90.6)

- Amenaza considerada: tomar una cuenta por la recuperación, averiguar qué cuentas existen, agotar los pedidos de otra persona.
- Controles: `CU09PedirClaveOlvidada`, `CU09ConfirmarClaveOlvidada`, `ClaveOlvidadaRepositorio`, `EsperaTrasRecuperarClave`.
- Pruebas negativas: respuesta única, rechazo único, código ajeno, teléfono desconocido, revocado o ajeno, tope diario de errores, cuenta interna y cuenta frenada.
- Riesgo residual: quien tiene a la vez el teléfono desbloqueado y el correo de una persona puede cambiarle la clave. Lo contienen la espera, el segundo factor intacto y los avisos.

## No cubierto

- `SalidasDeDineroContratoTest` lee los contratos: no prueba que el servidor exija el código; eso lo prueban las pruebas de cada caso de uso.
- `CambioDeClaveSinAgotarConexionesRepositorioTest` falló una vez por 20 ms sobre su tope de 5 s en la corrida completa, con la máquina cargada; corrida sola pasó 5 de 5, después de que `sembrarPolitica` use la conexión que recibe.
- Lo del 27-12 no se ejercitó contra servicios levantados ni por Kong.

- Mientras `CUOTA_EXIGIR_SEGUNDO_FACTOR` esté en false (así queda en TEST hasta que esté la app de E2), una cuota se paga con saldo sin código y sin mirar la espera. Hasta encenderlo, esa parte de la condición no se cumple ahí.
- Invertir no pide segundo factor: la espera no lo alcanza.
- El envío real por Gmail: el canal de correo fue un doble en el recorrido. El texto del correo no se vio en un cliente real.
- El recorrido por Kong: se llamó a identidad directo. Las rutas y su límite están generados y verificados, no ejercitados.
- La app en un teléfono físico o emulador.
- El aviso por correo depende de que la persona tenga su correo vinculado en notificaciones; no se encontró quién lo vincula hoy. Consultado a E12.

## Desvíos del plan

- El artifact de CI de las capturas se reemplazó por capturas locales miradas, por encargo del 27-12.
- El pedido asistido sin sesión reserva su correo en el cupo de altas, no en el reservado para recuperación.

- El diseño cambió después de la primera versión: un solo canal nunca alcanza. Desde un teléfono nuevo no sale código y corresponde la vía asistida; un código nuevo invalida el anterior.
- El cambio de clave con la sesión abierta también avisa por todos los canales.
- El plan no preveía tocar `notificaciones` ni `auditoria` más allá del aviso: se sumó la bitácora, que CU-09 exige.
- El recorrido encontró que, si un tema de Kafka no existe al arrancar, auditoría tarda en descubrirlo. En los despliegues los temas se crean antes.

## Riesgos residuales

- Hasta que exista la vía asistida, quien cambió de teléfono o reinstaló la app solo tiene soporte.
- El plazo de 24 horas se calcula al consultar: bajarlo acorta también las esperas en curso.
- Un reinicio con correos en cola los pierde; el código vence y la persona pide otro.

## Decisiones y ambigüedades

- Las 24 horas usan el parámetro que ya existía para el factor reinscrito. Confirmar con Cumplimiento.
- En la espera se frena toda salida de dinero; quedan habilitadas la recarga y la cuota propia, para no llevar a mora a quien solo olvidó su clave. Provisorio, a confirmar con el usuario, también si alcanza a pagarle a un negocio.
- La recuperación funciona solo con correo confirmado: es el único canal que hoy se verifica.
