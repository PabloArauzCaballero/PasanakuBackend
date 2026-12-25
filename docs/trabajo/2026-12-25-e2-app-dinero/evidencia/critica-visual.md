# Crítica visual — E2

Generador: `apps/movil/test/capturas/e2_dinero_capturas_test.dart` · 23 escenas × 360, 768 y 1280 px × claro y oscuro = 138 capturas, con la tipografía real y datos sintéticos. No se versionan (regla 40). Es la app dibujada por `flutter test`: no un teléfono, ni la cámara, ni TEST.

| # | Lo que se vio | Gravedad | Qué se hizo |
|---|---|---|---|
| 1 | «Simular carga» quedaba debajo del borde a 360 px | P1 | Va en el pie, al lado del botón principal |
| 2 | El costo del retiro quedaba fuera de vista cuando el botón ya decía «Confirmar» | P1 | La pantalla baja sola hasta el desglose y el pie dice «Recibís … en …» |
| 3 | «Registrar mi cuenta» quedaba debajo del borde al retirar sin cuenta | P1 | El aviso va primero |
| 4 | La tecla «0» quedaba tapada al escribir el primer dígito (360×740): se escribía 5 en vez de 50 | P1 | El pie no crece al escribir, ni en Retirar ni en Pagar |
| 5 | En el paso del código no se veía cuánto ni adónde | P1 | «Recibís … en …» arriba del código |
| 6 | Un aviso flotante tapaba el botón al acreditarse la carga | P2 | Se quitó: la pantalla ya lo dice |
| 7 | «vence en Faltan 9 min» | P2 | «Vencimiento: Faltan 9 min» |
| 8 | Con el importe escrito a mano, a quién se le paga quedaba fuera de vista al autorizar | P1 | «Le pagás a …» fijo junto al botón |
| 9 | El retiro que no salió mostraba el neto (Bs 49) y un costo, aunque volvió el monto entero (Bs 50) | P1 | Muestra el monto que volvió, sin costo |
| 10 | En la escena 08 el doble acreditaba 50 con un neto cotizado de 49 | — (doble) | Se corrigió el doble; la app muestra lo que dice el servidor |
| 11 | El golden de la lámina de la tienda (`aso_1_inicio`) salía con la tarjeta «Entorno de prueba» | P1 | Los goldens de Inicio se dibujan como los ve el público |
| 12 | El paso del código del pago (contrato 3.0.0) se hizo con destinatario e importe arriba | — | Escena 21, en los tres anchos |
| 13 | En Transferir a 360×740 la fila «, 0 ⌫» quedaba tapada: 25,50 se escribía 255 | P1 | Menos aire entre los campos; la prueba «todas las teclas se alcanzan» ahora incluye Transferir |

**Quedan, P2:** en Inicio de escritorio sin billetera activa las cuatro acciones se separan mucho; la cabecera de «Pagar con QR» y de «Tu identidad» pone el título debajo de la flecha, como ya hacían esas pantallas.

P0 y P1 propios abiertos: ninguno.
