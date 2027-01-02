# Código del celular por WhatsApp: cómo encenderlo

Decisión y riesgos: [ADR-100](<../Arquitectura/ADR-100 Código del celular por WhatsApp con OpenWA-OTP.md>).
Todo esto lo hace **el dueño**. Nadie más escribe estas contraseñas ni vincula el número.

> **Antes de empezar.** Usá un número **dedicado**, nunca el personal. La pasarela usa el protocolo de WhatsApp Web, que
> no es oficial: WhatsApp puede **bloquear ese número** sin aviso. Su propio autor recomienda la API oficial de Meta para
> producción.

## Antes de encender

Las dos cosas las hace el dueño, **antes** de poner `IDENTIDAD_WHATSAPP_HABILITADO=true`:

1. **Aceptar por escrito, o pedir que se endurezca, el agotamiento del alta.** Con los topes de hoy, unas 4 direcciones IP
   gastan los envíos del alta de una hora, unas 6 los de un día y unas 3 sus confirmaciones. Mientras dura, quien no tiene
   correo no puede registrarse. La alarma ALR-88 avisa, no lo impide.
2. **Revisar en Coolify las variables de identidad.** `IDENTIDAD_WHATSAPP_TOTAL_POR_DIA` no puede haber quedado en `200`
   (el valor anterior, por encima de los 150 de la pasarela): borrarla o dejarla en `140`. La prueba automática compara
   solo los valores del repositorio, no los de Coolify. `IDENTIDAD_WHATSAPP_TOTAL_POR_CUARTO` ya no existe: borrarla.

## 1. Poner la pasarela en el host

1. En GitHub → Actions → «Pasarela WhatsApp», abrí la última corrida **en verde** y bajá `whatsapp-imagen-<sha>`.
2. Copiala al host y cargala: `gunzip -c whatsapp-imagen.tar.gz | docker load`.
3. El compose principal ya desplegado con este cambio crea la red `aportaya-whatsapp`.
4. En Coolify, creá una aplicación **nueva** de tipo Docker Compose con `despliegue/coolify/whatsapp.yml`, **sin dominio**.
5. En sus variables cargá dos valores nuevos, generados por vos y guardados en tu gestor de contraseñas:
   - `IDENTIDAD_WHATSAPP_ADMIN_PASSWORD` (16 caracteres o más; por ejemplo `openssl rand -hex 24`);
   - `IDENTIDAD_WHATSAPP_JWT_SECRET` (32 o más; `openssl rand -hex 32`).

## 2. Entrar al panel por un túnel SSH

El panel no tiene puerto publicado. En el host, mirá la dirección interna del contenedor:

```bash
docker ps --filter name=whatsapp --format '{{.Names}}'
docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' <nombre>
```

En tu computadora: `ssh -L 3000:<esa-ip>:3000 <usuario>@<host>` y abrí <http://localhost:3000> en Chrome o Firefox.
La cookie del panel es `Secure`; no se probó que tu navegador la acepte sobre `localhost`. Si te devuelve al ingreso,
probá con otro navegador.

## 3. Vincular el número (código de 8 dígitos)

1. Entrá con la contraseña del panel.
2. En los emisores, agregá **uno solo**, con su número completo (`591…`). No agregues un segundo número.
3. El panel muestra un código de 8 caracteres. En el teléfono de ese número: WhatsApp → Dispositivos vinculados →
   Vincular un dispositivo → **Vincular con el número de teléfono**, y escribí el código.
4. En los ajustes, dejá apagada la variación de textos.

## 4. Crear la aplicación y su clave

En el panel, creá una aplicación llamada `AportaYa`:

| Campo | Valor |
|---|---|
| Largo del código | 6 |
| Vigencia | 600 segundos |
| Estilo del código | `compact` (los seis dígitos juntos) |
| Mensaje | `Tu código de {{app}} es {{otp}}. Vence en {{expiry}} minutos. No se lo pases a nadie.` |

Revisá en la vista previa que los marcadores se reemplacen. El panel muestra la **clave una sola vez**.

## 5. Encender en identidad

En las variables de la aplicación principal:

```
IDENTIDAD_WHATSAPP_URL=http://whatsapp:3000
IDENTIDAD_WHATSAPP_CLAVE=<la clave del paso 4>
IDENTIDAD_WHATSAPP_HABILITADO=true
```

Redesplegá. La app muestra «Celular (WhatsApp)» sin publicar una versión nueva. Probá con **tu** número.

Los topes se cambian con `IDENTIDAD_WHATSAPP_POR_RED_POR_HORA`, `_POR_RED_POR_DIA`, `_TOTAL_POR_HORA`,
`_TOTAL_POR_DIA`, `_VERIFICACIONES_POR_RED`, `_VERIFICACIONES_POR_NUMERO`, `_VERIFICACIONES_EN_TOTAL` y las tres
`_RESERVA_INGRESO_*` (valores en ADR-100). Los totales por hora y por día no pueden superar `BAILEYS_MAX_PER_HOUR` ni
`BAILEYS_DAILY_CAP` de `despliegue/coolify/whatsapp.yml`. Identidad no arranca si alguna parte pudiera gastar el total. Muchas personas detrás de la misma red del
proveedor comparten el tope por red.

## Apagar

`IDENTIDAD_WHATSAPP_HABILITADO=false` y redesplegar: el alta vuelve a ser solo por correo. Las cuentas ya creadas
siguen igual. Para desvincular el número: WhatsApp → Dispositivos vinculados → cerrar sesión, y borrar el volumen
`aportaya-whatsapp-sesion`.

## Si algo falla

| Se ve | Causa probable |
|---|---|
| La app dice que no puede usar WhatsApp | La pasarela está caída, sin número vinculado, o la clave no coincide |
| «Ese código ya no sirve» justo después de un reinicio | La pasarela guarda los códigos en memoria: pedir otro |
| `/health` responde pero no llegan mensajes | `whatsappReady: false`: hay que volver a vincular |

La pasarela consulta a GitHub al arrancar (versión del protocolo de WhatsApp Web) y el panel carga tipografías de Google
en tu navegador.
