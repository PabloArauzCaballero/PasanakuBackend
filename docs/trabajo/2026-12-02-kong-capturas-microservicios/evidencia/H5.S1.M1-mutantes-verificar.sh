#!/usr/bin/env bash
# Ronda 3 (REV-G2 punto 3): `--verificar` tiene que FALLAR si ALGUNA cita de emision de una fila no emite ese tipo.
# Mutantes sobre una copia temporal de inventario/kafka.md (el original no se toca). Sale 1 si algun mutante sobrevive.
set -u
D="$(cd "$(dirname "$0")/.." && pwd)"; V="$D/evidencia/H5.S1.M1-inventariar.py"; K="$D/inventario/kafka.md"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
B=servicios/identidad/src/main/java/bo/aportaya/identidad
vivos=0
corre() {  # $1 nombre, $2 esperado (0|1), $3 archivo
  python3 "$V" --verificar "$3" > "$T/out" 2>&1; rc=$?
  echo "== $1: exit=$rc (esperado $2)"; grep -E '^FALLO|^verificar' "$T/out" | cut -c1-260
  [ "$rc" = "$2" ] || { echo "   MUTANTE VIVO"; vivos=$((vivos+1)); }
}
corre "original" 0 "$K"
# m1 (kill-test pedido por REV-G2): agregar a rol_asignado la cita BitacoraDeCuenta.java:94 junto a la real
sed "/^| \`aportaya.identidad.rol_asignado\` |/ s#) | #)<br>\`$B/aplicacion/BitacoraDeCuenta.java:94\` (enum; literal en \`$B/aplicacion/BitacoraDeCuenta.java:45\`) | #" "$K" > "$T/m1.md"
corre "m1 cita extra falsa en rol_asignado" 1 "$T/m1.md"
# m2: reemplazar la cita real por la falsa (sin ninguna real)
sed "/^| \`aportaya.identidad.usuario_interno_creado\` |/ s#$B/aplicacion/BitacoraDeAccesos.java:57#$B/aplicacion/BitacoraDeCuenta.java:94#" "$K" > "$T/m2.md"
corre "m2 cita real reemplazada en usuario_interno_creado" 1 "$T/m2.md"
# m3: sitio real, pero «literal en» de otro tipo (HechoDeAcceso.java:60 = rol_revocado)
sed "/^| \`aportaya.identidad.rol_asignado\` |/ s#HechoDeAcceso.java:59#HechoDeAcceso.java:60#" "$K" > "$T/m3.md"
corre "m3 literal de otro tipo en rol_asignado" 1 "$T/m3.md"
# m4: cita falsa en otro servicio (sitio que emite otro tipo)
sed "/^| \`aportaya.transparencia.cadena_rota\` |/ s#CU73VerificarCadena.java:117#CU73VerificarCadena.java:104#" "$K" > "$T/m4.md"
corre "m4 cita de cadena_verificada en cadena_rota" 1 "$T/m4.md"
echo "mutantes vivos=$vivos"
exit $((vivos > 0))
