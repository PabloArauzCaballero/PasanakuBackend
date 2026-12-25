#!/usr/bin/env bash
# Siembra en TEST el catalogo de aliados de DEMOSTRACION (SOLO TEST/dev), para que la pestana Tienda de la app
# muestre publicaciones contra el backend real (CORR-C H4).
#
# QUE HACE (y solo eso)
#   · Aplica infra/seeders/dev/21-catalogo-aliados-demo.json (el SQL de abajo lo genera scripts/generar_semillas.py;
#     no se edita): tres socios comerciales, sus anunciantes, cinco piezas APROBADAS y cinco publicaciones.
#   · MKT Ola 1 (CU-140, lote L1): cada publicacion en su categoria de la tienda (por CODIGO del catalogo interno
#     27-categorias-comerciales) y la descripcion publica de cada socio. La 27 vive en el PR #622 (borrador, espera el
#     OK de Pablo): si no esta sembrada, las ofertas quedan SIN categoria y el guion lo AVISA (no lo exige). Si los
#     codigos ALMACEN/TECNOLOGIA/HOGAR existen y aun asi una oferta demo queda sin categoria, FALLA (R0 #616, hallazgo 8).
#   · TODO es SINTETICO: «Aliado de demostracion N», documentos DEMO-ALIADO-, correos @ejemplo.invalid. Ningun
#     comercio, producto ni precio existe. No hay compra: ningun flujo mueve saldo con estos precios.
#   · No maneja secretos ni imprime ninguno.
#
# COMO SE CORRE (desde tu maquina)
#   ssh root@161.97.85.216 'bash -s'               < despliegue/ensayos/catalogo_aliados_test.sh   # aplica (idempotente)
#   ssh root@161.97.85.216 'bash -s -- --estado'   < despliegue/ensayos/catalogo_aliados_test.sh   # solo lee
#   ssh root@161.97.85.216 'bash -s -- --retirar'  < despliegue/ensayos/catalogo_aliados_test.sh   # las pasa a RETIRADA (no borra)
#
# IDEMPOTENTE: identificadores fijos y ON CONFLICT (id); solo `categoria_id` (publicaciones) y `descripcion` (socios)
# se actualizan, y solo si cambiaron (IS DISTINCT FROM). La segunda corrida imprime «cambios: 0».
#
# GUARDAS (abortan sin escribir nada; `--estado` y `--retirar` no las aplican)
#   1. Perfil: el contenedor publicidad debe correr con el perfil `local` (el de TEST) y no con uno de produccion.
#   2. Marca de entorno de la base: si `app.entorno` esta definida, no puede ser de produccion.
#
# VARIABLES (opcionales): PG_CONTENEDOR=aportaya-postgres  PG_ENV=/opt/aportaya/postgres/.env  PG_BASE=pasanaku
#   PUBLICIDAD_CONTENEDOR=<nombre>  OMITIR_GUARDA_DE_PERFIL=1 (SOLO para un ensayo local con un Postgres desechable)

PREFIJO="c47a0000-0000-4000-8000-"

main() {
  set -uo pipefail
  export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL='*'
  local modo=aplicar
  case "${1:-}" in
    "") ;;
    --retirar) modo=retirar ;;
    --estado) modo=estado ;;
    -h|--help) echo "uso: ssh <host> 'bash -s [-- --estado|--retirar]' < catalogo_aliados_test.sh"; return 0 ;;
    *) echo "argumento desconocido: $1" >&2; return 2 ;;
  esac

  local PG="${PG_CONTENEDOR:-aportaya-postgres}" ENV_PG="${PG_ENV:-/opt/aportaya/postgres/.env}" BASE="${PG_BASE:-pasanaku}"
  valor_env() {   # KEY=valor, con o sin comillas; sin ejecutar nada del archivo
    [ -r "$ENV_PG" ] || return 0
    grep -E "^[[:space:]]*(export[[:space:]]+)?$1=" "$ENV_PG" | head -1 | sed -E "s/^[^=]*=//; s/^[\"']//; s/[\"']\$//"
  }
  docker inspect -f '{{.State.Running}}' "$PG" 2>/dev/null </dev/null | grep -q true || { echo "ERROR: no encuentro el contenedor de Postgres «$PG» en marcha" >&2; return 3; }
  local pgu pgp
  pgu="$(valor_env POSTGRES_USER)"; [ -n "$pgu" ] || pgu="$(valor_env BD_USUARIO_ADMIN)"
  [ -n "$pgu" ] || pgu="$(docker exec "$PG" printenv POSTGRES_USER 2>/dev/null </dev/null)"
  pgp="$(valor_env POSTGRES_PASSWORD)"; [ -n "$pgp" ] || pgp="$(valor_env BD_CLAVE_ADMIN)"
  [ -n "$pgu" ] || { echo "ERROR: no pude determinar el usuario administrador de la base" >&2; return 3; }
  psql_pg() { PGPASSWORD="$pgp" docker exec -i -e PGPASSWORD "$PG" psql -X -q -v ON_ERROR_STOP=1 -U "$pgu" -d "$BASE" "$@"; }
  psql_pg -tA -c 'SELECT 1' </dev/null >/dev/null 2>&1 || { echo "ERROR: no pude conectarme a la base «$BASE»" >&2; return 3; }

# >>> SQL-GENERADO · no editar: lo escribe scripts/generar_semillas.py desde infra/seeders/dev/21-catalogo-aliados-demo.json
# search_path como el de los orquestadores: este guion corre en su propia sesion de psql.
IFS= read -r -d '' SEMILLA_SQL <<'SQL_SEMILLA_CATALOGO' || true
SET search_path TO aportes, auditoria, conversaciones, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, kyc, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
-- Catálogo de aliados de DEMOSTRACIÓN para la pestaña Tienda de la app (CORR-C H4): tres socios comerciales, sus anunciantes, cinco piezas APROBADAS y cinco publicaciones PUBLICADAS. Todo es SINTÉTICO: ningún comercio, producto ni precio existe.
-- GENERADO desde infra/seeders/dev/21-catalogo-aliados-demo.json — no editar a mano.

-- SINTETICO · tres aliados de demostración, ACTIVOS (como si Operaciones los hubiera verificado, CU-110). MKT Ola 1 (L1): descripción pública SINTÉTICA para la página del socio (CU-140); `actualizar` la completa en las bases ya sembradas sin tocar nada más.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO socio_comercial (id, razon_social, numero_documento, rubro, descripcion, email_contacto, estado, creado_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000a1', 'Aliado de demostración 1 · Almacén', 'DEMO-ALIADO-0001', 'Almacén', 'Aliado de DEMOSTRACIÓN: almacén de barrio con canastas y verduras. Texto sintético.', 'demo-aliado-1@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a2', 'Aliado de demostración 2 · Tecnología', 'DEMO-ALIADO-0002', 'Tecnología', 'Aliado de DEMOSTRACIÓN: tecnología para el hogar. Texto sintético.', 'demo-aliado-2@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a3', 'Aliado de demostración 3 · Hogar', 'DEMO-ALIADO-0003', 'Hogar', 'Aliado de DEMOSTRACIÓN: artículos de cocina y hogar. Texto sintético.', 'demo-aliado-3@ejemplo.invalid', 'ACTIVO', now())
    ON CONFLICT (id) DO UPDATE SET descripcion = EXCLUDED.descripcion
      WHERE socio_comercial.descripcion IS DISTINCT FROM EXCLUDED.descripcion;
  END IF;
END $siembra$;

-- SINTETICO · E7 (CU-165): los aliados de demostración ya operan, así que llevan el paquete GENERAL (sin topes). Con uno vigente no escribe nada.
INSERT INTO paquete_asignado_socio (socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
SELECT s.id, 'e7000000-0000-4000-8000-000000000001', 'demo:paquete:' || s.id, now()
  FROM socio_comercial s
 WHERE s.id IN ('c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000a3')
   AND NOT EXISTS (SELECT 1 FROM paquete_asignado_socio a WHERE a.socio_comercial_id = s.id AND a.vigente_hasta IS NULL);

-- SINTETICO · el anunciante de cada aliado (tipo SOCIO_COMERCIAL, R-PUB-01).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000b1', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a1', 'Aliado de demostración 1 · Almacén', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000b2', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a2', 'Aliado de demostración 2 · Tecnología', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000b3', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a3', 'Aliado de demostración 3 · Hogar', 'ACTIVO', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · piezas ya APROBADAS (moderación previa, R-PUB-04), sin pasar por CU-112.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000c1', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c2', 'c47a0000-0000-4000-8000-0000000000b1', 'Bolsa de verduras de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c3', 'c47a0000-0000-4000-8000-0000000000b2', 'Auriculares de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/tecnologia', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c4', 'c47a0000-0000-4000-8000-0000000000b2', 'Teléfono de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/tecnologia', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c5', 'c47a0000-0000-4000-8000-0000000000b3', 'Juego de ollas de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/hogar', 'IMAGEN', 'APROBADA', now())
    ON CONFLICT (id) DO UPDATE SET url_recurso = EXCLUDED.url_recurso
      WHERE pieza_creativa.url_recurso IS DISTINCT FROM EXCLUDED.url_recurso;
  END IF;
END $siembra$;

-- SINTETICO · lo que se ve en la Tienda: PUBLICADAS desde ayer, sin fin de vigencia. Precios de forma, no comerciales. MKT Ola 1 (L1): cada oferta de demostración en su categoría de la tienda, referida por CÓDIGO del catálogo interno (semilla mínima 27, R-PUB-09); `actualizar` la asigna también en las bases ya sembradas. R0 #616 hallazgo 8: la 27 está en el PR #622 (borrador, espera el OK de Pablo, D7) y la demo NO la exige: sin ella la subconsulta da NULL y la oferta queda SIN categoría, declarado; `catalogo_aliados_test.sh` lo avisa y FALLA si los códigos existen y aun así una oferta demo queda sin categoría.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias, vigente_desde, vigente_hasta, estado, creada_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c1', (SELECT id FROM categoria_comercial WHERE codigo = 'ALMACEN'), '85.00', 'BOB', 2, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d2', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c2', (SELECT id FROM categoria_comercial WHERE codigo = 'ALMACEN'), '40.00', 'BOB', 1, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d3', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c3', (SELECT id FROM categoria_comercial WHERE codigo = 'TECNOLOGIA'), '320.00', 'BOB', 5, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d4', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c4', (SELECT id FROM categoria_comercial WHERE codigo = 'TECNOLOGIA'), '1250.00', 'BOB', 7, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d5', 'c47a0000-0000-4000-8000-0000000000a3', 'c47a0000-0000-4000-8000-0000000000c5', (SELECT id FROM categoria_comercial WHERE codigo = 'HOGAR'), '460.50', 'BOB', 4, now() - interval '1 day', NULL, 'PUBLICADA', now())
    ON CONFLICT (id) DO UPDATE SET categoria_id = EXCLUDED.categoria_id
      WHERE publicacion_comercial.categoria_id IS DISTINCT FROM EXCLUDED.categoria_id;
  END IF;
END $siembra$;

-- SINTETICO · sucursales de demostración (CU-168): direcciones inventadas y coordenadas de zonas públicas de La Paz, El Alto y Santa Cruz, para probar «cerca de mí». El aliado 3 tiene una sin horario cargado.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO sucursal_socio (id, socio_comercial_id, nombre, direccion, ciudad, referencia, latitud, longitud, horario, estado, clave_idempotencia, creada_en, actualizada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000201', 'c47a0000-0000-4000-8000-0000000000a1', 'Centro', 'Calle de demostración 101', 'La Paz', 'Local de demostración: no existe', '-16.495545', '-68.133623', '[{"dia":1,"abre":"08:30","cierra":"12:30"},{"dia":2,"abre":"08:30","cierra":"12:30"},{"dia":3,"abre":"08:30","cierra":"12:30"},{"dia":4,"abre":"08:30","cierra":"12:30"},{"dia":5,"abre":"08:30","cierra":"12:30"},{"dia":1,"abre":"14:30","cierra":"18:30"},{"dia":2,"abre":"14:30","cierra":"18:30"},{"dia":3,"abre":"14:30","cierra":"18:30"},{"dia":4,"abre":"14:30","cierra":"18:30"},{"dia":5,"abre":"14:30","cierra":"18:30"},{"dia":6,"abre":"09:00","cierra":"13:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-01', now(), now()),
      ('c47a0000-0000-4000-8000-000000000202', 'c47a0000-0000-4000-8000-0000000000a1', 'El Alto', 'Avenida de demostración 202', 'El Alto', NULL, '-16.504720', '-68.163020', '[{"dia":1,"abre":"09:00","cierra":"19:00"},{"dia":2,"abre":"09:00","cierra":"19:00"},{"dia":3,"abre":"09:00","cierra":"19:00"},{"dia":4,"abre":"09:00","cierra":"19:00"},{"dia":5,"abre":"09:00","cierra":"19:00"},{"dia":6,"abre":"09:00","cierra":"19:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-02', now(), now()),
      ('c47a0000-0000-4000-8000-000000000203', 'c47a0000-0000-4000-8000-0000000000a2', 'Zona Sur', 'Calle de demostración 303', 'La Paz', NULL, '-16.541230', '-68.077910', '[{"dia":1,"abre":"09:00","cierra":"19:00"},{"dia":2,"abre":"09:00","cierra":"19:00"},{"dia":3,"abre":"09:00","cierra":"19:00"},{"dia":4,"abre":"09:00","cierra":"19:00"},{"dia":5,"abre":"09:00","cierra":"19:00"},{"dia":6,"abre":"09:00","cierra":"19:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-03', now(), now()),
      ('c47a0000-0000-4000-8000-000000000204', 'c47a0000-0000-4000-8000-0000000000a3', 'Santa Cruz', 'Avenida de demostración 404', 'Santa Cruz de la Sierra', NULL, '-17.783327', '-63.182140', '[]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-04', now(), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · las fotos adicionales, cada una con su pieza ya APROBADA (CU-147).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000101', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'Con su bolsa', 'demo/hogar', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-000000000102', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'De costado', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-000000000103', 'c47a0000-0000-4000-8000-0000000000b3', 'Juego de ollas de demostración', 'En la caja', 'demo/almacen', 'IMAGEN', 'APROBADA', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · dos fotos más para la canasta y una para las ollas (R-PUB-18).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_imagen (id, publicacion_comercial_id, pieza_creativa_id, orden, texto_alternativo, creada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000301', 'c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-000000000101', 1, 'Con su bolsa', now()),
      ('c47a0000-0000-4000-8000-000000000302', 'c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-000000000102', 2, 'De costado', now()),
      ('c47a0000-0000-4000-8000-000000000303', 'c47a0000-0000-4000-8000-0000000000d5', 'c47a0000-0000-4000-8000-000000000103', 1, 'En la caja', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;
SQL_SEMILLA_CATALOGO
# <<< SQL-GENERADO
  local SP; SP="$(printf '%s\n' "$SEMILLA_SQL" | grep -m1 '^SET search_path')"
  [ -n "$SP" ] || { echo "ERROR: el SQL generado no trae el search_path; correr scripts/generar_semillas.py" >&2; return 2; }

  estado() {   # una linea con lo que este guion maneja; sirve para probar «cambios: 0»
    psql_pg -tA -F ' ' <<SQL | tr '
' ' '
$SP
SELECT 'socios_demo=' || count(*) FROM publicidad.socio_comercial WHERE id::text LIKE '$PREFIJO%'
UNION ALL SELECT 'publicadas_demo=' || count(*) FROM publicidad.publicacion_comercial WHERE id::text LIKE '$PREFIJO%' AND estado = 'PUBLICADA'
UNION ALL SELECT 'retiradas_demo=' || count(*) FROM publicidad.publicacion_comercial WHERE id::text LIKE '$PREFIJO%' AND estado = 'RETIRADA'
UNION ALL SELECT 'con_categoria_demo=' || count(*) FROM publicidad.publicacion_comercial WHERE id::text LIKE '$PREFIJO%' AND categoria_id IS NOT NULL
UNION ALL SELECT 'socios_con_descripcion_demo=' || count(*) FROM publicidad.socio_comercial WHERE id::text LIKE '$PREFIJO%' AND descripcion IS NOT NULL;
SQL
  }

  if [ "$modo" = estado ]; then echo "[estado] $(estado)"; return 0; fi

  if [ "$modo" = retirar ]; then
    local antes; antes="$(estado)"
    psql_pg <<SQL || { echo "ERROR: el retiro fallo; no quedo nada a medias" >&2; return 4; }
BEGIN;
UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE id::text LIKE '$PREFIJO%' AND estado <> 'RETIRADA';
COMMIT;
SQL
    echo "[retirar] antes:   $antes"; echo "[retirar] despues: $(estado)"
    return 0
  fi

  # Guarda 1: el perfil de publicidad.
  if [ "${OMITIR_GUARDA_DE_PERFIL:-}" != 1 ]; then
    local c candidatos perfil; c="${PUBLICIDAD_CONTENEDOR:-}"
    if [ -z "$c" ]; then
      candidatos="$(docker ps --format '{{.Names}}' </dev/null | grep -E '^publicidad-' || true)"
      [ "$(printf '%s\n' "$candidatos" | grep -c .)" = 1 ] \
        || { echo "ERROR: esperaba UN contenedor «publicidad-…» en marcha y hay: $(printf '%s' "$candidatos" | tr '\n' ' ')" >&2; return 3; }
      c="$candidatos"
    fi
    perfil="$(docker exec "$c" printenv SPRING_PROFILES_ACTIVE 2>/dev/null </dev/null)"
    case ",$perfil," in
      *,prod,*|*,production,*|*,produccion,*) echo "ERROR: publicidad corre con el perfil «$perfil», de produccion: aca no se siembra el catalogo de demostracion" >&2; return 5 ;;
    esac
    case ",$perfil," in
      *,local,*) ;;
      *) echo "ERROR: publicidad corre con el perfil «${perfil:-<vacio>}», no con «local»: aca no se siembra el catalogo de demostracion" >&2; return 5 ;;
    esac
  fi
  # Guarda 2: la marca de entorno de la base.
  local marca; marca="$(psql_pg -tA -c "SELECT coalesce(current_setting('app.entorno', true), '')" </dev/null 2>/dev/null)"
  case "$marca" in
    prod|production|produccion) echo "ERROR: la base esta marcada app.entorno=«$marca»: aca no se siembra el catalogo de demostracion" >&2; return 5 ;;
  esac

  local antes; antes="$(estado)"; echo "[catalogo] antes:   $antes"
  local salida rc
  salida="$({ echo 'BEGIN;'; printf '%s\n' "$SEMILLA_SQL"; echo 'COMMIT;'; } | psql_pg 2>&1)"; rc=$?
  printf '%s\n' "$salida" | grep -v -e '^NOTICE' -e '^$' | sed -E 's/^/[catalogo] /' || true
  [ "$rc" = 0 ] || { echo "ERROR: la siembra fallo (una sola transaccion: no quedo nada a medias)" >&2; return 4; }
  local despues; despues="$(estado)"; echo "[catalogo] despues: $despues"
  if [ "$antes" = "$despues" ]; then echo "[catalogo] cambios: 0 (idempotente)"; else echo "[catalogo] cambios: si (antes != despues)"; fi
  # R0 #616 hallazgo 8: la categoria de la demo depende de la semilla 27 (#622). Sin ella se avisa; con ella, ninguna
  # oferta demo puede quedar sin categoria (la subconsulta por codigo no puede dar NULL en silencio).
  local cat; cat="$(psql_pg -tA -F ' ' <<SQL
$SP
SELECT (SELECT count(*) FROM publicidad.categoria_comercial WHERE codigo IN ('ALMACEN', 'TECNOLOGIA', 'HOGAR')),
       (SELECT count(*) FROM publicidad.publicacion_comercial WHERE id::text LIKE '$PREFIJO%' AND categoria_id IS NULL);
SQL
)"
  local codigos sin_categoria; read -r codigos sin_categoria <<<"$cat"
  if [ "${codigos:-0}" -lt 3 ]; then
    echo "[catalogo] AVISO: faltan categorias de la semilla 27 (PR #622, borrador): $codigos de 3 codigos; ofertas demo sin categoria: $sin_categoria"
  elif [ "${sin_categoria:-1}" != 0 ]; then
    echo "ERROR: las 3 categorias existen y aun asi $sin_categoria ofertas demo quedaron sin categoria" >&2; return 6
  else
    echo "[catalogo] categorias de la demo: 3 de 3 codigos, ofertas demo sin categoria: 0"
  fi
  echo "[listo] catalogo de aliados de DEMOSTRACION en TEST (sintetico; sin compra). Retirar: --retirar."
}

main "$@"
