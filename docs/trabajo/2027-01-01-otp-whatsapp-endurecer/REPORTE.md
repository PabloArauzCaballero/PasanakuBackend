> **AVANCE: 10 / 10 — 100 %** (condicionado a la CI del último commit del PR #1305: si no está en verde, no vale).

# Reporte — endurecer el código por WhatsApp y el correo desde el perfil

- Fecha: 2027-01-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-correo-del-perfil-20270101` · PR #1305 (borrador).
- Peldaño: `TESTED` contra dobles declarados (pasarela en memoria o HTTP falso; servidor simulado en la app). La pasarela real y un mensaje real: no ejercitados. El interruptor sigue apagado.

## Completado
| ID | Qué se logró | Prueba (en GitHub Actions) | Rojo antes |
|---|---|---|---|
| H1.S1.M1-M2 | Correo desde el perfil: pide la clave, confirma con código, responde igual ante un correo ajeno, avisa al anterior, topes, auditoría, 24 h sin actos de dinero | `CU09CorreoDelPerfilTest` (7) | — |
| H1.S2.M1-M2 | Pantalla y oferta a quien no tiene correo; capturas de Linux miradas | `correo_de_cuenta_test.dart`, goldens | — |
| H2.S1.M1 (M2) | Solo celular no queda trabado; quien adivina no gana nada | `CU04CelularSinOtroCanalTest` (2) | sí, 2/2 (`evidencia/M2-rojo-antes.txt`) |
| H2.S1.M2 (M1) | Topes de envío y de confirmación por red, número, total y día | `CU01TopesDelCelularTest` | no demostrado |
| H2.S1.M3 (M3) | Un envío lento deja el código confirmable | `CU01VerificacionCelularTest.unEnvioLentoNoInutilizaElCodigo`, `OpenWaOtpAdaptadorTest.unEnvioQueNoContestaNoSeRepite` | no demostrado |
| H2.S1.M4 (M4) | La app avisa que la confirmación venció y deja pedir otro (celular y correo) | `alta_por_whatsapp_test.dart`, `alta_confirmacion_vencida_test.dart` | no demostrado |
| H2.S2.M1 | `/64` en IPv6; se rechaza todo pedido desde la pasarela; comentarios y ADR | `FiltroDeLaPasarelaTest`, `CU01TopesDelCelularTest.enIpv6CuentaElSesentaYCuatro` | no demostrado |
| H2.S2.M2 | CU40 mira solo lo suyo | `CU40CuantoQuedaTest` | falla intermitente, no reproducida |

## A medias
ninguna.

## Pendiente
ninguna.

## Evidencia
La CI del PR #1305. Corridas anteriores que marcaron fallos y quedaron corregidos: barrido de salidas y secretos, `StepUpTest`,
transacción textual en `CorreoDelPerfil`, `CU04Autenticar` en 300 líneas, cupo del piloto compartido entre pruebas, goldens y formato.

## No cubierto
- Envío y confirmación con la pasarela real y un número real.
- M1, M3, M4 y las bajas no se mostraron en rojo sin el arreglo (solo M2).
- Humo de la app contra un backend real; dispositivo físico.
- Recuperación asistida de una cuenta solo con celular sin identidad verificada.

## Desvíos del plan
- Todo se compiló y probó en Actions desde el reinicio de la Mac; hubo flujos temporales de capturas, ya quitados.

## Riesgos residuales
- Tope por red de 5 envíos por hora: gente detrás de un mismo CGNAT puede quedarse sin WhatsApp (queda el correo).
- Con la pasarela apagada, una cuenta solo con celular pasada del techo espera la ventana de 24 h.
- El compose crea la red `aportaya-whatsapp` aun con el interruptor apagado.

## Decisiones y ambigüedades (confirma el dueño)
1. El código por WhatsApp como paso extra del ingreso, solo para quien no tiene otro canal. Recomendación: aceptarlo.
2. Agregar o cambiar el correo frena 24 h los actos de dinero. Recomendación: mantenerlo.
3. Alta abandonada solo con celular: antes de enviarla no hay cuenta; después se entra con teléfono y clave, y si olvida la
   clave solo queda la recuperación asistida. Recomendación: ofrecer el correo al terminar el alta.
