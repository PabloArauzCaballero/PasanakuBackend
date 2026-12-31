# uso: medir.sh <nombre> <config.yml> <GOMEMLIMIT> <servicios> <segundos>
cd /private/tmp/claude-501/s/602852558980/scratchpad/rec
docker rm -f rec-col >/dev/null 2>&1
docker run -d --name rec-col --memory 256m --memory-swap 256m --cpus 0.25 --read-only -e GOMEMLIMIT=$3 -p 14318:4318 -p 18889:8889 -v "$2":/etc/otelcol/config.yml:ro otel/opentelemetry-collector-contrib:0.115.1 --config=/etc/otelcol/config.yml >/dev/null
sleep 5
( while docker inspect rec-col >/dev/null 2>&1; do docker stats --no-stream --format '{{.MemUsage}}' rec-col; sleep 5; done ) > mem-$1.txt 2>/dev/null & M=$!
R=$(python3 -I carga.py $4 $5)
echo "$1 servicios=$4 $R rechazos_log=$(docker logs rec-col 2>&1 | grep -c 'high memory') estado=$(docker inspect -f '{{.State.Status}}/oom={{.State.OOMKilled}}/reinicios={{.RestartCount}}' rec-col) mem_max=$(grep -oE '^[0-9.]+MiB' mem-$1.txt | sed 's/MiB//' | sort -n | tail -1)MiB" 
docker rm -f rec-col >/dev/null; kill $M 2>/dev/null
