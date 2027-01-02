# Reporte — correo desde el perfil y topes del código por WhatsApp

> **AVANCE: 9 / 9 — 100 %.** Microtareas del plan, cada una vista en rojo sin su arreglo.

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-correo-sesiones-20270102`
- Peldaño: `TESTED` (pruebas en Actions). La regresión completa es la CI del PR: su resultado está en el PR.

## Completado
| ID | Qué se logró | Prueba | Rojo sin el arreglo |
|---|---|---|---|
| M1 | Cambiar el correo cierra las demás sesiones | CU09CorreoDelPerfilTest | sí |
| M2 | Aviso siempre en la app; al correo anterior por la cola de envíos | CU80CorreoCambiadoTest, CU09 | sí |
| M3 | El envío sale después de responder; ni demora ni error delatan un correo ajeno | CU09 | sí |
| M4 | La app dice la espera de 24 h antes de confirmar | correo_de_cuenta_test.dart y capturas | sí |
| M5 | Total 140/día y 28/hora, bajo los 150 y 30 de la pasarela | test_topes_de_whatsapp.py | sí |
| M6 | Parte reservada al ingreso de quien solo tiene celular | CU04CelularSinOtroCanalTest | sí |
| M7 | La pasarela se consulta sin la transacción del ingreso | CU04CelularSinOtroCanalTest | sí |
| M8 | Sin tópico `aportaya.identidad.persona_` | test_listar_topicos.py | sí |
| M9 | Nota del próximo pase en `despliegue/TEST.md` | lectura | no aplica (documento) |

## A medias
ninguna.

## Pendiente
ninguna del encargo. Fusionar el PR no lo hace este trabajo.

## Evidencia
[evidencia/rojo-sin-arreglos.txt](./evidencia/rojo-sin-arreglos.txt)

## No cubierto
- Nada se probó contra la pasarela real, un correo real, Kafka real ni un teléfono. No se desplegó nada.
- El consumidor de Kafka `ConsumidorDeCorreoCambiadoKafka` no tiene prueba propia de lectura del mensaje.
- El reintento de un envío fallido es el de la cola existente: aquí solo se comprueba que queda en cola.
- Las pruebas de tope cambiaron sus números porque cambió la regla (50 → 35 confirmaciones del alta; 30 por cuarto de hora
  → 20 por hora del alta).

## Qué queda sin cerrar (punto 6)
- Agotar la parte del alta cuesta menos que antes: 4 redes los envíos de una hora y 3 las confirmaciones. Quien no tiene
  correo no puede registrarse mientras dure.
- La pasarela admite un código por número cada 60 s: quien pida sin parar para un número ajeno puede demorarle el ingreso.
- El tope diario por número y red del ingreso se cuenta sobre códigos de ingreso; el total diario (140) sigue siendo común.
- Quien conozca la clave de varias cuentas solo con celular puede gastar la parte reservada.
- Si alguien cambia los topes por variable de entorno en Coolify, la comparación automática no lo ve.

## Desvíos del plan
- El plan se escribió después de la primera tanda de código, contra la regla 20.
- El tope por cuarto de hora pasó a ser por hora (`IDENTIDAD_WHATSAPP_TOTAL_POR_HORA`): con 30 cada 15 minutos se podía
  gastar en un cuarto de hora todo lo que la pasarela admite en una hora y la reserva no servía.
- Los rojos se tomaron quitando cada arreglo del código final en una rama temporal, que después se borró.

## Riesgos residuales
- Si el envío del código falla, la persona ya no ve el error: no le llega y vuelve a pedirlo.
- Sin `CONTACTO_LLAVES` el aviso al correo anterior sigue saliendo desde identidad en un único intento.
- Durante el ingreso con código de celular se conserva el turno de cálculo mientras contesta la pasarela (no la
  transacción), y el ingreso recorre dos veces la comprobación de la clave.
- En TEST faltan los dos tópicos y las filas de semilla nuevas: sin ellas el aviso va a la cola muerta.

## Decisiones y ambigüedades
- «Dejando viva la actual»: como el cambio de clave de un participante. Un token sin `sesion_id` cierra todas.
- La advertencia de 24 h se muestra también al cambiar el correo, porque la regla vale igual.
- Los números de la reserva (8/hora, 30/día, 15 confirmaciones) son provisorios; a confirmar con Pablo.
