#!/usr/bin/env bash
# Carga en el Coolify simulado lo que pide «Qué cargar» (valores de mentira) y corre el reloj de Bolivia: la guia no deja cerrar
# despues de las 16:00. Solo cambia `date` cuando se pregunta la hora de La Paz.
F=$S/servidor; V=$F/variables.env
pon() { sed -i "/^$1=/d" $V; echo "$1=$2" >> $V; }
pon CRIBADO_LISTAS_SIMULADAS true
pon CRIBADO_DOBLE_DISPONIBLE true
# las cuentas de servicio, como las deja la etapa «cuentas»
for f in /opt/aportaya/secretos/*-cuenta-servicio-test.env; do while IFS='=' read -r k v; do case $k in *_SERVICIO_*) pon "$k" "$v" ;; esac; done < "$f"; done
# la imagen de MinIO del ensayo no trae wget, y su control de salud lo usa
docker exec -u 0 aportaya-minio sh -c 'printf "#!/bin/sh\nexec curl -sf -o /dev/null http://127.0.0.1:9000/minio/health/live\n" > /usr/bin/wget; chmod +x /usr/bin/wget'
sed -i '/^PUBLICIDAD_PUBLICOS_POR_COMPRAS=/d' $V
pon NOTIFICACIONES_CORREO_PROVEEDOR gmail_api; pon NOTIFICATION_EMAIL_PROVIDER gmail_api; pon CONTACTO_LLAVES "1:$(openssl rand -hex 32)"; pon CONTACTO_LLAVE_VIGENTE 1
for x in ID SECRET; do pon GMAIL_CLIENT_$x ensayo; done; pon GMAIL_REFRESH_TOKEN ensayo; pon GMAIL_FROM_EMAIL ensayo@ensayo.invalid
sed -i 's/^exit 0$/: PAGOS_DE_PRUEBA=true; exit 0/' /opt/aportaya/bin/construir-movil-web.sh
printf '#!/usr/bin/env bash\n[ "$TZ" = America/La_Paz ] && [ "$1" != -r ] && exec /usr/bin/date -d "-${HORAS_ATRAS:-14} hours" "$@"\nexec /usr/bin/date "$@"\n' > $F/bin/date; chmod +x $F/bin/date
docker restart -t 0 coolify >/dev/null # el archivo cambio de inodo
