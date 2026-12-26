. $S/funciones.sh
h "1-B token, las once"; cta --comprobar coolify < $P/coolify.b64 2>&1 | grep -cE "\] [a-z-]+: token"
h "1-D apagados"; apagados
h "3 consultas previas, una por una en la version vieja"; for q in $(ls $D1/consultas | sed 's/.sql//'); do o=$(d1c $q -tA 2>&1); echo "$q: $(grep -m1 ERROR <<<"$o" || echo bien, $(grep -c . <<<"$o") lineas)"; done | cut -c1-170
h "303 antes, con repetidos"; impuestos antes; h "303 antes, si el pase no trajera el arreglo"; impuestos despues | tail -1
h "dias cerrados"; d1c dias-cerrados -tA -F'|' | tail -1
h eventos; sin_publicar > $R/ev1.txt; sleep 45; sin_publicar > $R/ev2.txt; bajando $R/ev1.txt $R/ev2.txt
h "guardadas"; W=$P/host; mkdir -p $W/repo; ln -sfn $P/w-viejo/servicios $W/repo/servicios; V=$(git -C $P/w-viejo rev-parse HEAD); echo $V > $W/ultimo-construido; echo $V > $W/desplegados; for i in kong $(ls $P/w-viejo/servicios); do docker tag aportaya/$i:viejo aportaya/$i:sha-${V:0:12}; done
eval "$(sed -n '/^guardadas() {/,/^}/p' $G | sed 's/\^\$s-/aportaya-d3-$s-/')"; (cd $W; guardadas; docker rmi aportaya/grupos:sha-${V:0:12} >/dev/null; echo "sin la de grupos:"; guardadas; docker tag aportaya/grupos:viejo aportaya/grupos:sha-${V:0:12}; guardadas)
h "5-B canales, antes"; canales w-nuevo | tail -1; t=$(date +%s); KAFKA_TOPICOS_PARALELO=1 bash $P/w-nuevo/despliegue/host/crear-topicos.sh $K 2>&1 | tail -1; h "canales de a uno: $(( $(date +%s)-t ))s"; canales w-nuevo | tail -1; h fin-antes
