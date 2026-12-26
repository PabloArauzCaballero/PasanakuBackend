# Riesgos de fusionar a `main`

Comprobado el 2026-12-25 con `dev` = `d3d7f9ca5` y `main` = `38e5fe977`.

## 1. La landing se publica sí o sí

- **Los datos de ejemplo ya son públicos.** El sitio responde 200 y su `index.html` es idéntico al de `main`: 0 líneas de diferencia. Se publicó por última vez desde `main` el 2026-10-04.
- **No alcanza con dejar `landing/` igual.** El workflow filtra por carpeta, pero GitHub documenta: «If a push contains more than 1,000 commits, the workflow will always run». A `main` irían 6386 commits.
- **Qué cambiaría en el sitio:** un solo bloque, «Fondo de garantía» → «Fondo del grupo», con la promesa de devolver a cada uno lo aportado menos lo incobrable. El resto queda como está hoy.

Lo que sigue siendo falso o de ejemplo en lo publicado:

| Qué | Por qué importa |
|---|---|
| `hola@aportaya.bo`, en los botones y el pie | El dominio no existe (DNS responde NXDOMAIN): nadie recibe esos correos |
| «te avisamos apenas abramos los primeros grupos» | No hay lista de espera confirmada |
| «comisión pequeña por juego, con el tarifario publicado» | No hay tarifario aprobado |
| 99 casos de uso, 305 tablas, 14 servicios | En `dev` hay 135, 384 y 17 |
| Marisol, Las Comadres, saldos y hashes | Son de ejemplo y la página no lo dice |

**Ya en `dev` (#1010, `8a2ab6df6`)**, que hace esto. No publica ni despublica nada:
1. saque el correo y los botones que dependen de él, o ponga una casilla real que dé el usuario;
2. saque la promesa de aviso y la frase del tarifario;
3. rotule la pantalla y la cadena como «Ejemplo»;
4. actualice las cifras, o las quite;
5. deje el workflow solo con disparo manual (`workflow_dispatch`): así fusionar a `main` no publica nada y publicar pasa a ser una decisión aparte.

El punto 5 solo evita la publicación si viaja en el mismo push a `main`: GitHub usa el workflow del commit que llega.
Con el punto 5 solo, el sitio sigue mostrando lo de hoy. Para corregir lo ya publicado hacen falta los puntos 1 a 4 y publicar.

## 2. Los 40 commits que `main` tiene y `dev` no

Son 20 cambios de dependabot y sus 20 fusiones. No hay código de producto. Al unir hay 5 conflictos: `ci.yml`, `pubspec.lock`, `pubspec.yaml`, `libs.versions.toml` y `yarn.lock`.

**En seguridad no se pierde nada: `dev` está mejor.** Comparé contra OSV las versiones fijadas en los lockfiles de las dos ramas:

| | `main` | `dev` |
|---|---|---|
| Paquetes con avisos conocidos | 39 | 8 |
| Avisos que aparecen al pasar de `main` a `dev` | — | 0 |
| Avisos que desaparecen | — | 111, entre ellos Tomcat y WebFlux |

- **Backend: no baja ninguna versión fijada.** El catálogo de `main` dice Spring Boot 4.2.0, pero sus lockfiles siguen en 3.5.16: esa subida nunca llegó a compilar. `main` está en rojo en compilación, OSV y dependencias.
- **Web: bajan 143 paquetes** (por ejemplo Angular 22.2.4 → 22.2.1). Sin avisos nuevos.
- **App: bajan 17** (`flutter_secure_storage` 11.2.0 → 10.3.2, `go_router` 18 → 17). Sin avisos nuevos.
- **CI: las acciones de GitHub vuelven a versiones mayores anteriores**, por ejemplo `checkout` v7 → v4. OSV de los lockfiles no cubre las acciones: no lo comprobé.

**Lo que sigue abierto en las dos ramas** y llegaría a producción: 13 avisos, 7 de ellos críticos, en `kafka-clients` 3.9.2, Spring Boot 3.5.16 y Spring 6.2.19. Todos tienen excepción hasta el 2027-01-24 (punto 5). La salida de fondo es Spring Boot 4.

**Propuesta.** Resolver los 5 conflictos con la versión de `dev`, que es la probada, y dejar que dependabot reabra sus subidas contra el `main` nuevo. Es lo mismo que hizo #972.

## 3. Otros

- `main` no tiene protección de rama: no exige aprobaciones ni CI. El control es solo la disciplina de quien fusiona.
- Fusionar a `main` no despliega producción: ningún workflow lo hace. Corre además «Punta a punta — solo en main», que en `dev` no corre, así que puede aparecer ahí un rojo nuevo.
- #972 lleva `dev` en `a1839f59`: quedó viejo y se saltea `test`. Convendría cerrarlo cuando exista el PR definitivo; lo decide su dueña.

## 4. Bloquear los pagos del ERP en producción (condición 24)

**En curso**, en la rama `claude/d1-pases-20261225-h4`: el gateway de producción responde 404 a pagar una factura de proveedor y a
registrar un cobro. En TEST siguen andando y el resto del ERP no cambia. Para habilitarlas se quitan de
`despliegue/kong/rutas-solo-test.yml`, con decisión registrada. La lectura de pagos del ERP también queda cerrada en el gateway mientras el ERP esté apagado (acordado con la orquestadora). Corta lo que entra por el gateway, que es la única entrada pública.

## 5. Avisos de seguridad abiertos

Ver [AVISOS-DE-SEGURIDAD.md](./AVISOS-DE-SEGURIDAD.md). Los 13 tienen excepción hasta el 2027-01-24. Lo que nadie cubre es el
servidor de Kafka.

## 6. Los commits propios de `test`

`test` tiene 13 commits que `dev` no tiene, sin contar fusiones. No aportan contenido: comparado con la base común, la diferencia
es de 0 archivos. Son copias de evidencias y arreglos que ya están en `dev`.

Evidencia: `evidencia/osv-main-contra-dev.txt` y `evidencia/versiones-main-contra-dev.txt`.

## 7. Retiros pendientes en la base de `main`

`dev` quitó el estado `EN_REVISION`, que esperaba una segunda firma. Si queda un retiro así, el esquema nuevo frena sin cambiar nada. **Lo resuelve una persona antes del pase**, nunca
un guion. Consulta previa, que tiene que salir **vacía** (la escribió E1; no la corrimos contra una base real de `main`):

```sql
SELECT o.estado, count(*) AS ordenes, o.moneda, sum(o.monto_solicitado) AS importe,
       count(*) FILTER (WHERE r.estado = 'VIGENTE') AS con_retencion_vigente
  FROM nucleo_financiero.orden_retiro o LEFT JOIN nucleo_financiero.retencion_saldo r ON r.id = o.retencion_id
 WHERE o.estado IN ('EN_REVISION', 'AUTORIZADA') GROUP BY o.estado, o.moneda ORDER BY 1, 3;
```

- **`EN_REVISION`:** rechazarlo en la versión vieja, por alguien distinto de quien lo pidió. Eso libera el saldo, y la persona vuelve a pedirlo después del pase.
- **No pasarlo a `AUTORIZADA`:** en `main` nadie paga esas órdenes, y la versión nueva sí las tomaría.
- **Si ya hay una `AUTORIZADA`:** parar y avisar a E1. No hay una salida clara para ese caso.

## 8. Personas y decisiones que producción necesita antes

- **Dos personas con `ADMIN_PLATAFORMA`.** Quien publica un tarifario no lo pone en vigencia, y quien define una regla automática no la enciende. Con una sola, ninguna se completa.
- **Dos con `TESORERIA`**, para cuando las operaciones a mano pidan una segunda persona (condición 114).
- **`SOCIOS_KYB_NIVEL_KYC_MINIMO`:** qué nivel de identidad se le exige a quien representa a un negocio. Lo deciden Cumplimiento y el usuario. `BASICO` es solo para TEST.
- **Reglas automáticas apagadas de antes** (E13 `-h15`): hay que volver a definirlas para poder encenderlas, porque no guardan quién las definió.
- **`kyc` y el backoffice se despliegan juntos** (E13 `-h16`): con un backoffice viejo no se abren las fotos de los expedientes.
- **El dueño del esquema no es superusuario** (condición 131). Necesita `BYPASSRLS`, `CREATEDB` y `CREATEROLE`; lo ensayé así y el esquema entra dos veces. Tiene que haber creado él los roles, o tener permiso de administrarlos.
- **Control de listas cerrado.** Con un perfil que no sea `local`, `cumplimiento` no usa las listas simuladas aunque la variable esté en `true`. Comprobar que su registro no diga `DOBLE DECLARADO`.
- **Saldos contables** (condición 68, E15 `-h13`): antes del esquema, `despliegue/diagnosticos/saldos_contables_distintos_del_mayor.sql`, que solo lee. Si devuelve una fila, no se despliega.
- **Orden entre servicios.** En TEST la entrada está cerrada y se despliegan juntos. En producción, el esquema va siempre primero, y después:
  - cuota con segunda confirmación (E17): `grupos`, `identidad`, `aportes`, app;
  - retiros de grupos (E11): `aportes`, `nucleo-financiero`, `grupos`;
  - negocio frenado (condición 84): `publicidad` (E7) y después `nucleo-financiero` (E1). Al revés no se pierde plata, pero ningún negocio puede retirar;
  - retención de una inversión (condición 130): `nucleo-financiero` e `inversiones` juntos (#1105), y el esquema en el mismo corte.
- **Contabilidad de E14 y ERP:** primero el esquema y enseguida `erp`. En el medio no se pueden generar estados financieros.
- **Devoluciones** (condición 135): el esquema y `nucleo-financiero` en la misma ventana, con Finanzas avisada de no aprobar devoluciones. Después, reprocesar la cola de error de `aportaya.aportes.reembolso_ejecutado`.
- **Retenciones de autoridad sin bloqueo** (condición 130): contarlas antes; con la regla nueva no se pueden cerrar solas, así que cada una la resuelve una persona. Solo lee:

```sql
SELECT count(*) FROM nucleo_financiero.retencion_saldo r WHERE r.estado = 'VIGENTE' AND r.motivo = 'ORDEN_AUTORIDAD'
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.bloqueo_saldo b WHERE b.retencion_id = r.id);
```

- **Memoria de `identidad`** (condición 171): 1024 MB con 10 conexiones por réplica exige también el tope de E17. No desplegar una mitad sola.
- **Tarifa de compra en la tienda** (#1121): después de las semillas y antes de levantar `tarifas`, la consulta de E1 (#1134). Solo lee. `psql` termina en 0 aunque diga `PARAR`, así que se lee el texto; si no dice `SEGUIR`, falla o no
  contesta, **el pase no sigue**. Una persona carga una versión nueva del tarifario; no se inventa ningún precio. Probado con los tres casos: completo, con una tarifa de menos y con la consulta fallando.

```bash
v=$(sql -X -tA < despliegue/diagnosticos/tarifario_vigente_incompleto.sql | tail -1 | cut -d'|' -f1); if [ "$v" = SEGUIR ]; then echo SEGUIR; else echo "PARAR (respuesta: ${v:-ninguna})"; false; fi
```

- **Aviso de un precio nuevo** (condición 137, E15 y E12): `tarifas` y `notificaciones` salen juntas. Antes, `despliegue/diagnosticos/tarifarios_con_aviso_sin_constancia.sql`, que solo lee; con alguna fila decide Cumplimiento.
- **Políticas de mora sin moneda** (condición 156, #1137): correr antes la consulta del paso 3 de la guía. Con filas, no se despliega hasta que tengan su moneda.
- **Medición de operaciones** (E18): antes del esquema, Cumplimiento ve los dos cuadros del paso 3 de la guía y los acepta por escrito. Sin eso no se despliega. Después, `TOTAL` tiene que dar `0`.

## 9. Recargas con dinero real (condición 123)

Siguen cerradas hasta que se cumplan las tres cosas:

1. Hay un adaptador real de la pasarela, contratado y probado. Con otro modo, `nucleo-financiero` no arranca.
2. Esta consulta, que solo lee, da `0`:

```sql
SELECT count(DISTINCT o.id) FROM nucleo_financiero.orden_recarga o
  JOIN nucleo_financiero.discrepancia_proveedor d ON d.referencia_id = o.id AND d.referencia_tipo = 'ORDEN_RECARGA'
 WHERE o.estado <> 'ACREDITADA' AND d.tipo IN ('ESTADO_CONTRADICTORIO', 'MONTO_DISTINTO');
```

3. Está desplegado el cambio de E6 que vuelve a preguntar por las órdenes vencidas.

## 10. Reconocimiento de grupos cerrados (condición 167)

Va después de TEST, y solo si #1150 (T1) está aprobado:

- El esquema suma una tabla, `transparencia.logro_pendiente`. No toca filas existentes.
- Un trabajo revisa cada hora los grupos con el reconocimiento pendiente.
- Los grupos cerrados antes del cambio necesitan un reproceso, **después** de desplegar `transparencia`. Los pasos están en el `REPORTE.md` de ese PR.

## 11. La app vieja y el aviso previo (condición 186)

Al pasar a producción, quien tenga una app anterior no va a poder transferir, comprar, pagar la cuota ni cambiar la cuenta donde cobra. No se mueve plata, pero esa app dice «Algo salió mal de nuestro
lado. Probá de nuevo en un momento». La condición 186 (E2) lo corrige para la próxima vez; **la primera vez el mensaje sale igual**. Por eso el aviso es parte del pase:

- [ ] La app nueva está publicada y se puede instalar antes de abrir.
- [ ] **El día antes**, aviso por la campana y por push: hay una versión nueva, y hace falta actualizar la app para seguir operando.
- [ ] **Al reabrir**, el mismo aviso otra vez.
- [ ] Soporte tiene la respuesta lista antes de abrir: «Tu plata está bien y no se te cobró nada. Actualizá la app y volvé a intentar».
- [ ] Los dos avisos se probaron antes en TEST, con cuentas de prueba. Hoy el envío real por push figura como pendiente en la guía de TEST.

Sin estos puntos no se abre producción.

## 11-B. Registros con datos de la dirección (condición 191)

- [ ] Los tres sitios y Kong traen el registro sin la consulta, y el proxy de Coolify no la escribe. Las comprobaciones son las del paso 7 de la guía de TEST.
- [ ] Las búsquedas de personas ya no viajan en la dirección (E17 y E13). La ubicación del catálogo viaja redondeada a cerca de 1 km y no queda en los registros.
- [ ] Toda base restaurada o copiada recibe otra vez el esquema antes de usarse, y `consultas/permisos-de-la-base.sql` dice `SEGUIR`.

## 12. Reversos deshechos

Antes del pase a producción, correr también `consultas/reversos-deshechos.sql` con un usuario que pueda leer `nucleo_financiero`. Solo lee y da cantidades. No frena el pase: si devuelve filas, las revisa Contabilidad, igual que en
la guía de TEST.

## 13. Los asientos de entregas, coberturas y comisiones

`CONSUMO_DE_ASIENTOS_HABILITADO` va en `true`. Con el perfil `production`, `nucleo-financiero` no arranca así hasta que se declare `CUENTAS_LOGICAS_APTO_PRODUCCION=true`, y eso se carga **solo después** de lo primero de esta lista:

- [ ] Contabilidad confirmó por escrito a qué cuenta del plan va cada una. **Sin esa confirmación, el pase a producción no empieza.** No se resuelve apagando el interruptor.
- [ ] El orden es: condición 28 (E15) en `main`, conteo, interruptor, comprobación. Sin la 28 ninguna comisión se asienta. Si el pase cruza un fin de mes o de año, lo anterior queda en el mes nuevo: avisarlo a Contabilidad.
- [ ] Contabilidad sabe que lo atrasado entra de golpe con la fecha de ese día, no la del hecho, y que no tiene que cargarlo a mano. No hay ningún cierre de mes en curso.
- [ ] Antes de encender, `consultas/devoluciones-sin-aplicar.sql`: si algo espera, Tesorería lo mira primero. Después, nada espera y ninguna fila «mal» pasa de `0`.
- [ ] La herramienta de T1 para volver a publicar lo que Kafka ya no guarda está aprobada y ensayada con mensajes vencidos.
- [ ] Después del corte, «entregas sin asiento» da `0`.

## 14. Una credencial del almacén por servicio (condiciones 117 y 189)

Con #1100. Cada servicio que guarda archivos (`kyc`, `identidad`, `conversaciones` y `publicidad`) entra con su propia cuenta, que solo alcanza lo suyo. El orden:

- [ ] **En paralelo:** `cuentas-del-almacen.sh crear` y `comprobar`, que tiene que decir `SEGUIR`. No corta nada: los servicios siguen con la credencial común.
- [ ] Cargar las variables en Coolify, dos por servicio, y borrar el archivo con `shred -u`.
- [ ] **De a uno:** redesplegar un servicio, guardar y abrir un archivo de prueba, y recién entonces el siguiente. Si uno falla, vuelve solo ese a la versión anterior, que usa la común.
- [ ] **Al final:** con los cuatro cambiados, cambiar la clave de la credencial común. Es la cuenta principal del almacén: queda solo para su contenedor y para administrarlo. Desde ahí ya no se puede volver a la versión anterior sin cargarla de nuevo.
- [ ] Volver a correr `comprobar`, y abrir un archivo de cada servicio.
- [ ] El ERP va a guardar facturas de proveedor en `factura/` (E14; todavía no hay código). Su cuenta ya está en `claude/d1-pases-20261225-h26`, encima de #1100: 40 combinaciones bien contra un almacén real. Cualquier otro servicio, primero suma su carpeta y su cuenta en el guion y en `CuentaDelAlmacen`.

Falta ensayar el cambio de a uno y el cambio de clave: está probado que cada cuenta alcanza solo lo suyo, no el paso de una a otra.

## 15. Requisitos para encender (condiciones 195, 196, 199, 200, 201, 206, 235 y 237)

- [ ] **Disolución y reemplazo:** solo con la 195 y la 237 cerradas.
- [ ] **Retiros de negocios:** solo con la 196, la 206, la 220, la 221 y la 235 cerradas, y el visto de R7. Además: #1181 en ese ambiente, probado con dos equipos retirando a la vez; la rama del retiro del portal de E9 (74edf6bca, sin subir), con el visto de R1; la 194 (E1), en producción; y el tope de 3 retiros por día confirmado por Legal. Sin respuesta de Cumplimiento, la plata no sale.
- [ ] **Inversiones (`INVERSIONES_ORDENES_HABILITADAS`):** solo con la cuenta definida por Contabilidad y sus asientos en el código (condición 270), y con la 150 y la 260 cerradas.
- [ ] **Medidas sobre cuentas:** solo con la 199 cerrada: cada medida se avisa y la entrega queda registrada.
- [ ] **Proveedor de correo definitivo:** tiene que informar los rebotes, y el sistema leerlos y registrarlos (E12). Hasta entonces, que el correo salga no cuenta como aviso entregado ni hace correr ningún plazo:
  `IDENTIDAD_MEDIDAS_CORREO_ALCANZA=false`. Encenderla exige un rebote provocado que quede registrado.
- [ ] **Reversar cuotas pagadas por QR:** solo con la 201 cerrada. Es obligatoria antes de producción.
- [ ] **Restituciones pendientes:** Tesorería las cierra como dice la 200, entre dos personas y con su asiento.

## 16. Si las alarmas y los avisos se caen a la vez (condición 207)

- [ ] Si `alarmas` y `notificaciones` se detienen juntas, el vigía del servidor las levanta y lo anota, pero no le llega a ninguna persona (E6). Antes de producción, una persona de guardia se entera por un canal que no dependa de esos dos servicios ni del mismo servidor, y se prueba apagándolos.

## 17. El método del IVA (#1139)

Antes de desplegar, mirar `catalogo.impuesto`. Si quedaron dos versiones **distintas** del mismo impuesto con fechas que se pisan, el despliegue se frena a propósito (R-TAR-26): Contabilidad decide cuál vale. Las repetidas iguales se cierran solas (E1; lo comprobó R1).

## 18. Confirmaciones con código

`CUOTA_EXIGIR_SEGUNDO_FACTOR` y `CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR` van en `true`. En producción, con `false` el servicio no arranca. Por eso el arreglo de E17 para cuentas suspendidas (condición 241) tiene que estar **antes** del despliegue a producción, no después.

## 19. Dos consultas antes de desplegar

Solo leen, y las dos tienen que dar `0`. Si no:

- `SELECT count(*) FROM garantia.fondo_garantia` (también antes de TEST): no empezar y avisar a F1 y a R7.
- `SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE estado = 'EN_PROCESO' AND referencia_proveedor IS DISTINCT FROM id::text`, para #1181: no encender el despacho de retiros y avisar a E1.

## 20. El registro contable, encendido (condición 229, #1032)

- [ ] `CONSUMO_DE_ASIENTOS_HABILITADO` y el consumo de aportes, encendidos: con cualquiera apagado, `nucleo-financiero` no arranca en producción. No se apagan para hacerlo arrancar.
- [ ] `CUENTAS_LOGICAS_APTO_PRODUCCION=true` se carga recién cuando Contabilidad confirme las cuentas por escrito (condición 21). Sin cargarla vale `false` y no arranca, a propósito.
- [ ] **Otras dos por las que `nucleo-financiero` no arranca en producción, también a propósito** (T2; lo confirmé en el código): `SOCIOS_RETIRO_EXIGIR_LIGADO` tiene que estar en `true`, y `SOCIOS_RETIROS_HABILITADOS` apagado mientras no exista el dictamen L-11 (`SOCIOS_RETIROS_DICTAMEN_L11`).
- [ ] **Ninguna de estas tres se carga solo para que el servicio arranque.** La decide quien es responsable de cada una, por escrito. Si el servicio no arranca por esto, se para y se le pregunta.

## 21. La cotización oficial (condición 102, E18)

Requisito de red de producción: `tarifas`, y ningún otro servicio, sale por HTTPS (443) a `www.bcb.gob.bo`, solo a la portada, a las 08:00 y a las 12:00 de La Paz.
Se cambian con `TIPO_CAMBIO_BCB_URL` y `TIPO_CAMBIO_BCB_CRON`; las omisiones ya son esas.

Antes de abrir, tiene que haber una cotización vigente con su fuente. Si la descarga no anda, Tesorería la carga desde el backoffice. Se mira con la consulta «Tipo de cambio» del paso 3 de la guía.

Orden de la 102: esquema, `tarifas`, `cumplimiento`. El despliegue completo lo respeta; solo importa si se despliega a mano. La rama de E18 todavía suma un cambio: revisar esta sección cuando cierre.

## 22. Los expedientes por mora (condiciones 230 y 240, E16 y E6)

Van juntas, en una sola rama, en la primera tanda después de TEST. Orden: `aportes` y después `garantia`. Al revés no se puede declarar ningún expediente por atraso hasta que esté `aportes`. El despliegue completo no lo sufre; importa si se despliega a mano.

## 23. Un servicio con dos copias (condición 58, R4)

Con una copia por servicio, Kong va directo y un servicio recreado vuelve a contestar en menos de un segundo. **Antes de pasar un servicio a dos copias**, repetir `despliegue/kong/probar_caida.sh`: con balanceador, puede dar `503` cerca de un minuto después de recreado.

## 24. El arreglo del pago con saldo

Resuelto el 25/12: #1184 entró a `dev` (`95a738a15`), así que `dev` y `test` tienen el mismo arreglo. `piezas`, en la guía, lo sigue exigiendo de los dos lados.

## 25. Quien audita no opera (condición 259, E13)

Paso **obligatorio** del pase a producción, **antes de aplicar el esquema**, con el mismo usuario que lo aplica y con la salida guardada. Solo lee:

```bash
psql -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/personas_con_permisos_incompatibles.sql
```

- [ ] El archivo trae `S5`. Está en f510c6af5 (`claude/e13-roles-segregacion-20261225-h34`); si la salida no la muestra, es la versión vieja y no sirve.
- [ ] `S2` y `S5`, vacías. `S4` dice `t`.
- [ ] Si alguien sale en `S5`, se le revoca uno de los dos roles desde el backoffice, con motivo, y se repite. Si no se corrige, un despliegue posterior puede frenarse.
- [ ] La salida trae identificadores de personas: se guarda con los respaldos. En un documento público va enmascarada.

En TEST, quien audita también tiene que ser una persona distinta de las que operan.

## 26. No sembrar una base nueva de noche (condición 281, T1)

- [ ] La primera siembra de una base nueva se hace **antes de las 20:00 o después de las 00:00 de Bolivia**. Entre esas horas la fecha UTC ya es la del día siguiente: lo sembrado rige «desde mañana» y `cumplimiento` no arranca hasta la medianoche. T1 lo comprobó ejecutándolo.

El pase a TEST no cambia: esas filas ya existen. El límite se saca cuando esté la 281, comprobándolo antes con una siembra de noche.

## 27. Medidas sobre cuentas (condiciones 282 y 293; E12 y E17)

- [ ] Hasta que estén las dos, no se aplica ninguna medida nueva, no se acreditan avisos y no se decide en expedientes abiertos, ni en TEST ni en producción.
- [ ] **No correr el guion de 76de9aed4** en ningún ambiente: R5 no lo aprobó, y E12 lo rehace.
- [ ] `consultas/expedientes-de-medida-abiertos.sql` da `0` antes de abrir.
- [ ] Reemplaza al guion de 76de9aed4 el de E17 (83fb8073d), **que todavía espera los vistos de R4 y R5. Sin ellos, no correrlo.** Cuando los tenga, en este orden:
  1. Desplegar `identidad` nueva en todas las réplicas, sin ninguna anterior atendiendo.
  2. Correr `docs/operacion/plazos-de-medida-contar.sql`, que solo lee.
  3. Si lista casos `DECIDIDA_ANTES_DE_TIEMPO` o `FIRME_ANTES_DE_TIEMPO`, Cumplimiento los mira uno por uno antes de seguir. No se reabren solos.
  4. Correr `docs/operacion/plazos-de-medida-recalcular.sql`. Según E17, no acorta ningún plazo y deja rastro.
  5. Correrlo otra vez: tiene que decir `0` en los dos.
- [ ] **Todos los años, con fecha:** cargar los feriados nacionales del año siguiente al último cargado en `catalogo.dia_no_habil`. Los de 2028, antes de diciembre de 2027. Sin ellos, los plazos de defensa que cruzan el año no se calculan y fallan con aviso.

## 28. Expulsión o reemplazo por mora (CU-66, E11)

- [ ] Antes de estrenar cualquiera de los dos: la deuda de esa persona impide cerrar su billetera, y `grupos` informa esos dos estados sin límite de cantidad. Hoy no frena: nada escribe esos estados (R1).

## 29. El primer administrador de producción

- [ ] **Falta decidir cómo nace.** Es la condición 290 (E13; R5 y R4). La siembra de operadores no corre en producción, cada alta la hace un administrador y otra persona aprueba su cargo. En una base nueva no hay ninguno de los dos. No encontré el paso escrito en `PRODUCCION-BETA.md` ni en `ingreso-al-backoffice.md`.
- [ ] Tienen que nacer **dos**, cada uno con su ficha de personal, y por lo menos uno que no sea `SUPER_ADMIN`.
- [ ] `consultas/administradores-sin-ficha.sql` da `sin_ficha` 0 antes de abrir.

## 30. Catálogo de impuestos y comisiones calculadas (condición 303, E13; R7)

- [ ] Antes del pase, y otra vez antes de cerrar el primer día, correr `consultas/impuestos-vigentes.sql`. Solo lee. Se espera `1` en cada `vigentes`, `0` en `codigos distintos a la vez` y `0` en las dos `por revisar`. `sin comprobar` no es un error: se anota la cantidad.
- [ ] Si `codigos distintos a la vez` no da `0`, el despliegue se detiene solo. Contabilidad decide antes cuál rige, por escrito.
- [ ] Si alguna línea `vigentes` da más de `1` con valores iguales, se puede seguir **solo si el pase trae 4d2f017f0** (E13; R7 dio su conforme), que los cierra solo. Se anota el número de antes y Contabilidad mira las comisiones ya devengadas: el arreglo no las recalcula. Sin 4d2f017f0, frena.
- [ ] Después de instalar, cada `vigentes` da `1` exacto. Si no, no se sigue ni se cierra ningún día.
- [ ] Si `comisiones por revisar` no da `0`, Contabilidad decide si va un contra-asiento. Nadie lo corrige a mano.
- [ ] Si `cotizaciones en uso por revisar` no da `0`, después de instalar se espera a que venzan y dé `0`.
