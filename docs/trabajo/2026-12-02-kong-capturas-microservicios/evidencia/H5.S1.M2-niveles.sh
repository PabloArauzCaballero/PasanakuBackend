R=http://localhost:8081; H='Content-Type: application/vnd.schemaregistry.v1+json'
REAL=aportaya.cumplimiento.caso_lft_abierto-value; P=prueba-g.cumplimiento.caso_lft_abierto-value
c(){ echo "\$ curl -s -X $1 $R$2 ${3:+-d @$3}"; if [ -n "$3" ]; then curl -s -w '  -> HTTP %{http_code}\n' -X $1 -H "$H" "$R$2" -d @$3; else curl -s -w '  -> HTTP %{http_code}\n' -X $1 -H "$H" "$R$2"; fi; }
echo "## Subject de prueba (copia del real; se borra al final)"
c PUT /config/$P /tmp/bw.json
c POST /subjects/$P/versions /tmp/n0.json
echo; echo "## NIVEL CORRECTO — mismo esquema real otra vez: compatible y mismo id (idempotente)"
c POST /compatibility/subjects/$REAL/versions/latest?verbose=true /tmp/n0.json
c POST /subjects/$P/versions /tmp/n0.json
echo; echo "## NIVEL LIMITE — campo OPCIONAL nuevo (nota:string, fuera de required): compatible BACKWARD -> version 2"
c POST /compatibility/subjects/$REAL/versions/latest?verbose=true /tmp/n1.json
c POST /subjects/$P/versions /tmp/n1.json
c GET /subjects/$P/versions
echo; echo "## NIVEL INVALIDO a — campo OBLIGATORIO quitado (origen): 409"
c POST /compatibility/subjects/$REAL/versions/latest?verbose=true /tmp/n2a.json
c POST /subjects/$REAL/versions /tmp/n2a.json
echo; echo "## NIVEL INVALIDO b — tipo cambiado (usuarioId string -> integer): 409"
c POST /compatibility/subjects/$REAL/versions/latest?verbose=true /tmp/n2b.json
c POST /subjects/$REAL/versions /tmp/n2b.json
echo; echo "## El subject real quedo intacto"
c GET /subjects/$REAL/versions
echo; echo "## Limpieza del subject de prueba (soft + hard delete)"
c DELETE /subjects/$P
c DELETE "/subjects/$P?permanent=true"
