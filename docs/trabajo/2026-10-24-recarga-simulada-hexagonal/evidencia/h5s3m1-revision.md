# H5.S3.M1 — revisión visual de la orden de recarga por QR (2026-12-09)

24 goldens en `apps/movil/test/goldens/imagenes/h5_recarga_qr/`: 4 estados (esperando, acreditada,
rechazada, vencida) × 360/412/600 dp × claro/oscuro, generados en Linux con Flutter 3.44.8.
Datos sintéticos; el QR no pertenece a ningún banco. Miradas una por una: esperando claro 360,
esperando oscuro 600, acreditada claro 600, rechazada oscuro 412, vencida claro 360.

Lo que se vio:
- Esperando: estado con texto («Esperando la confirmación del banco») además del punto; monto
  grande; QR con fondo blanco legible en oscuro; «El QR vence en Faltan 10 min»; sello «QR de
  prueba» con ícono y texto. En 360 el contenido pasa del alto y se desplaza (los pasos quedan
  bajo el pliegue): la acción «Simular pago» queda anclada abajo.
- Acreditada: tilde, monto acreditado en verde con texto, tres etapas cumplidas, saldo releído.
- Rechazada y vencida: título, qué hacer (no pagar de nuevo) y única salida «Generar otro QR».
  Sin QR ni «Simular pago».
- Sin cortes ni solapes en los tres anchos; contraste correcto en ambos temas a ojo.
No cubierto: lector de pantalla real, texto al 200 %, tableta ≥ 768 dp.
