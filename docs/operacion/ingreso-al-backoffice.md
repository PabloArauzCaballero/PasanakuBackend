# Entrar al backoffice: variables, siembra y primer ingreso

Qué es: los pasos, en orden, para que en un entorno de prueba entre una persona por rol interno con su autenticador.
Origen: ADR-092, CU-194 a CU-197. El repositorio es público: acá van nombres de variables y ejemplos con dominios
reservados. Los valores reales se cargan en Coolify, nunca en el repositorio ni en un chat.

## 1. Cargar las variables

En Coolify → aplicación `aportaya-api` → *Environment Variables*. Cargar **todas antes** de redesplegar.

| Orden | Variable | Qué poner | Si falta o está mal |
| :-: | --- | --- | --- |
| 1 | `URL_BACKOFFICE` | La dirección pública del backoffice, con `https://` y sin ruta | Identidad no arranca |
| 2 | `INVITACIONES_CLAVE` 🔒 | 32 caracteres al azar o más. **Si ya tiene valor, no cambiarla**: anula enlaces y códigos de respaldo | Las invitaciones fallan |
| 3 | `MFA_LLAVES` 🔒 y `MFA_LLAVE_VIGENTE` | `1:<llave de 32+ caracteres>` y `1`. **Si ya tienen valor, no cambiarlas** | Identidad no arranca |
| 4 | `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET` 🔒, `GMAIL_REFRESH_TOKEN` 🔒, `GMAIL_FROM_EMAIL` | El cliente OAuth con permiso `gmail.send` y la cuenta que envía | No sale ningún correo |
| 5 | `NOTIFICATION_EMAIL_PROVIDER` | `gmail_api` (códigos e invitaciones, los manda identidad) | Con `local` la siembra se ignora |
| 6 | `NOTIFICACIONES_CORREO_PROVEEDOR` | `gmail_api` (avisos de seguridad al dueño de la cuenta) | Los avisos no salen por correo |
| 6b | `CONTACTO_LLAVES` 🔒 y `CONTACTO_LLAVE_VIGENTE` | `1:<llave de 32+ caracteres>` y `1`. Las usan identidad y notificaciones | Los avisos no salen por correo; identidad lo dice al arrancar |
| 6c | `NOTIFICACIONES_CORREO_TOPE_DIARIO` y `NOTIFICACIONES_CORREO_RESERVADO` | `180` y `80` para una casilla `@gmail.com`, que admite 500 por día entre todo. En Google Workspace pago Google admite 2.000 | Usa 180 y 80. Si la suma con la fila 6d pasa lo que admite la casilla, Google la corta hasta 24 horas |
| 6d | `IDENTIDAD_CORREO_DINERO`, `IDENTIDAD_CORREO_ALTA`, `IDENTIDAD_CORREO_INTERNO`, `IDENTIDAD_CORREO_INGRESO`, `IDENTIDAD_CORREO_RECUPERACION`, `IDENTIDAD_CORREO_SOCIO` | `200`, `35`, `30`, `20`, `15` y `10`: los correos que manda identidad en 24 horas. `DINERO` son los códigos que confirman pagos y retiros; `INTERNO`, lo reservado para el personal; `SOCIO`, las invitaciones de negocios | Usa esos valores. Las pruebas de correo del pase también gastan de la misma casilla. Quien activa su autenticador no gasta correo |
| 6e | `NOTIFICACIONES_CORREO_ALARMAS` e `IDENTIDAD_CORREOS_DE_ALARMAS` | `40` y `40`: los correos de alarmas críticas a los superusuarios en un día, dentro del tope de 6c. Cada aviso gasta uno por superusuario | Usan 40 |
| 7 | `IDENTIDAD_FACTOR_CORREO_OPERADOR` | `false` | Con `true` el operador entra con el código del correo y no se le pide activar el autenticador |
| 8 | `IDENTIDAD_SIEMBRA_OPERADORES` | La lista del paso 2 | Vacía: no se siembra a nadie |

🔒 es secreta. Para generar una llave: `openssl rand -hex 32`.

## 2. Escribir la lista

Una sola casilla para todos los roles. Cada rol recibe su propio alias, y todos los correos llegan a la misma casilla:

```text
*=persona@correo.example
```

Eso invita a `persona+super_admin@correo.example`, `persona+tesoreria@correo.example` y así con cada uno de los 14 roles raíz
(`docs/trabajo/2026-12-25-e13-roles-segregacion/INVENTARIO-Y-MATRIZ.md` §3). Las especialidades solo se siembran si se
nombran en la lista. Los roles duplicados no se siembran: una línea que los nombre hace rechazar la lista entera. Con Gmail
el `+` funciona sin configurar nada.

Para que un rol vaya a otra persona, se agrega después de una coma:

```text
*=persona@correo.example,TESORERIA=otra@correo.example
```

Si se prefiere un archivo, `IDENTIDAD_SIEMBRA_ARCHIVO` lleva su ruta dentro del contenedor, con una entrada por línea.

## 3. Aplicar la política de token y redesplegar

1. Aplicar las políticas de token, **antes** de redesplegar, con `despliegue/ensayos/politica_invitacion_test.sh` (cómo
   correrlo: `despliegue/TEST.md`). Agrega la política `ENROLAMIENTO_FACTOR`; sin ella no se puede activar el primer
   autenticador desde el ingreso. No cambia ninguna tabla y se puede repetir.
2. Crear los temas de Kafka con `despliegue/host/crear-topicos.sh`: hay uno nuevo para los correos confirmados.
3. Redesplegar. Identidad siembra sola unos segundos después de quedar lista.
4. Buscar en el registro de identidad la línea `siembra de operadores:`. `INVITADO=n` es la cantidad de personas
   nuevas cuya invitación aceptó Gmail; `CORREO_NO_SALIO=n`, las que Gmail rechazó. El registro nunca muestra correos.

Volver a desplegar no duplica personas ni repite correos: solo reintenta lo que nunca salió.

## 4. Entrar por primera vez

Conviene empezar por el rol `SUPER_ADMIN`.

1. Abrir el correo de invitación que llegó al alias `+super_admin`. Vence a las 72 horas y sirve una vez.
2. Definir la contraseña.
3. Escanear el QR con Google Authenticator, o escribir la clave que aparece debajo.
4. Escribir los seis dígitos que muestra la aplicación.
5. **Guardar los diez códigos de respaldo.** Se muestran una sola vez.
6. Ingresar con el correo **completo, con el `+super_admin`**, la contraseña y el código de la aplicación. `SUPER_ADMIN`
   necesita además el código que llega a su correo.

## 5. Si algo no sale

| Qué se ve | Qué hacer |
| --- | --- |
| No llegó la invitación | Revisar correo no deseado. En *Sistemas → Usuarios internos → (la persona)* se ve si salió; ahí está «Mandar otra invitación» |
| `siembra de operadores IGNORADA` | El correo está en `local`, o el perfil no es de prueba |
| `Lista de siembra, linea N` | Corregir esa entrada y redesplegar. No se creó a nadie |
| `siembra de operadores interrumpida` | Reiniciar identidad: sigue donde quedó |
| `CORREO_NO_SALIO=n` | Gmail rechazó el envío: credencial vencida o tope diario. Corregir y reiniciar identidad **pasados cinco minutos**: reintenta solo esas |
| La cuenta ya tenía contraseña y nunca activó un autenticador | Ingresar con correo y contraseña: llega un código al correo y de ahí se activa |
| Perdió el teléfono | «Usar un código de respaldo» en el ingreso. Después, pedir el cambio en «No puedo entrar»: lo aprueba otra persona y tarda 24 horas. Mientras tanto se entra con los códigos |
| El ingreso dice que requiere un correo verificado | Es un `SUPER_ADMIN` que nunca lo confirmó. Ver más abajo «Si ningún SUPER_ADMIN confirmó su correo» |
| No llegan los avisos de seguridad | Falta `CONTACTO_LLAVES` o el tema de Kafka. Al corregirlo se registran también los correos confirmados antes; los avisos ya descartados no se reenvían |
| Perdió el teléfono y los códigos | «No puedo entrar». Lo aprueba otra persona y el enlace sale a las 24 horas |

### Si la única persona que puede aprobar perdió su teléfono

Nadie aprueba su propio pedido: lo impiden el servicio y la base. Entonces:

- **Todavía tiene códigos de respaldo.** Puede entrar, una vez por código. No puede confirmar operaciones sensibles, y dar el
  permiso de aprobar a otra persona es una de ellas.
- **No le quedan códigos.** Queda afuera.

En los dos casos la única salida es sumar a otra persona que apruebe. En un entorno de prueba se agrega en
`IDENTIDAD_SIEMBRA_OPERADORES` un rol con `SEGURIDAD_ACCESO_RESTABLECER` y un correo nuevo, y se redespliega. **En producción no
hay salida desde el sistema**, y no se toca la base a mano.

Por eso, antes de operar, tiene que haber **por lo menos dos personas activas** con `SEGURIDAD_ACCESO_RESTABLECER`, cada una con
su teléfono y sus códigos guardados. Lo tienen `SUPER_ADMIN`, `ADMIN_PLATAFORMA` y `RESPONSABLE_SEGURIDAD`.

### Si ningún SUPER_ADMIN confirmó su correo y además Gmail no manda nada

`SUPER_ADMIN` entra con tres cosas: contraseña, código al correo y autenticador. Sin correo que salga no entra, y **no hay forma
de saltear ninguna de las tres**. No se escribe en la base ni se cambia `IDENTIDAD_FACTOR_CORREO_OPERADOR`: no lo resuelve y baja la
seguridad de los demás. Se recupera el correo, y con él el ingreso.

**Mientras tanto, la operación sigue.** Cualquier otro cargo con su autenticador activo entra con contraseña y autenticador, sin
correo. Si el backoffice le pide confirmar el suyo, pide el código y después elige «Seguir y confirmarlo la próxima vez».

1. **Que vuelva a salir correo.** En Coolify → `aportaya-api`, corregir la credencial de Gmail. Si esa casilla está cortada o perdida,
   cargar **otra**: las cuatro variables `GMAIL_*` de la fila 4 del paso 1, las cuatro de la misma casilla. Solo cambia quién envía; a
   quién le llega no cambia. `NOTIFICATION_EMAIL_PROVIDER` queda en `gmail_api`: con `local` no sale nada.
2. **Redesplegar** para que identidad y notificaciones tomen las variables.
3. **Comprobar que sale:** alguien pide «Enviarme otro código» o una invitación, y le llega. Si no llega, volver al 1.
4. **Que entre un SUPER_ADMIN.** Según su cuenta:

| Cuenta | Qué hacer | Cuánto tarda |
| --- | --- | --- |
| Tiene contraseña y nunca activó el autenticador | Ingresar: llega un código a su correo y activa el autenticador. Eso también confirma el correo | Minutos |
| Tiene autenticador y nunca confirmó el correo (el ingreso dice que requiere un correo verificado) | «No puedo entrar» → recuperar la contraseña. Lo aprueba otra persona con `SEGURIDAD_ACCESO_RESTABLECER`. Usar el enlace confirma el correo; conserva su autenticador | 24 horas desde que se aprueba |
| No hay otra persona que apruebe, o no se puede esperar. **Solo en TEST** | Agregar a `IDENTIDAD_SIEMBRA_OPERADORES` la entrada `SUPER_ADMIN=<un correo que no tenga cuenta>` y redesplegar. Le llega una invitación: define su contraseña y su autenticador (paso 4) y entra con las tres cosas | Minutos |

5. **Al terminar,** sacar esa entrada de la lista y redesplegar. Con la persona nueva adentro, aprobar el «No puedo entrar» de la cuenta
   vieja y dar de baja la que sobre desde *Usuarios internos*.

Si la siembra corrió con el correo caído, el registro dice `CORREO_NO_SALIO=1`. Una vez que el correo vuelve, y **pasados cinco
minutos** de ese intento, reiniciar identidad: reintenta esa invitación.

**En producción la siembra no corre.** Ahí la única salida es el correo más otra persona que apruebe: por eso tiene que haber por lo
menos dos, y conviene que una no sea `SUPER_ADMIN`, porque entra aunque el correo esté caído.

Probado con PostgreSQL real y un correo simulado en `RescateSinCorreoRepositorioTest`. No se probó con Gmail real ni en TEST.

## 6. Apagar la siembra

Vaciar `IDENTIDAD_SIEMBRA_OPERADORES` y redesplegar. Las cuentas creadas quedan; se dan de baja desde *Usuarios internos*.
En producción la siembra no corre aunque la variable esté cargada: cada alta la hace una persona con su segundo factor.
