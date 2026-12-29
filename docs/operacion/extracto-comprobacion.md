# Extracto: comprobación pública (CU-15)

Para desplegar `nucleo-financiero`:

- `URL_COMPROBAR_EXTRACTO` llega **vacía** por defecto. Vacía, el QR del PDF lleva solo el código y quien lo recibe tiene que
  buscar la página. En el entorno desplegado va la dirección pública (https) de la página que comprueba extractos.
- El código de un extracto **no vence**: la página lo dice.
- Antes de desplegar, aplicar `sql/`: los reportes del libro usan `fn_ctb_inicios_de_periodo`.
- La ruta `/extractos` del borde espera 75 s (armar un PDF puede llevar hasta 60 s): se regenera con
  `python3 scripts/generar_gateway.py`.
