#!/usr/bin/env bash
# La bateria en seis servidores simulados a la vez, cada uno SIN RED y aislado: su Docker, sus procesos y su /opt.
# Uso: paralelo.sh <version vieja> <version del pase> <commit de la guia> <carpeta para las salidas> <carpeta de trabajo>
# En la carpeta de trabajo tienen que estar pg16.tar (docker save postgres:16), minio.tar (docker save d1-minio:local) y ruedas/ (pip download argon2-cffi cryptography).
set -u; Y=$(cd "$(dirname "$0")" && pwd)
if [ "${1:-}" != dentro ]; then
  mkdir -p "$4" "$5"; S=$(realpath "$4"); W=$(realpath "$5")
  for p in ${PARTES:-fallas cerrar desplegar segundo frenos revision caido borrado}; do
    unshare -nmp --fork --mount-proc bash "$Y/paralelo.sh" dentro "$p" "$1" "$2" "$3" "$S" "$W" > "$S/armado-$p.log" 2>&1 & done
  wait; tail -qn 1 "$S"/armado-*.log; exit
fi
p=$2; S=$6; W=$7; D=$W/$p; mkdir -p "$D"/{opt,docker}
mount --make-rprivate /; mount -t tmpfs t /run; mount -t tmpfs t /dev/shm; mount --bind "$D/opt" /opt; mount -t tmpfs -o size=60G /simulado /var/lib/docker; 
python3 -c "import fcntl,socket,struct; fcntl.ioctl(socket.socket(), 0x8914, struct.pack('16sH14x', b'lo', 1))" # enciende solo 127.0.0.1
export PIP_NO_INDEX=1 PIP_FIND_LINKS=$W/ruedas; unset HTTPS_PROXY HTTP_PROXY https_proxy http_proxy
[ "$(wc -l < /proc/net/route)" -le 1 ] || { echo "PARAR: hay red"; exit 1; }
dockerd --data-root "$D/docker" --iptables=false --ip6tables=false > "$S/dockerd-$p.log" 2>&1 &
for _ in $(seq 60); do docker info > /dev/null 2>&1 && break; sleep 1; done
docker load -q -i "$W/pg16.tar"; docker load -q -i "$W/minio.tar"; cd /
bash "$Y/armar.sh" "$3" "$4" "$5" 2>&1 | tail -3; [ -s /opt/aportaya/pase/huella ] || { echo "PARAR: no se pudo armar $p"; kill %1; wait; rm -rf "$D"; exit 1; }
( . /opt/aportaya/sim/entorno; bash pase/pase.sh cuentas; grep _ARCHIVOS_ secretos/almacen-test.env >> sim/coolify.env; bash pase/pase.sh preparar < /dev/null ) > "$S/preparar-$p.txt" 2>&1
case $p in caido | borrado) bash "$Y/$p.sh" "$S" ;; fallas | frenos | revision) bash "$Y/$p.sh" ;; *) bash "$Y/serie-de-cortes.sh" "$p" ;; esac > "$S/$p.txt" 2>&1
[ ! -e /opt/aportaya/sim/llamo-a-test ] || echo "MAL: se llamo a TEST"
bash "$Y/desarmar.sh" > /dev/null 2>&1; kill %1; wait; rm -rf "$D"; echo "FIN $p"
