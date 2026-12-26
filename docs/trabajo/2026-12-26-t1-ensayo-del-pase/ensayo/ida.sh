. $S/funciones.sh; mkdir -p $P/salida
stk w-viejo w-viejo infra 2>&1 | tail -2; docker update --memory 1536m --memory-swap 1536m $K >/dev/null; sql -qc "ALTER DATABASE pasanaku SET timezone='America/La_Paz'"
stk w-viejo w-viejo viejo 2>&1 | tail -12
h cuentas; cta 2>&1 | grep creadas; cargar_ctas; grep -E '_SERVICIO_(TELEFONO|CLAVE|TOTP_SEMILLA)=' $ENVF | while IFS='=' read -r k v; do echo "$k=$(printf %s "$v" | base64 -w0)"; done > $P/coolify.b64
h "canales de a uno"; t=$(date +%s); canales w-nuevo | tail -1; KAFKA_TOPICOS_PARALELO=1 bash $P/w-nuevo/despliegue/host/crear-topicos.sh $K 2>&1 | tail -1; h "canales de a uno: $(( $(date +%s)-t ))s"; canales w-nuevo | tail -1
