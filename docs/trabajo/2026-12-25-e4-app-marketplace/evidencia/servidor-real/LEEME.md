# Cómo repetir el recorrido contra servidores reales

Solo sintético y descartable. Los archivos `.txt` se copian afuera del repo sin esa extensión.

1. `export TRABAJO=<carpeta fuera del repo> TMPDIR=$TRABAJO` y una copia del servidor:
   `git worktree add --detach $TRABAJO/dev origin/dev` (o la rama de E3).
2. En esa copia, `despliegue/ensayos/ciclo_central_stack.sh`: dejar
   `SERVICIOS=(identidad nucleo-financiero publicidad conversaciones tarifas)`. No hacen falta los 17.
3. Correrlo. Los tópicos se crean de a uno y tardan; `Topicos.java.txt` los crea juntos en dos segundos.
   Termina con «servicios healthy: 6/6».
4. Sobre `dev`: `docker exec -i aportaya-postgres psql -U pasanaku -d pasanaku < politica-compra.sql`. Sin eso, comprar da 500.
5. Sesiones: `CICLO_URL=http://127.0.0.1 PYTHONPATH=$TRABAJO/ciclo_central/pylib python3 sesiones.py`. Genera una contraseña al
   azar y deja `token` y `token_negocio` en `$TRABAJO/ciclo_central/secretos`. Duran unos 15 minutos.
6. Copiar el recorrido a `apps/movil/test/zz_servidor_real_test.dart` y correr, con `X=$TRABAJO/ciclo_central/secretos`:
   `TOKEN=$X/token TOKEN_NEGOCIO=$X/token_negocio flutter test test/zz_servidor_real_test.dart --dart-define=API=http://127.0.0.1/api/v1`.
   No se versiona como prueba porque sin servidor falla.
7. Para que el comercio cobre hacen falta los dos cambios de `pago-al-comercio.diff.txt` (tarifas y nucleo).
8. Al terminar: `ciclo_central_stack.sh --bajar`, borrar `$TRABAJO/ciclo_central/secretos` y `git worktree remove`.

Las imprime todas como `OK` o `ERROR`: la prueba en verde solo dice que listó ofertas; el resultado se lee en la salida.

## Con segunda confirmación (publicidad 4.0.0)

Servidor: la rama de E3 (`3b9c6bf41` o posterior) con la de E1 y el #991 fusionadas en la copia. `recorrido_con_confirmacion_test.dart.txt`
abre el desafío real en identidad; además de `TOKEN` y `TOKEN_NEGOCIO` necesita `TRABAJO` y `TOTP_PY` (la ruta de `totp.py`).
- `CAIDA=si`: apaga `tarifas` al confirmar la entrega y la enciende después.
- `TRABADA=si` (con la anterior): deja la compra en PAGO_FALLIDO, como quedaban antes del arreglo.
- `comision-sintetica.sql`: carga una comisión inventada de 3,33 % para ver la tercera línea del asiento.

No hacen falta `politica-compra.sql` ni `pago-al-comercio.diff.txt`.

Con la hoja de E2 ya no hace falta reemplazar la confirmación: el código se escribe en las seis casillas, desde la primera, con una
pausa entre números. La salida está en `../servidor-real-con-hoja-de-e2.txt`.
