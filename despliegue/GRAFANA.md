# Grafana en internet

**Está listo, no publicado.** Publicarlo lo decide el usuario. Mientras tanto se usa por túnel SSH.

## Qué queda protegido

- Se entra solo con usuario y clave. No hay acceso anónimo, registro libre ni tableros públicos.
- Prometheus no se ve desde internet. Loki y Tempo no corren en TEST.
- Grafana no comparte red con la base ni con los servicios. Solo puede consultar a Prometheus.
- Es un Grafana aparte del que se usa por túnel: cuenta, clave y datos propios.
- Un nginx delante corta lo que no hace falta afuera: métricas internas, documentación y recuperar la clave por correo.
- Después de 5 claves equivocadas, esa cuenta espera 5 minutos.

## Lo que hay que saber antes de decidir

- **No tiene segundo factor.** Esta edición de Grafana no lo trae: quien consiga la clave, entra.
- La página de ingreso deja ver qué versión de Grafana es. No se puede ocultar: hay que mantenerlo actualizado.
- Las métricas no tienen nombres ni importes de personas, pero muestran cuánto se usa la app y qué está fallando.
- Alguien que adivine el usuario puede bloquearle el ingreso a propósito, de a 5 minutos.

Recomendación: publicarlo solo si varias personas lo van a usar. Si es una, el túnel SSH es más seguro.

## Publicarlo

1. Esperar a que el stack principal se haya desplegado con este cambio: crea la red `aportaya-metricas`.

   ```bash
   docker network inspect aportaya-metricas --format '{{range .Containers}}{{.Name}} {{end}}'
   ```

   Tiene que salir: un nombre que empieza con `prometheus-`.
2. En Coolify: *New Resource* → *Docker Compose*, del mismo repositorio y rama. Nombre `aportaya-grafana`, archivo
   `despliegue/coolify/grafana.yml`.
3. Cargar estas variables en Coolify, y en ningún otro lado:

   | Variable | Valor |
   |---|---|
   | `GRAFANA_URL` | La dirección completa, con `https://` |
   | `GRAFANA_ADMIN_USER` | Un usuario que no sea `admin` |
   | `GRAFANA_ADMIN_PASSWORD` | Clave nueva, de 16 caracteres o más y **distinta de la del túnel** |
   | `GRAFANA_SECRET_KEY` | Otra clave de 16 caracteres o más. **No se cambia después** |

4. En el servicio `borde`, **no en `grafana`**, poner el dominio con `https://` y el puerto `8080`: `https://<dominio>:8080`. **No llenar el campo `fqdn` general.**
5. Desplegar y comprobar:

   ```bash
   U=https://<dominio>
   for r in / /api/datasources /metrics; do curl -s -o /dev/null -w "%{http_code} $r\n" $U$r; done
   ```

   Tiene que salir: `302`, `401` y `404`. Si `/metrics` no da `404`, el dominio quedó en el servicio equivocado: despublicarlo.
6. Entrar, y crear una cuenta por persona con rol *Viewer*. La de administración no se comparte.

`GRAFANA_ADMIN_PASSWORD` solo vale la primera vez. Para cambiarla después, se hace desde la pantalla.

**Tableros:** los trae #979. Cuando entre, este Grafana carga los mismos; hasta entonces está vacío.

## Despublicarlo

Detener la aplicación `aportaya-grafana` en Coolify. No afecta a nada más.

## Ensayarlo

`despliegue/ensayos/grafana/probar_grafana.sh`: lo levanta con HTTPS de prueba e intenta entrar sin permiso. Tarda 20 segundos.
