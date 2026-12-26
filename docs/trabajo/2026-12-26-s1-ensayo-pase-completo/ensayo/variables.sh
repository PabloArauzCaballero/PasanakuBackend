. $S/funciones.sh; umask 077
for v in TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=true COMPRA_EXIGIR_SEGUNDO_FACTOR=true CUENTA_DESTINO_EXIGIR_SEGUNDO_FACTOR=true CONSUMO_DE_SOCIOS_HABILITADO=true CONSUMO_DE_ASIENTOS_HABILITADO=true APORTAYA_RETENCION_VENCIMIENTO_CRON=- RETIRO_DESEMBOLSO_MODO=prueba CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04 SOCIOS_KYB_NIVEL_KYC_MINIMO=BASICO; do pone "${v%%=*}" "${v#*=}"; done
for v in PUBLICIDAD_ENTREGA_PEPPER ALARMAS_BD_CLAVE GRAFANA_ADMIN_PASSWORD SOCIOS_CUENTAS_PIMIENTA; do grep -q "^$v=" $ENVF || pone $v $(openssl rand -hex 32); done
echo "obligatorias del compose nuevo sin valor:"; for v in $(grep -oE '\$\{[A-Z_0-9]+:\?' $P/w-nuevo/docker-compose.coolify.yml | tr -d '${:?' | sort -u); do grep -qE "^$v=.+" $ENVF || echo "  $v"; done
