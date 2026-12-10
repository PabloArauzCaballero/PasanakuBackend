# Revisión de capturas — dec6 (2026-12-10)

Las capturas se generan en `evidencia/capturas/` (72 PNG, no versionados: el repo no versiona capturas)
con `flutter test --update-goldens test/capturas/rediseno/h6_dec6_capturas_test.dart` (Linux, Flutter 3.44.8).
Matriz: 3 anchos (360, 412, 768) × 2 temas × estados. **Miradas** (no solo tomadas):

| Flujo | Mirada | Hallazgo |
|---|---|---|
| traspaso-revisar 768 claro | sí | comparación entrega \| recibe lado a lado con flecha; correcto |
| traspaso-revisar 360 oscuro | sí | apilada con flecha hacia abajo; chips en palabras; el pie tapa el cuerpo que se desplaza (esperado) |
| libro-datos 412 claro | sí | pozo héroe, movimientos con signo y fecha, sello debajo; correcto |
| libro-peor-caso 360 oscuro (200 %) | sí | **defecto**: el pozo se partía en «12.3 / 45.678, / 90». Arreglado con `FittedBox` y re-capturado: la cifra queda en una línea |
| libro-vacio 768 claro | sí | el vacío explica por qué y qué esperar; el sello sigue |
| libro-error 412 oscuro | sí | error accionable («Volver a intentar»); el sello sigue visible |
| baja-saldo 360 oscuro | sí | alerta de rechazo con título y detalle, no solo color |
| baja-recibida 412 claro | sí | `EstadoDeTramite` + «Volver al perfil» |
| baja-error 768 claro | sí | error accionable, botón cambia a «Probar de nuevo» |
| crear-grupo paso 1 360 claro, paso 3 412 oscuro (dec5) | sí | pasos, vista previa y aporte protagonista; correcto |
| sorteo-turno-rueda 360 oscuro (dec5) | sí | rueda + pasos + compromiso/semilla; correcto |

Observaciones fuera de alcance (anotadas, no arregladas): el título «Transparencia del grupo» se parte en
«Transparen/cia» a 360 con texto al 200 % (cabecera compartida); sin tope de ancho en 768 en las pantallas
de baja y transparencia. No se capturó el resto de la matriz una por una: se miraron las celdas de la tabla.
