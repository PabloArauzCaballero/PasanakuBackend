#!/usr/bin/env bash
# Mutantes del generador para H3.S2.M6 puntos 1 y 2: cada uno se aplica, se regenera y se corre el test completo.
cd "$1"; G=scripts/generar_gateway.py
mutar() { cp $G /tmp/g.bak; python3 -c "import sys; p='$G'; s=open(p).read(); a,b=sys.argv[1],sys.argv[2]; assert a in s, a; open(p,'w').write(s.replace(a,b,1))" "$2" "$3"
  python3 $G >/dev/null; r=$(python3 -I scripts/test_generar_gateway.py 2>&1 | tail -1); cp /tmp/g.bak $G; python3 $G >/dev/null
  case "$r" in OK) echo "SOBREVIVE $1: $r";; *) echo "MUERE     $1: $r";; esac; }
mutar "G1 sin request-transformer propio en las routes que cortan (vuelve el 500)" '        {"name": "request-transformer", "config": {}},
' ''
mutar "G2 sin la route de separadores codificados" '[_bloqueo_de_separadores(), _bloqueo_del_simulador()]' '[_bloqueo_del_simulador()]'
mutar "G3 separadores sin %5c" 'SEPARADORES_CODIFICADOS = ("%2f", "%5c", "\\", ";", "%3b")' 'SEPARADORES_CODIFICADOS = ("%2f", "\\", ";", "%3b")'
mutar "G4 separadores sin ;" 'SEPARADORES_CODIFICADOS = ("%2f", "%5c", "\\", ";", "%3b")' 'SEPARADORES_CODIFICADOS = ("%2f", "%5c", "\\", "%3b")'
mutar "G5 separadores por debajo del prefijo de grupos (prioridad 0)" 'PRIORIDAD_SEPARADORES = 410' 'PRIORIDAD_SEPARADORES = 0'
