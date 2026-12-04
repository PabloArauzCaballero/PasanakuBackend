set -e
python3 -I scripts/test_generar_gateway.py 2>&1 | tail -2
python3 scripts/generar_gateway.py --verificar
for config in kong.yml kong.test.yml kong.desplegado.yml; do
  docker run --rm -v "$PWD/despliegue/kong:/k:ro" -e KONG_DATABASE=off kong:3.9.1 kong config parse "/k/$config" 2>&1 | tail -1
done
despliegue/kong/construir_produccion.sh ci 2>&1 | grep -E 'OK:|FALLA'
