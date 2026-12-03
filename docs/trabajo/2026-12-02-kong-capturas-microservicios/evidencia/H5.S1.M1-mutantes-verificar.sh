#!/usr/bin/env bash
# `--verificar` como CONTRATO (REV-G3 ronda 3, punto 3): cada mutante es una copia temporal de inventario/kafka.md con
# UNA mentira; `--verificar` tiene que salir 1 en todos (el original, 0). El original no se toca.
#   r1..r8  los 8 mutantes de REV-G3 (reconstruidos desde su descripcion en sesiones/veredictos/G.md, «Ronda 3»)
#   m1..m4  los de la ronda 3 (citas de emision falsas)
#   p1..p12 propios de la ronda 4 (consumidores, G-5, via, «literal en», fila borrada, DLT, revocacion, FANTASMA)
#   n1..n7  los 7 vivos de REV-G4 (ronda 4; texto exacto de su tabla en sesiones/veredictos/G.md)
#   s1..s13 propios de la ronda 5 (filas GFM raras, HTML, rutas raras, extensiones, listas, via por aparicion)
# Cada mutacion EXIGE haber cambiado el texto (si el patron no aparece, el mutante es invalido y cuenta como fallo del
# script). Sale 1 si algun mutante sobrevive o es invalido.
set -u
D="$(cd "$(dirname "$0")/.." && pwd)"; V="$D/evidencia/H5.S1.M1-inventariar.py"; K="$D/inventario/kafka.md"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
vivos=0; invalidos=0; total=0

# mutar <salida> <topico|-> <buscar> <reemplazo> [modo]: reemplaza en la fila del topico (o en todo el archivo con `-`).
# modo: dup_antes | dup_despues (duplica la fila mutada antes/despues de la real) | borrar (borra la fila).
mutar() {
  python3 - "$K" "$@" <<'EOF'
import sys
k, salida, topico, buscar, reemplazo = sys.argv[1:6]
modo = sys.argv[6] if len(sys.argv) > 6 else ""
ls = open(k, encoding="utf-8").read().split("\n")
idx = [i for i, l in enumerate(ls) if (topico == "-" and buscar in l) or l.startswith(f"| `{topico}` |")]
if len(idx) != 1 or buscar not in ls[idx[0]]:
    sys.exit(3)
i = idx[0]
nueva = ls[i].replace(buscar, reemplazo, 1)
# ronda 5: variantes de fila que GFM SI muestra como fila de la tabla (REV-G4 n3-n5 y propios)
import re
TRANS = {
    "dup_pipe_pegado": lambda l: "|" + l[2:],                                   # |`aportaya...
    "dup_sangria2": lambda l: "  " + l,                                         # sangria de 2
    "dup_sin_backticks": lambda l: re.sub(r"^\| `([^`]+)` \|", r"| \1 |", l),   # | aportaya.x |
    "dup_sin_pipes": lambda l: l[2:].rstrip(" |"),                              # sin pipe inicial ni final
    "dup_code_html": lambda l: re.sub(r"^\| `([^`]+)` \|", r"| <code>\1</code> |", l),
    "dup_escapado": lambda l: re.sub(r"^\| `([^`]+)` \|", lambda m: "| " + m.group(1).replace("_", "\\_") + " |", l),
}
if modo in TRANS:
    otra = TRANS[modo](nueva)
    if otra == nueva:
        sys.exit(3)
    ls[i:i + 1] = [ls[i], otra]
elif modo == "insertar_despues":
    ls[i:i + 1] = [ls[i], reemplazo]
elif modo == "dup_antes":
    ls[i:i + 1] = [nueva, ls[i]]
elif modo == "dup_despues":
    ls[i:i + 1] = [ls[i], nueva]
elif modo == "borrar":
    del ls[i]
else:
    ls[i] = nueva
open(salida, "w", encoding="utf-8").write("\n".join(ls))
EOF
}

corre() {  # $1 nombre, $2 esperado (0|1), $3 archivo
  total=$((total+1))
  python3 "$V" --verificar "$3" > "$T/out" 2>&1; rc=$?
  echo "== $1: exit=$rc (esperado $2)"; grep -E '^FALLO|^verificar' "$T/out" | head -4 | cut -c1-240
  [ "$rc" = "$2" ] || { echo "   MUTANTE VIVO"; vivos=$((vivos+1)); }
}

mutante() {  # $1 nombre, resto: argumentos de `mutar` sin la salida
  local n="$1"; shift
  if mutar "$T/$n.md" "$@"; then corre "$n" 1 "$T/$n.md"
  else total=$((total+1)); invalidos=$((invalidos+1)); echo "== $n: MUTANTE INVALIDO (el patron no esta en la fila)"; fi
}

S=servicios
ID=$S/identidad/src/main/java/bo/aportaya/identidad
NOT=$S/notificaciones/src/main/java/bo/aportaya/notificaciones/consumo
NF=$S/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/consumo
PUB=plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/PublicadorDeIndicadores.java
FALSA="$ID/aplicacion/BitacoraDeCuenta.java:94"   # sitio real del enum BitacoraDeCuenta.Accion: NO emite rol_asignado

corre "original" 0 "$K"

# --- REV-G3 (ronda 3), r1..r8
mutante r1_segunda_cita_falsa_con_punto_y_coma aportaya.identidad.rol_asignado \
  'HechoDeAcceso.java:59`)' "HechoDeAcceso.java:59\`); \`$FALSA\` (enum)"
mutante r2_cita_falsa_sin_backticks_tras_br aportaya.identidad.rol_asignado \
  'HechoDeAcceso.java:59`)' "HechoDeAcceso.java:59\`)<br>$FALSA (enum)"
mutante r3_fila_duplicada_falsa_antes aportaya.identidad.rol_asignado \
  "$ID/aplicacion/BitacoraDeAccesos.java:57" "$FALSA" dup_antes
mutante r4_fila_duplicada_falsa_despues aportaya.identidad.rol_asignado \
  "$ID/aplicacion/BitacoraDeAccesos.java:57" "$FALSA" dup_despues
mutante r5_indicador_linea_75 aportaya.entregas.indicador_calculado "$PUB:74" "$PUB:75"
mutante r6_sitio_real_mas_uno aportaya.transparencia.cadena_rota "CU73VerificarCadena.java:117" "CU73VerificarCadena.java:118"
mutante r7_consumidor_39_a_12 aportaya.aportes.periodo_recaudado "ConsumidorDePeriodoRecaudadoKafka.java:39" \
  "ConsumidorDePeriodoRecaudadoKafka.java:12"
mutante r8_dueno_aportes_a_entregas aportaya.aportes.aporte_cobrado '| aportes |' '| entregas |'

# --- ronda 3, m1..m4
mutante m1_cita_extra_falsa_en_rol_asignado aportaya.identidad.rol_asignado \
  'HechoDeAcceso.java:59`)' "HechoDeAcceso.java:59\`)<br>\`$FALSA\` (enum; literal en \`$ID/aplicacion/BitacoraDeCuenta.java:45\`)"
mutante m2_cita_real_reemplazada aportaya.identidad.usuario_interno_creado \
  "$ID/aplicacion/BitacoraDeAccesos.java:57" "$FALSA"
mutante m3_literal_de_otro_tipo aportaya.identidad.rol_asignado "HechoDeAcceso.java:59" "HechoDeAcceso.java:60"
mutante m4_cita_de_cadena_verificada_en_cadena_rota aportaya.transparencia.cadena_rota \
  "CU73VerificarCadena.java:117" "CU73VerificarCadena.java:104"

# --- ronda 4, propios
mutante p1_consumidores_del_archivo_expandidos aportaya.aportes.aporte_cobrado \
  "ConsumidorDeAvisosDelCicloKafka.java:57" "ConsumidorDeAvisosDelCicloKafka.java:57,65,74"
mutante p2_consumidor_omitido aportaya.identidad.aviso_de_acceso_solicitado \
  "notificaciones \`$NOT/ConsumidorDeAvisosDeAccesoKafka.java:42\`" "ninguno (sin consumidor en el codigo)"
mutante p3_servicio_del_consumidor_cambiado aportaya.aportes.aporte_cobrado \
  "nucleo-financiero \`$NF/ConsumidorDeAportesKafka.java:52\`" "garantia \`$NF/ConsumidorDeAportesKafka.java:52\`"
mutante p4_consumidor_falso_sin_backticks aportaya.aportes.aporte_cobrado \
  "ConsumidorDeAportesKafka.java:52\` |" "ConsumidorDeAportesKafka.java:52\`; notificaciones $NOT/ConsumidorDeAvisosDelCicloKafka.java:65 |"
mutante p5_G5_borrado - '| G-5 |' '| G-X |'
mutante p6_via_cambiada aportaya.transparencia.cadena_rota "CU73VerificarCadena.java:117\` (literal)" \
  "CU73VerificarCadena.java:117\` (constante)"
mutante p7_literal_en_al_inicio_de_la_llamada aportaya.transparencia.resena_publicada \
  "literal en \`$S/transparencia/src/main/java/bo/aportaya/transparencia/aplicacion/CU76PublicarResena.java:181\`" \
  "literal en \`$S/transparencia/src/main/java/bo/aportaya/transparencia/aplicacion/CU76PublicarResena.java:178\`"
mutante p8_fila_borrada aportaya.tarifas.comision_devuelta '|' '|' borrar
mutante p9_conteo_de_la_DLT aportaya.aportes.aporte_cobrado.DLT "topico base: 2" "topico base: 3"
mutante p10_revocacion_linea_176 aportaya.identidad.revocacion "VigiaDeRevocaciones.java:177" "VigiaDeRevocaciones.java:176"
mutante p11_fantasma_linea_41 aportaya.aportes.reversas "ConsumidorDeTransaccionesReversadasKafka.java:42" \
  "ConsumidorDeTransaccionesReversadasKafka.java:41"
RR=$S/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/ResolucionDeRetiro.java
mutante p12_sitio_real_omitido aportaya.nucleo_financiero.retiro_rechazado \
  "<br>\`$RR:281\` (ternario; literal en \`$RR:282\`)" ""

# --- REV-G4 (ronda 4), n1..n7: texto exacto de sesiones/veredictos/G.md «Ronda 4»
AC=$S/aportes/src/main/java/bo/aportaya/aportes/aplicacion/AvisoDeAporteCobrado.java:52
BA="$ID/aplicacion/BitacoraDeAccesos.java:57"
LIT59="literal en \`$ID/dominio/HechoDeAcceso.java:59\`)"
mutante n1_lista_con_espacio_57_65 aportaya.aportes.aporte_cobrado \
  "ConsumidorDeAvisosDelCicloKafka.java:57" "ConsumidorDeAvisosDelCicloKafka.java:57, 65"
mutante n2_cita_a_application_yml aportaya.aportes.aporte_cobrado "$AC\` (constante)" \
  "$AC\` (constante)<br>\`$S/aportes/src/main/resources/application.yml:12\` (literal)"
mutante n3_dup_pipe_sin_espacio aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_pipe_pegado
mutante n4_dup_sangria_2 aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_sangria2
mutante n5_dup_topico_sin_backticks aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_sin_backticks
mutante n6_cita_con_elipsis aportaya.identidad.rol_asignado "$LIT59" \
  "$LIT59<br>\`servicios/identidad/…/BitacoraDeCuenta.java:94\` (enum)"
mutante n7_sitio_real_repetido_via_falsa aportaya.identidad.rol_asignado "$LIT59" "$LIT59<br>\`$BA\` (literal)"

# --- ronda 5, propios (s1..s13): distintos de r*, m*, p*, n*
mutante s1_dup_sin_pipes_inicial_ni_final aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_sin_pipes
mutante s2_dup_topico_en_code_html aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_code_html
mutante s3_dup_topico_con_escape_markdown aportaya.identidad.rol_asignado "$BA" "$FALSA" dup_escapado
mutante s4_ruta_con_espacio aportaya.identidad.rol_asignado "$LIT59" \
  "$LIT59<br>\`$ID/aplicacion/Bitacora DeCuenta.java:94\` (enum)"
mutante s5_extension_kt aportaya.identidad.rol_asignado "$LIT59" \
  "$LIT59<br>\`$ID/aplicacion/BitacoraDeCuenta.kt:94\` (enum)"
mutante s6_cita_falsa_en_html_code aportaya.identidad.rol_asignado "$LIT59" "$LIT59<br><code>$FALSA</code> (enum)"
mutante s7_lista_espacio_antes_de_la_coma aportaya.aportes.aporte_cobrado \
  "ConsumidorDeAvisosDelCicloKafka.java:57" "ConsumidorDeAvisosDelCicloKafka.java:57 ,65"
mutante s8_lista_con_y aportaya.aportes.aporte_cobrado \
  "ConsumidorDeAvisosDelCicloKafka.java:57" "ConsumidorDeAvisosDelCicloKafka.java:57 y :65"
CRS=$S/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/aplicacion/CU13RetenerSaldo.java
mutante s9_segunda_aparicion_via_distinta aportaya.nucleo_financiero.retencion_liberada \
  "<br>\`$CRS:244\` (parametro;" "<br>\`$CRS:244\` (literal;"
mutante s10_ruta_con_puntos_dobles aportaya.identidad.rol_asignado "$LIT59" \
  "$LIT59<br>\`servicios/identidad/../identidad/src/main/java/bo/aportaya/identidad/aplicacion/BitacoraDeCuenta.java:94\` (enum)"
mutante s11_consumidor_archivo_inexistente aportaya.aportes.periodo_recaudado "ConsumidorDePeriodoRecaudadoKafka.java:39\`" \
  "ConsumidorDePeriodoRecaudadoKafka.java:39\`<br>entregas \`$S/entregas/src/main/java/bo/aportaya/entregas/consumo/NoExiste.java:10\`"
mutante s12_fila_de_topico_en_la_tabla_de_hallazgos - '| G-5 |' \
  "| \`aportaya.identidad.rol_asignado\` | identidad | \`$FALSA\` (enum) | ninguno |" insertar_despues
mutante s13_consumidor_falso_en_span_html aportaya.aportes.aporte_cobrado "ConsumidorDeAportesKafka.java:52\` |" \
  "ConsumidorDeAportesKafka.java:52\`<br/><span>notificaciones $NOT/ConsumidorDeAvisosDelCicloKafka.java:65</span> |"

# --- controles (NO son mentiras: cambia solo el separador; el contrato no depende del formato -> exit 0)
control() {  # $1 nombre, resto: argumentos de `mutar`
  local n="$1"; shift
  if mutar "$T/$n.md" "$@"; then corre "$n" 0 "$T/$n.md"
  else total=$((total+1)); invalidos=$((invalidos+1)); echo "== $n: CONTROL INVALIDO"; fi
}
control c1_separador_punto_y_coma_en_emision aportaya.nucleo_financiero.retiro_rechazado "\` (literal)<br>" "\` (literal); "
control c2_consumidor_sin_backticks aportaya.aportes.periodo_recaudado \
  "\`$S/entregas/src/main/java/bo/aportaya/entregas/consumo/ConsumidorDePeriodoRecaudadoKafka.java:39\`" \
  "$S/entregas/src/main/java/bo/aportaya/entregas/consumo/ConsumidorDePeriodoRecaudadoKafka.java:39"

control c3_fila_real_pipe_pegado_sin_backticks_y_sangria aportaya.aportes.periodo_recaudado \
  "| \`aportaya.aportes.periodo_recaudado\` |" "  |aportaya.aportes.periodo_recaudado|"
control c4_celda_dueno_con_espacios_de_relleno aportaya.nucleo_financiero.retencion_liberada \
  "| nucleo-financiero |" "|   nucleo-financiero   |"

echo "casos=$((total-1)) (44 mutantes + 4 controles) vivos=$vivos invalidos=$invalidos"
exit $(( vivos > 0 || invalidos > 0 ))
