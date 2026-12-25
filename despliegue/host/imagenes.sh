# shellcheck shell=bash
# Retencion de imagenes por commit (N2). Lo cargan reconstruir-si-cambio.sh y volver-a.sh desde
# /opt/aportaya/bin/ (NUNCA desde el clon: esos guiones corren como root).
#
# Cada despliegue deja `aportaya/<x>:sha-<12>` ademas de `:test`. Se conservan los ultimos
# APORTAYA_CONSERVAR despliegues y, siempre, lo que este corriendo.
#
# Ademas, un contenedor «ancla» (creado, nunca arrancado) por imagen: una limpieza tipo
# `docker image prune -a` no borra una imagen que algun contenedor usa. Las anclas llevan
# coolify.managed=false para que la limpieza por etiqueta de Coolify no las alcance; un
# `docker container prune` SIN filtro si las borraria.

IMG_RAIZ=${APORTAYA_RAIZ:-/opt/aportaya}
IMG_HISTORIAL=$IMG_RAIZ/desplegados
IMG_CONSERVAR=${APORTAYA_CONSERVAR:-3}

imagenes_aportaya() { docker image ls --format '{{.Repository}}' | grep '^aportaya/' | sort -u; }

id_de_imagen() { docker image inspect -f '{{.Id}}' "$1" 2>/dev/null; }

# Un ancla por imagen DISTINTA (no por despliegue): una imagen que no cambia no acumula contenedores.
anclar() { # repo:etiqueta
  local repo=${1%%:*} id nombre
  id=$(id_de_imagen "$1") || return 0
  nombre=aportaya-ancla-${repo#aportaya/}-${id:7:12}
  docker inspect "$nombre" >/dev/null 2>&1 && return 0
  docker create --name "$nombre" --label "aportaya.ancla=$id" --label coolify.managed=false "$1" >/dev/null 2>&1 || true
}

# Etiqueta lo que hoy esta en `:test` con el sha dado.
etiquetar_sha() {
  local sha=${1:0:12} repo
  for repo in $(imagenes_aportaya); do
    docker image inspect "$repo:test" >/dev/null 2>&1 || continue
    docker tag "$repo:test" "$repo:sha-$sha" && anclar "$repo:sha-$sha"
  done
}

# Etiqueta lo que esta CORRIENDO (su imagen puede haber perdido `:test` en una construccion a medias).
etiquetar_corriendo() {
  local sha=${1:0:12} c ref repo
  [ -n "$sha" ] || return 0
  for c in $(docker ps -q); do
    ref=$(docker inspect -f '{{.Config.Image}}' "$c")
    case $ref in aportaya/*) ;; *) continue ;; esac
    repo=${ref%%:*}
    docker image inspect "$repo:sha-$sha" >/dev/null 2>&1 && continue
    docker tag "$(docker inspect -f '{{.Image}}' "$c")" "$repo:sha-$sha" && anclar "$repo:sha-$sha"
  done
}

# Devuelve `:test` a las imagenes del sha dado. `esquema` no: el esquema solo avanza, y reaplicar
# uno viejo podria revertir funciones.
restaurar_test() {
  local sha=${1:0:12} repo
  [ -n "$sha" ] || return 0
  for repo in $(imagenes_aportaya); do
    [ "$repo" = aportaya/esquema ] && continue
    docker image inspect "$repo:sha-$sha" >/dev/null 2>&1 || continue
    docker tag "$repo:sha-$sha" "$repo:test"
  done
}

registrar_desplegado() { # sha completo
  local previos
  previos=$(grep -vx "$1" "$IMG_HISTORIAL" 2>/dev/null | tail -n 30)
  { [ -z "$previos" ] || echo "$previos"; echo "$1"; } >"$IMG_HISTORIAL"
}

# Quita las etiquetas sha- que ya no entran en los ultimos IMG_CONSERVAR despliegues. A una imagen
# en uso nunca se le quita su ultima etiqueta. `docker rmi` sin -f: Docker se niega a borrar lo usado.
retener() {
  local conservar usadas ref repo tag id ancla etiquetas
  conservar=$(tail -n "$IMG_CONSERVAR" "$IMG_HISTORIAL" 2>/dev/null | cut -c1-12)
  [ -n "$conservar" ] || return 0
  usadas=$(docker ps -aq --filter status=running --filter status=restarting --filter status=paused --filter status=exited |
    xargs -r docker inspect -f '{{.Image}}' | sort -u)
  for ref in $(docker image ls --format '{{.Repository}}:{{.Tag}}' | grep -E '^aportaya/[^:]+:sha-' || true); do
    repo=${ref%%:*} tag=${ref##*:sha-}
    grep -qx "$tag" <<<"$conservar" && continue
    id=$(id_de_imagen "$ref")
    etiquetas=$(docker image inspect -f '{{len .RepoTags}}' "$ref")
    if grep -qx "$id" <<<"$usadas" && [ "$etiquetas" -le 1 ]; then continue; fi
    # Si nadie mas etiqueta esta imagen, primero se suelta su ancla.
    if [ "$etiquetas" -le 1 ]; then
      ancla=aportaya-ancla-${repo#aportaya/}-${id:7:12}
      docker inspect "$ancla" >/dev/null 2>&1 && docker rm "$ancla" >/dev/null
    fi
    docker rmi "$ref" >/dev/null 2>&1 || true
  done
}
