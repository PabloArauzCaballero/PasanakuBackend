-- Completa la configuracion declarativa de Kong con lo que NO se versiona (ADR-060 §5 y §8):
--   * la clave publica de `identidad` (JWKS_URI) como jwt_secrets del consumer `aportaya-identidad`;
--   * los origenes de CORS del entorno desplegado (APORTAYA_CORS_ORIGENES).
--
--   resty inyectar.lua <base.yml> <salida.json> <segundos-de-espera> [recargar]
--
-- Salida: 0 = con al menos una clave · 3 = sin claves (Kong arranca igual y TODA route
-- protegida responde 401: fail closed) · 2 = configuracion invalida (no se arranca) ·
-- 4 = la config alcanza una ruta solo-TEST (rutas-solo-test.yml) fuera de `local`/`test` (no se arranca: guardia de abajo).
-- Con `recargar`, si hay claves, entrega el resultado al Admin API LOCAL (POST /config
-- solo si cambio la huella de las claves (y con check_hash=1).
--
-- Solo usa lo que trae la imagen kong:3.9.1: lyaml, cjson, resty.http y resty.openssl
-- (pkey.new acepta JWK y exporta PEM).

local lyaml = require "lyaml"
local cjson = require "cjson.safe"
local http = require "resty.http"
local pkey = require "resty.openssl.pkey"

cjson.encode_empty_table_as_object(false)

local base, salida, espera, modo = arg[1], arg[2], tonumber(arg[3] or "0"), arg[4]

local function aviso(...)
  io.stderr:write("[aportaya-kong] ", table.concat({ ... }), "\n")
end

local function morir(...)
  aviso(...)
  os.exit(2)
end

local archivo = io.open(base, "r") or morir("no existe ", base)
local cfg = lyaml.load(archivo:read("*a"))
archivo:close()
if type(cfg) ~= "table" then morir("configuracion vacia o ilegible: ", base) end

-- Guardia de las rutas solo-TEST (H3.S2.M6, ronda 8; H3.S2.M7) ------------------------------
-- No depende de COMO se construyo la imagen (Makefile, compose, bake, `-f -`, una variable...):
-- mira la config que este Kong va a servir. Fuera de `local` y `test`, si alguna route que
-- reenvia a un service alcanza una ruta solo-TEST (/qr/simulador, la verificacion de cuenta de
-- prueba de entregas...), el contenedor NO arranca (exit 4). La falta de APORTAYA_ENTORNO (o
-- vacia) cuenta como PRODUCCION: un despliegue que la olvida falla cerrado.
-- La lista de rutas vive en UN lugar, rutas-solo-test.yml (al lado de este archivo en la imagen);
-- de ahi la lee tambien scripts/generar_gateway.py. Sin la lista no se arranca en ningun entorno.
local entorno = os.getenv("APORTAYA_ENTORNO")
if entorno == nil or entorno == "" then entorno = "produccion" end
local ENTORNOS_CON_RUTAS_DE_TEST = { ["local"] = true, test = true }

local LISTA = (arg[0]:match("^(.*)/[^/]*$") or ".") .. "/rutas-solo-test.yml"
local RUTAS_SOLO_TEST = {}
do
  local f = io.open(LISTA, "r") or morir("no existe la lista de rutas solo-TEST ", LISTA)
  local lista = lyaml.load(f:read("*a"))
  f:close()
  if type(lista) ~= "table" or type(lista.rutas) ~= "table" or #lista.rutas == 0 then
    morir("lista de rutas solo-TEST vacia o ilegible: ", LISTA)
  end
  for _, r in ipairs(lista.rutas) do
    if type(r) ~= "table" or type(r.nombre) ~= "string" or type(r.marca) ~= "string" or r.marca == ""
        or type(r.camino) ~= "string" or not r.camino:match("^/[^/]") or type(r.sondas) ~= "table" or #r.sondas == 0 then
      morir("ruta solo-TEST sin nombre, camino, marca o sondas en ", LISTA)
    end
    for _, sonda in ipairs(r.sondas) do
      if type(sonda) ~= "string" then morir("sonda que no es texto en ", LISTA, " (", r.nombre, ")") end
    end
    RUTAS_SOLO_TEST[#RUTAS_SOLO_TEST + 1] = r
  end
end

-- Route que solo corta: del borde (sin service), con request-termination activo PARA TODOS, sin
-- `trigger`, con estado >= 400, y nada mas que paths regex (sin methods/hosts/headers/snis, que le
-- ganarian en prioridad a otra).
local ATRIBUTOS = { "methods", "hosts", "headers", "snis", "sources", "destinations" }
local function presente(v)
  if v == nil or v == lyaml.null then return false end
  return type(v) ~= "table" or next(v) ~= nil -- una forma desconocida cuenta como presente
end
local function con_atributos(r)
  for _, k in ipairs(ATRIBUTOS) do
    if presente(r[k]) then return true end
  end
  return false
end

-- Con http Y https: si no, para alguno de los dos no corre (X16). Ausente = el default de Kong.
local function http_y_https(protocolos)
  if not presente(protocolos) then return true end
  if type(protocolos) ~= "table" then return false end
  local p = {}
  for _, x in ipairs(protocolos) do p[x] = true end
  return p.http == true and p.https == true
end

-- H3.S2.M7 (X15): campos de un plugin que NO le dan alcance (schema `plugins` de Kong 3.9.1,
-- https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/plugins.lua, igual byte a byte al de la imagen
-- kong:3.9.1 en /usr/local/share/lua/5.1/kong/db/schema/entities/plugins.lua). Cualquier otro con valor -- `consumer`, `consumer_group`,
-- `route`, `service`, `ordering` o uno desconocido -- lo acota: ese request-termination no corta
-- para todos, y la route que lo lleva NO es terminadora.
local CAMPOS_SIN_ALCANCE = {
  name = true, config = true, enabled = true, protocols = true, instance_name = true, tags = true,
  id = true, created_at = true, updated_at = true,
}
local function corta_para_todos(pl)
  if type(pl) ~= "table" or pl.name ~= "request-termination" or pl.enabled == false then return false end
  for k, v in pairs(pl) do
    if not CAMPOS_SIN_ALCANCE[k] and presente(v) then return false end
  end
  if not http_y_https(pl.protocols) then return false end
  local c = type(pl.config) == "table" and pl.config or {}
  return not presente(c.trigger) and c.echo ~= true
    and (c.status_code == nil or (tonumber(c.status_code) or 0) >= 400)
end

-- Solo se le pregunta a las routes de la lista `routes` de primer nivel (alcanza_ruta_de_test): una route que
-- cuelga de un service (o que nombra uno) no es terminadora aunque corte; en produccion las rutas solo-TEST se
-- cortan SOLO en el borde (H3.S2.M7, recomendacion de REV-B8).
local function terminadora(r)
  if type(r) ~= "table" or con_atributos(r) or presente(r.service) then return false end
  if not http_y_https(r.protocols) then return false end
  if type(r.paths) ~= "table" or #r.paths == 0 then return false end
  for _, camino in ipairs(r.paths) do
    if type(camino) ~= "string" or camino:sub(1, 1) ~= "~" then return false end
  end
  for _, pl in ipairs(r.plugins or {}) do
    if corta_para_todos(pl) then return true end
  end
  return false
end

local function calza(camino, sonda)
  if type(camino) ~= "string" then return true end -- forma desconocida: se asume que calza
  if camino:sub(1, 1) == "~" then
    local desde, _, err = ngx.re.find(sonda, "^(?:" .. camino:sub(2) .. ")", "jo")
    return err ~= nil or desde ~= nil -- regex que no compila: se asume que calza
  end
  return sonda:sub(1, #camino) == camino
end

local function rutas_de(r)
  if type(r.paths) ~= "table" or #r.paths == 0 then return nil end -- sin paths: calza todo
  return r.paths
end

-- Prioridad REAL del router (H3.S2.M7, ronda 2: Y4 e Y5). Es la funcion de Kong 3.9.1 que usa el router
-- `traditional_compatible` (el default, kong/templates/kong_defaults.lua): `get_priority` de
-- https://github.com/Kong/kong/blob/3.9.1/kong/router/transform.lua (igual byte a byte al de la imagen). No se
-- compara `regex_priority` crudo, por dos razones observadas en esta imagen:
--   * el peso de match (methods, hosts, headers, snis, sources, destinations) va por ENCIMA de regex_priority: una
--     route con `methods` le gana a la terminadora (solo paths) aunque tenga regex_priority 0 (Y4);
--   * `regex_priority` se corre 19 bits con aritmetica de 32 bits (bit.lshift sobre un numero): 8192 queda en 0 y
--     4096 (o -1) se extiende con signo y le gana a todo (Y5).
-- Como el router, una route con paths regex y planos de distinto largo se parte en grupos (group_by_regex_or_length
-- del mismo archivo), y cada grupo tiene su prioridad.
local transformar = require "kong.router.transform"
local CAMPOS_DE_PRIORIDAD = { "sources", "destinations", "methods", "hosts", "headers", "snis", "protocols",
  "regex_priority", "expression", "priority" }
local function prioridades(r)
  local grupos = {}
  if type(r.paths) == "table" and #r.paths > 0 then
    local indice = {}
    for _, camino in ipairs(r.paths) do
      local k = (type(camino) == "string" and camino:sub(1, 1) == "~") and 0 or (type(camino) == "string" and #camino or -1)
      if not indice[k] then grupos[#grupos + 1] = {}; indice[k] = #grupos end
      local g = grupos[indice[k]]
      g[#g + 1] = camino
    end
  else
    grupos[1] = false -- sin paths
  end
  local salida = {}
  for i, caminos in ipairs(grupos) do
    local copia = { paths = caminos or nil } -- null de YAML = ausente, como en el DB-less de Kong
    for _, k in ipairs(CAMPOS_DE_PRIORIDAD) do
      if presente(r[k]) then copia[k] = r[k] end
    end
    local ok, p = pcall(transformar.get_priority, copia)
    salida[i] = { caminos = caminos or nil, prioridad = ok and p or nil } -- nil = no se pudo calcular
  end
  return salida
end

-- Primer segmento (en minusculas) de cada ruta solo-TEST; `{x}` = cualquiera.
local PRIMEROS, PRIMERO_VARIABLE = {}, false
for _, ruta in ipairs(RUTAS_SOLO_TEST) do
  local primero = ruta.camino:match("^/([^/]+)"):lower()
  if primero:find("{", 1, true) then PRIMERO_VARIABLE = true else PRIMEROS[primero] = true end
end

-- Un grupo de paths es DEMOSTRABLEMENTE ajeno a toda ruta solo-TEST si cada path tiene la forma que emite el
-- generador, `~/api/v1(?<camino>/<literal>` seguido de `/`, `)$` o `(?:/.*)?)$`, y el literal (minusculas, digitos
-- y `\-`, sin `%` ni separadores) no es el primer segmento de ninguna ruta solo-TEST. Sin (?i) delante del literal,
-- todo request que calce tiene ese primer segmento exacto. Cualquier otra forma no se puede decidir: no es ajena.
-- Con `cerrada` (ronda 4, R10-08), ademas el path entero tiene que ser `~/api/v1(?<camino>/<literal>(/<literal>|/[^/]+)*)$`:
-- sin `.*` ni nada que admita una `/` despues del primer segmento fuera de los segmentos declarados.
local function ajena(caminos, cerrada)
  if PRIMERO_VARIABLE or type(caminos) ~= "table" or #caminos == 0 then return false end
  for _, camino in ipairs(caminos) do
    if type(camino) ~= "string" then return false end
    local m = ngx.re.match(camino, [[^~/api/v1\(\?<camino>/((?:[a-z0-9]|\\-)+)(?:/|\)\$$|\(\?:/\.\*\)\?\)\$$)]], "jo")
    if not m then return false end
    if cerrada and not ngx.re.find(camino,
        [[^~/api/v1\(\?<camino>/(?:[a-z0-9]|\\-)+(?:/(?:(?:[a-z0-9]|\\-)+|\[\^/\]\+))*\)\$$]], "jo") then
      return false
    end
    if PRIMEROS[(m[1]:gsub("\\%-", "-"))] then return false end
  end
  return true
end

-- (d) LISTA BLANCA del camino al upstream (H3.S2.M7, ronda 3; decision del orquestador sobre el punto abierto 1 de
--     EJEC-B11). Los chequeos (a)-(c) miran QUE request llega a cada route; este mira QUE CAMINO le manda Kong al
--     upstream. En Kong 3.9.1 el camino al upstream lo arma el router con service.path (o service.url), strip_path y
--     path_handling (kong/router/traditional.lua y kong/router/utils.lua, get_upstream_uri_v0), y despues lo pueden
--     reescribir los plugins: request-transformer con replace.uri (kong/plugins/request-transformer/access.lua,
--     set_path), pre-/post-function (codigo arbitrario), grpc-gateway y grpc-web (ngx.req.set_uri) y los ai-* (set_path
--     de kong/llm/drivers). Fuentes del tag, iguales byte a byte a las de la imagen kong:3.9.1:
--       https://github.com/Kong/kong/blob/3.9.1/kong/router/traditional.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/router/utils.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/runloop/handler.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/plugins/request-transformer/access.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/services.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/routes.lua
--     Doc: https://developer.konghq.com/gateway/entities/route/ (strip_path, path_handling).
--     Por eso, fuera de local/test, solo se admite EXACTAMENTE lo que emite scripts/generar_gateway.py:
--       * entidades de primer nivel: services, upstreams, routes, consumers y plugins (nada de filter_chains, vaults...);
--       * service: los campos del schema de 3.9.1 MENOS path y url (sin camino propio);
--       * route: los campos del schema MENOS path_handling, expression y priority; si reenvia (cuelga de un service o
--         nombra uno) lleva strip_path: false y paths `~/api/v1(?<camino>B)$` con B cerrada (camino_es_el_sufijo);
--       * plugins: los que no tocan el camino (PLUGINS_SIN_CAMINO, verificados en la imagen: ninguno llama set_path,
--         set_raw_path, ngx.req.set_uri ni escribe upstream_uri); request-transformer SOLO global con
--         replace.uri = $(uri_captures.camino), o vacio en una terminadora del borde; pre-function global con el
--         codigo del generador (huella md5), y en una route SOLO ese mismo codigo seguido de la espera larga (huella md5); post-function SOLO global, SOLO header_filter y body_filter y con el codigo
--         del generador (H3.S2.M8, huellas md5). Todo lo demas (otro post-function, otro request-transformer, grpc-*, ai-*,
--         uno desconocido) no arranca.
local CLAVES_CONFIG = { _format_version = true, _transform = true, services = true, upstreams = true, routes = true,
  consumers = true, plugins = true }
local CLAVES_SERVICE = { id = true, created_at = true, updated_at = true, name = true, retries = true, protocol = true,
  host = true, port = true, connect_timeout = true, write_timeout = true, read_timeout = true, tags = true,
  client_certificate = true, tls_verify = true, tls_verify_depth = true, ca_certificates = true, enabled = true,
  routes = true, plugins = true }
local CLAVES_ROUTE = { id = true, created_at = true, updated_at = true, name = true, protocols = true, methods = true,
  hosts = true, paths = true, headers = true, https_redirect_status_code = true, regex_priority = true,
  strip_path = true, preserve_host = true, request_buffering = true, response_buffering = true, tags = true,
  service = true, snis = true, sources = true, destinations = true, plugins = true }
local PLUGINS_SIN_CAMINO = { jwt = true, ["rate-limiting"] = true, cors = true, ["correlation-id"] = true,
  ["response-transformer"] = true, opentelemetry = true, ["request-termination"] = true, ["request-size-limiting"] = true }
-- Las dos formas que el generador emite; scripts/test_generar_gateway.py comprueba que siguen siendo esas.
local URI_GLOBAL = "$(uri_captures.camino)"
local HUELLA_PRE_FUNCTION = "2e8cead5bf3a73851d9f8405d875985f" -- md5 de generar_gateway.VALIDAR_X_REQUEST_ID
local HUELLA_ESPERA_LARGA = "540e633b2940a6fff9d909a3cab309bd" -- md5 de generar_gateway.ESPERA_LARGA (pre-function de route)
-- H3.S2.M8: el post-function global del error del borde (502/503/504 con el contrato de la casa). Corre en header_filter
-- y body_filter, despues de proxiar: no puede tocar el camino al upstream. Se admite SOLO global, SOLO esas dos fases y
-- SOLO con el codigo del generador (huellas md5 de ERROR_DEL_BORDE_ENCABEZADO y ERROR_DEL_BORDE_CUERPO).
local HUELLAS_POST_FUNCTION = {
  header_filter = "98ba0dd2b34e37bb161edcbc2d472e7c", -- md5 de generar_gateway.ERROR_DEL_BORDE_ENCABEZADO
  body_filter = "9a667c27b8bcd47ea37c80679bba0781", -- md5 de generar_gateway.ERROR_DEL_BORDE_CUERPO
}

local function clave_ajena(t, permitidas) -- la primera clave con valor que no esta en `permitidas`
  if type(t) ~= "table" then return "(no es un objeto)" end
  for k, v in pairs(t) do
    if not permitidas[k] and presente(v) then return tostring(k) end
  end
  return nil
end

-- (e) FORMA (H3.S2.M7, ronda 4: R10-03, -04, -05 y -11 de REV-B10). La guardia recorre las listas con ipairs; Kong las
--     recorre como arreglos (cjson las emite enteras, huecos incluidos). Si una lista tiene huecos o claves que no son
--     1..n, la guardia ve OTRA config que la que carga Kong. Por eso, antes de razonar, se exige que cada lista sea una
--     secuencia densa y que cada campo que se mira tenga su tipo del schema de Kong 3.9.1:
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/services.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/routes.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/plugins.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/upstreams.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/targets.lua
--       https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/consumers.lua
--     Un campo nulo (null de YAML) cuenta como ausente, como en el DB-less de Kong.
local function ausente(v) return v == nil or v == lyaml.null end
local function secuencia(t) -- claves exactamente 1..n, sin huecos
  if type(t) ~= "table" then return false end
  local n = 0
  for _ in pairs(t) do n = n + 1 end
  for i = 1, n do
    if t[i] == nil then return false end
  end
  return true
end
local function lista_de(t, tipo)
  if not secuencia(t) then return false end
  for _, x in ipairs(t) do
    if type(x) ~= tipo then return false end
  end
  return true
end
local function tipo_ok(v, t)
  if ausente(v) then return true end
  if t == "entero" then return type(v) == "number" and v == math.floor(v) end
  if t == "textos" then return lista_de(v, "string") end
  if t == "objetos" then return lista_de(v, "table") end
  if t == "objeto" then return type(v) == "table" end
  if t == "texto u objeto" then return type(v) == "string" or type(v) == "table" end
  return type(v) == t
end
local TIPOS = {
  config = { services = "objetos", routes = "objetos", upstreams = "objetos", consumers = "objetos", plugins = "objetos" },
  service = { name = "string", host = "string", protocol = "string", port = "entero", retries = "entero",
    connect_timeout = "entero", read_timeout = "entero", write_timeout = "entero", tls_verify = "boolean",
    tls_verify_depth = "entero", enabled = "boolean", tags = "textos", ca_certificates = "textos",
    client_certificate = "texto u objeto", routes = "objetos", plugins = "objetos" },
  route = { name = "string", protocols = "textos", methods = "textos", hosts = "textos", paths = "textos", headers = "objeto",
    snis = "textos", sources = "objetos", destinations = "objetos", https_redirect_status_code = "entero",
    regex_priority = "entero", strip_path = "boolean", preserve_host = "boolean", request_buffering = "boolean",
    response_buffering = "boolean", tags = "textos", service = "texto u objeto", plugins = "objetos" },
  plugin = { name = "string", config = "objeto", enabled = "boolean", protocols = "textos", instance_name = "string",
    tags = "textos" },
  upstream = { name = "string", algorithm = "string", slots = "entero", healthchecks = "objeto", host_header = "string",
    use_srv_name = "boolean", tags = "textos", targets = "objetos" },
  target = { target = "string", weight = "entero", tags = "textos" },
  consumer = { username = "string", custom_id = "string", tags = "textos", plugins = "objetos" },
}
local OBLIGATORIOS = { plugin = "name", upstream = "name", target = "target" }
local function forma(t, que, donde)
  if type(t) ~= "table" then return donde, "no es un objeto (" .. que .. ")" end
  for campo, tipo in pairs(TIPOS[que]) do
    if not tipo_ok(t[campo], tipo) then
      return donde, "lleva '" .. campo .. "' con un tipo que Kong no carga o con huecos (" .. que .. ": " .. tipo .. ")"
    end
  end
  local obligatorio = OBLIGATORIOS[que]
  if obligatorio and type(t[obligatorio]) ~= "string" then return donde, "sin '" .. obligatorio .. "' (" .. que .. ")" end
  return nil
end
local function forma_invalida(c)
  local function cada(lista, que, nombre_de, hijos)
    for _, x in ipairs(ausente(lista) and {} or lista) do
      local donde = tostring(type(x) == "table" and x[nombre_de] or que)
      local d, m = forma(x, que, donde)
      if d then return d, m end
      for campo, sub in pairs(hijos or {}) do
        d, m = cada(x[campo], sub[1], sub[2], sub[3])
        if d then return d, m end
      end
    end
    return nil
  end
  local d, m = forma(c, "config", "config")
  if d then return d, m end
  local PLUGINS = { "plugin", "name" }
  for _, paso in ipairs({
    { c.services, "service", "name", { routes = { "route", "name", { plugins = PLUGINS } }, plugins = PLUGINS } },
    { c.routes, "route", "name", { plugins = PLUGINS } },
    { c.upstreams, "upstream", "name", { targets = { "target", "target" } } },
    { c.consumers, "consumer", "username", { plugins = PLUGINS } },
    { c.plugins, "plugin", "name" },
  }) do
    d, m = cada(paso[1], paso[2], paso[3], paso[4])
    if d then return d, m end
  end
  return nil
end

-- Serializacion canonica (claves ordenadas) para comparar con el generador por huella: la misma funcion vive en
-- scripts/test_generar_gateway.py (canonico), que comprueba que las huellas de abajo son las de lo que emite el generador.
local function canonico(v)
  if ausente(v) then return "n" end
  local t = type(v)
  if t == "boolean" then return v and "T" or "F" end
  if t == "number" then return "d" .. string.format("%.17g", v) end
  if t == "string" then return "s" .. #v .. ":" .. v end
  if t ~= "table" then return "?" .. t end
  local partes = {}
  if secuencia(v) then -- incluye la tabla vacia: [] y {} se escriben igual
    for _, x in ipairs(v) do partes[#partes + 1] = canonico(x) end
    return "[" .. table.concat(partes, ",") .. "]"
  end
  local claves = {}
  for k in pairs(v) do
    if type(k) ~= "string" then return "?clave" end
    claves[#claves + 1] = k
  end
  table.sort(claves)
  for _, k in ipairs(claves) do partes[#partes + 1] = canonico(k) .. "=" .. canonico(v[k]) end
  return "{" .. table.concat(partes, ",") .. "}"
end
local function huella(v) return ngx.md5(canonico(v)) end

-- (f) SALIDAS DE KONG (H3.S2.M7, ronda 4: Z1, Z2 y R10-16 de REV-B10). Ademas de reenviar requests, Kong MISMO manda
--     requests: el healthcheck activo de cada upstream (GET a healthchecks.active.http_path de cada target) y los
--     plugins que exportan (opentelemetry: POST a traces_endpoint/logs_endpoint; rate-limiting: conexion a redis). Si
--     esos destinos son libres, Kong alcanza las rutas solo-TEST sin que ningun cliente las pida. Fuera de local/test:
--       * upstream: solo los campos del schema; healthchecks con las claves del schema y, si hay chequeo activo, con
--         http_path IGUAL al del generador; targets `host[:puerto]` sin camino (Kong rechaza uno con camino: R10-11);
--       * plugins globales: cada uno IGUAL al del generador (por huella canonica), salvo cors.config.origins, que se
--         inyecta al arrancar; ni uno de mas ni uno de menos, sin repetidos;
--       * fuera de global: opentelemetry no se admite (el generador no lo emite ahi) y rate-limiting no lleva redis_*
--         (forma vieja) ni un `redis` distinto del del generador.
--     Lo demas de la lista libre no abre conexiones (grep en la imagen de resty.http, ngx.socket y redis sobre
--     kong/plugins/{jwt,cors,correlation-id,response-transformer,request-termination}: 0; evidencia/H3.S2.M7.txt §R4.0).
--     Fuentes: https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/upstreams.lua (healthchecks_config),
--     https://github.com/Kong/kong/blob/3.9.1/kong/plugins/opentelemetry/schema.lua (traces_endpoint, logs_endpoint y el
--     `endpoint` viejo), https://github.com/Kong/kong/blob/3.9.1/kong/plugins/rate-limiting/schema.lua (redis y redis_*) y
--     https://github.com/Kong/kong/blob/3.9.1/kong/db/schema/entities/targets.lua; las cuatro iguales byte a byte a las de
--     la imagen kong:3.9.1 (evidencia/H3.S2.M7.txt §R4.0).
local HTTP_PATH_SALUD = "/actuator/health/readiness" -- generar_gateway.SALUD["active"]["http_path"]
local HUELLAS_GLOBALES = { -- md5(canonico(plugin global emitido)), con cors.config.origins quitado
  ["request-transformer"] = "f84aa0243ccc9922a0a934956993602a",
  ["pre-function"] = "7094a3abd69ee59624b80ce4a8c64e88",
  ["correlation-id"] = "2b74b5fee2c07fc189bc9dec0e618cdf",
  ["cors"] = "5d4cab17dc5553aea7e84f8d73ce5a04",
  ["rate-limiting"] = "0c7024d8d64d0d140f0809dcd27f1147",
  ["response-transformer"] = "99ce533c9343887f056d31531af7ab2c",
  ["opentelemetry"] = "108402fbf5caad71a2ce4d9a0e05460d",
  ["post-function"] = "32cd91356130f01a68c5e3cb1083cd6d", -- H3.S2.M8: error del borde (ademas, plugin_admitido)
}
local HUELLA_REDIS = "ff84fece2827b63ed64bef8390e93031" -- md5(canonico(generar_gateway.REDIS))
local CLAVES_UPSTREAM = { id = true, created_at = true, updated_at = true, name = true, algorithm = true, hash_on = true,
  hash_fallback = true, hash_on_header = true, hash_fallback_header = true, hash_on_cookie = true,
  hash_on_cookie_path = true, hash_on_query_arg = true, hash_fallback_query_arg = true, hash_on_uri_capture = true,
  hash_fallback_uri_capture = true, slots = true, healthchecks = true, tags = true, host_header = true,
  client_certificate = true, use_srv_name = true, targets = true }
local CLAVES_TARGET = { id = true, created_at = true, updated_at = true, upstream = true, target = true, weight = true,
  tags = true }
local CLAVES_SALUD = { active = true, passive = true, threshold = true }
local CLAVES_SALUD_ACTIVA = { type = true, timeout = true, concurrency = true, http_path = true, https_sni = true,
  https_verify_certificate = true, headers = true, healthy = true, unhealthy = true }
local CLAVES_SALUD_PASIVA = { type = true, healthy = true, unhealthy = true }

local function upstream_fuera(u)
  local clave = clave_ajena(u, CLAVES_UPSTREAM)
  if clave then return "declara '" .. clave .. "' (fuera de la lista blanca del upstream)" end
  local h = u.healthchecks
  if not ausente(h) then
    clave = clave_ajena(h, CLAVES_SALUD)
    if clave then return "healthchecks con '" .. clave .. "' (fuera del schema)" end
    if not ausente(h.passive) then
      clave = clave_ajena(h.passive, CLAVES_SALUD_PASIVA)
      if clave then return "healthchecks.passive con '" .. clave .. "' (fuera del schema)" end
    end
    if not ausente(h.active) then
      clave = clave_ajena(h.active, CLAVES_SALUD_ACTIVA)
      if clave then return "healthchecks.active con '" .. clave .. "' (fuera del schema)" end
      if h.active.http_path ~= HTTP_PATH_SALUD then
        return "hace el healthcheck activo a " .. tostring(h.active.http_path) .. " (el generador lo hace a "
          .. HTTP_PATH_SALUD .. "): Kong mismo le pide ese camino al upstream"
      end
    end
  end
  for _, t in ipairs(ausente(u.targets) and {} or u.targets) do
    clave = clave_ajena(t, CLAVES_TARGET)
    if clave then return "tiene un target con '" .. clave .. "' (fuera de la lista blanca del target)" end
    if not t.target:match("^[%w%.%-%[%]:]+$") then
      return "tiene el target '" .. t.target .. "' (solo host[:puerto], sin camino)"
    end
  end
  return nil
end

local function sin_origenes(pl) -- copia del plugin global sin cors.config.origins (se inyecta al arrancar)
  if pl.name ~= "cors" or type(pl.config) ~= "table" then return pl end
  local copia, config = {}, {}
  for k, v in pairs(pl) do copia[k] = v end
  for k, v in pairs(pl.config) do config[k] = v end
  config.origins = nil
  copia.config = config
  return copia
end
local function globales_fuera(plugins)
  local vistos = {}
  for _, pl in ipairs(ausente(plugins) and {} or plugins) do
    if vistos[pl.name] then return "repite el plugin global '" .. pl.name .. "'" end
    vistos[pl.name] = true
    local esperada = HUELLAS_GLOBALES[pl.name]
    if not esperada then return "lleva el plugin global '" .. pl.name .. "', que el generador no emite" end
    if huella(sin_origenes(pl)) ~= esperada then
      return "lleva el plugin global '" .. pl.name .. "' distinto del que emite el generador (un destino de salida"
        .. " como traces_endpoint, o el camino al upstream, puede apuntar a una ruta solo-TEST)"
    end
  end
  for nombre in pairs(HUELLAS_GLOBALES) do
    if not vistos[nombre] then return "no lleva el plugin global '" .. nombre .. "' que emite el generador" end
  end
  return nil
end
local function salida_no_global_fuera(pl)
  if pl.name == "opentelemetry" then return "opentelemetry fuera de los plugins globales" end
  if pl.name == "rate-limiting" and type(pl.config) == "table" then
    for k, v in pairs(pl.config) do
      if type(k) == "string" and k:match("^redis_") and presente(v) then return "rate-limiting con '" .. k .. "'" end
    end
    if not ausente(pl.config.redis) and huella(pl.config.redis) ~= HUELLA_REDIS then
      return "rate-limiting con un redis distinto del del generador"
    end
  end
  return nil
end

-- `~/api/v1(?<camino>B)$` con B CERRADA: parentesis balanceados, sin grupos con nombre, sin branch reset, sin flags,
-- sin verbos y sin escapes con letra fuera de \d \D \w \W \s \S. Asi `camino` encierra todo lo que sigue a /api/v1 y
-- el request-transformer global le manda al upstream exactamente el camino del request sin /api/v1: la terminadora del
-- borde, que mira el request, es la que corresponde (chequeos (b) y (c)).
local INICIO, FIN = "~/api/v1(?<camino>", ")$"
local function escape_admitido(x)
  return x ~= "" and (not x:match("%w") or x:match("^[dDwWsS]$") ~= nil)
end
local function camino_es_el_sufijo(p)
  if type(p) ~= "string" or #p <= #INICIO + #FIN or p:sub(1, #INICIO) ~= INICIO or p:sub(-#FIN) ~= FIN then
    return false
  end
  local b = p:sub(#INICIO + 1, -#FIN - 1)
  local i, nivel = 1, 0
  while i <= #b do
    local ch = b:sub(i, i)
    if ch == "\\" then
      if not escape_admitido(b:sub(i + 1, i + 1)) then return false end
      i = i + 2
    elseif ch == "[" then
      local j = i + 1
      if b:sub(j, j) == "^" then j = j + 1 end
      if b:sub(j, j) == "]" then j = j + 1 end
      while true do
        local x = b:sub(j, j)
        if x == "" or x == "[" then return false end -- sin cerrar, o clase POSIX: no se admite
        if x == "]" then break end
        if x == "\\" then
          if not escape_admitido(b:sub(j + 1, j + 1)) then return false end
          j = j + 1
        end
        j = j + 1
      end
      i = j + 1
    elseif ch == "(" then
      local resto = b:sub(i + 1, i + 3)
      if resto:sub(1, 1) == "?" then
        local t = resto:sub(2, 2)
        if t == ":" or t == "=" or t == "!" or t == ">" then i = i + 3
        elseif resto:sub(2, 3) == "<=" or resto:sub(2, 3) == "<!" then i = i + 4
        else return false end -- (?<nombre>, (?P, (?', (?|, (?i), (?#, (?(, (?R...
      elseif resto:sub(1, 1) == "*" then return false -- verbos (*...)
      else i = i + 1 end
      nivel = nivel + 1
    elseif ch == ")" then
      nivel = nivel - 1
      if nivel < 0 then return false end
      i = i + 1
    else
      i = i + 1
    end
  end
  return nivel == 0
end

local function plugin_admitido(pl, global, en_terminadora)
  if type(pl) ~= "table" or type(pl.name) ~= "string" then return false end
  if not global and salida_no_global_fuera(pl) then return false end
  if PLUGINS_SIN_CAMINO[pl.name] then return true end
  local SOLO = { name = true, config = true }
  if pl.name == "request-transformer" then
    if clave_ajena(pl, SOLO) then return false end
    if global then
      local cf = pl.config
      return type(cf) == "table" and not clave_ajena(cf, { replace = true }) and type(cf.replace) == "table"
        and not clave_ajena(cf.replace, { uri = true }) and cf.replace.uri == URI_GLOBAL
    end
    return en_terminadora and not presente(pl.config)
  end
  if pl.name == "pre-function" then
    if clave_ajena(pl, SOLO) or type(pl.config) ~= "table" or clave_ajena(pl.config, { access = true }) then
      return false
    end
    -- La de una route reemplaza a la global: tiene que repetir su codigo y solo le puede sumar la espera larga.
    local huellas = global and { HUELLA_PRE_FUNCTION } or { HUELLA_PRE_FUNCTION, HUELLA_ESPERA_LARGA }
    local a = pl.config.access
    if type(a) ~= "table" or clave_ajena(a, global and { true } or { true, true }) then return false end
    for i, esperada in ipairs(huellas) do
      if type(a[i]) ~= "string" or ngx.md5(a[i]) ~= esperada then return false end
    end
    return true
  end
  if pl.name == "post-function" then
    if not global or clave_ajena(pl, SOLO) or type(pl.config) ~= "table" or clave_ajena(pl.config, HUELLAS_POST_FUNCTION) then
      return false
    end
    for fase, huella in pairs(HUELLAS_POST_FUNCTION) do
      local f = pl.config[fase]
      if type(f) ~= "table" or clave_ajena(f, { [1] = true }) or type(f[1]) ~= "string" or ngx.md5(f[1]) ~= huella then
        return false
      end
    end
    return true
  end
  return false
end

local function fuera_de_la_lista_blanca(c, del_borde)
  local k = clave_ajena(c, CLAVES_CONFIG)
  if k then return "config", "declara '" .. k .. "' (fuera de la lista blanca de entidades)" end
  for _, u in ipairs(ausente(c.upstreams) and {} or c.upstreams) do
    local motivo = upstream_fuera(u)
    if motivo then return u.name, motivo end
  end
  local motivo = globales_fuera(c.plugins)
  if motivo then return "config (plugins globales)", motivo end
  local function plugins_de(t, donde, global, en_terminadora)
    if type(t) ~= "table" then return donde, "con forma desconocida" end
    if presente(t.plugins) and type(t.plugins) ~= "table" then return donde, "plugins con forma desconocida" end
    for _, pl in ipairs(type(t.plugins) == "table" and t.plugins or {}) do
      if not plugin_admitido(pl, global, en_terminadora) then
        local salida = not global and type(pl) == "table" and salida_no_global_fuera(pl)
        if salida then return donde, "lleva " .. salida .. " (un destino de salida de Kong fuera de lo que emite el generador)" end
        return donde, "lleva el plugin '" .. tostring(type(pl) == "table" and pl.name)
          .. "' en una forma que el generador no emite (puede fijar el camino al upstream)"
      end
    end
    return nil
  end
  local function route(r, en_service)
    local nombre = tostring(type(r) == "table" and r.name or "sin nombre")
    local clave = clave_ajena(r, CLAVES_ROUTE)
    if clave then return nombre, "declara '" .. clave .. "' (fuera de la lista blanca de la route)" end
    if en_service or presente(r.service) then
      if r.strip_path ~= false then return nombre, "reenvia sin strip_path: false" end
      if type(r.paths) ~= "table" or #r.paths == 0 then return nombre, "reenvia sin paths" end
      for _, p in ipairs(r.paths) do
        if not camino_es_el_sufijo(p) then
          return nombre, "reenvia con un path que no es ~/api/v1(?<camino>...)$ cerrado: " .. tostring(p)
        end
      end
    end
    return plugins_de(r, nombre, false, del_borde[r] == true)
  end
  for _, s in ipairs(type(c.services) == "table" and c.services or {}) do
    local nombre = tostring(type(s) == "table" and s.name or "sin nombre")
    local clave = clave_ajena(s, CLAVES_SERVICE)
    if clave then return nombre, "declara '" .. clave .. "' (fuera de la lista blanca del service: fija el camino)" end
    local donde, motivo = plugins_de(s, nombre, false, false)
    if donde then return donde, motivo end
    for _, r in ipairs(type(s.routes) == "table" and s.routes or {}) do
      donde, motivo = route(r, true)
      if donde then return donde, motivo end
    end
  end
  for _, r in ipairs(type(c.routes) == "table" and c.routes or {}) do
    local donde, motivo = route(r, false)
    if donde then return donde, motivo end
  end
  for _, u in ipairs(type(c.consumers) == "table" and c.consumers or {}) do
    local donde, motivo = plugins_de(u, tostring(type(u) == "table" and u.username or "consumer"), false, false)
    if donde then return donde, motivo end
  end
  return plugins_de(c, "config (plugins globales)", true, false)
end

local function alcanza_ruta_de_test(c)
  local donde_forma, por_que_forma = forma_invalida(c) -- (e): antes que nada, la guardia ve lo mismo que Kong
  if donde_forma then return donde_forma, por_que_forma end
  local del_borde = {}
  for _, r in ipairs(type(c.routes) == "table" and c.routes or {}) do
    if terminadora(r) then del_borde[r] = true end
  end

  local fuera, por_que = fuera_de_la_lista_blanca(c, del_borde)
  if fuera then return fuera, por_que end

  -- (a) Texto: fuera de las routes del borde que cortan, ninguna cadena (clave o valor) lleva la
  --     marca de una ruta solo-TEST. Cubre un service con `path: /qr/simulador`, un
  --     request-transformer que reescribe ahi, etc.
  --     Ronda 4 (Z1, Z2, R10-16): cada cadena se mira cruda y en cada paso de decodificar %XX, hasta un punto fijo
  --     (`s%69mul`, `s%2569mul`...): el upstream (Tomcat) decodifica el camino antes de rutearlo.
  local function con_marca(x)
    local paso = x
    while true do
      local minusculas = paso:lower()
      for _, ruta in ipairs(RUTAS_SOLO_TEST) do
        if minusculas:find(ruta.marca, 1, true) then return ruta.nombre end
      end
      local siguiente = paso:gsub("%%(%x%x)", function(h) return string.char(tonumber(h, 16)) end)
      if siguiente == paso then return nil end
      paso = siguiente
    end
  end
  local function recorrer(t, donde, visto)
    if visto[t] then return nil end
    visto[t] = true
    if del_borde[t] then return nil end
    for k, v in pairs(t) do
      for _, x in ipairs({ k, v }) do
        if type(x) == "string" then
          local nombre_ruta = con_marca(x)
          if nombre_ruta then return donde, nombre_ruta end
        end
      end
      if type(v) == "table" then
        local hallado, cual = recorrer(v, (type(v.name) == "string" and v.name) or donde, visto)
        if hallado then return hallado, cual end
      end
    end
    return nil
  end
  local hallado, cual = recorrer(c, "config", {})
  if hallado then return hallado, "nombra la ruta solo-TEST '" .. cual .. "'" end

  -- (b) Router, por sonda: cada sonda cae en alguna terminadora, y toda route no terminadora que la calce es
  --     solo-regex, sin mas atributos y con prioridad REAL estrictamente menor que la de la terminadora mas fuerte
  --     que la calza. Si no, alcanza.
  local terminadoras, otras = {}, {}
  for _, s in ipairs(c.services or {}) do
    for _, r in ipairs(s.routes or {}) do
      if type(r) == "table" then otras[#otras + 1] = r end
    end
  end
  for _, r in ipairs(c.routes or {}) do
    if type(r) == "table" then
      if del_borde[r] then terminadoras[#terminadoras + 1] = r else otras[#otras + 1] = r end
    end
  end
  local function prioridad_de(r) -- la de una terminadora: un solo grupo regex; sin calcular = la minima
    return prioridades(r)[1].prioridad or 0ULL
  end
  local function nombre(r) return tostring(r.name or "sin nombre") end
  -- tapa_minima[ruta]: la terminadora MAS DEBIL que calza alguna sonda de la ruta. No se sabe cual de ellas calza un
  -- request real dado (un UUID, por ejemplo), asi que se compara contra la peor.
  local tapa_minima = {}
  for _, ruta in ipairs(RUTAS_SOLO_TEST) do
    for _, sonda in ipairs(ruta.sondas) do
      local tapa = nil
      for _, t in ipairs(terminadoras) do
        for _, camino in ipairs(t.paths) do
          if calza(camino, sonda) then
            local p = prioridad_de(t)
            if tapa == nil or p > tapa then tapa = p end
            if tapa_minima[ruta] == nil or p < tapa_minima[ruta] then tapa_minima[ruta] = p end
          end
        end
      end
      for _, r in ipairs(otras) do
        local caminos = rutas_de(r)
        local calzo = caminos == nil
        for _, camino in ipairs(caminos or {}) do
          if calza(camino, sonda) then calzo = true end
        end
        if calzo then
          local solo_regex = caminos ~= nil and not con_atributos(r)
          for _, camino in ipairs(caminos or {}) do
            if type(camino) ~= "string" or camino:sub(1, 1) ~= "~" then solo_regex = false end
          end
          local debajo = tapa ~= nil
          for _, g in ipairs(prioridades(r)) do
            if g.prioridad == nil or not debajo or g.prioridad >= tapa then debajo = false end
          end
          if not (solo_regex and debajo) then
            return nombre(r), "calza " .. sonda .. " (ruta solo-TEST '" .. ruta.nombre
              .. "') sin una terminadora que la tape"
          end
        end
      end
    end
  end

  -- (c) Router, SIN sondas (H3.S2.M7, ronda 2: Y1, Y2, Y4, Y5). Las sondas son ejemplos: una regex puede esquivarlas
  --     (ids C/U, y los reales son UUID). Por eso toda route no terminadora, calce o no una sonda, queda con
  --     prioridad REAL estrictamente menor que la terminadora mas debil de cada ruta solo-TEST, o es demostrablemente
  --     ajena a todas (ajena()). Asi la terminadora gana siempre que su regex calce, que es lo que prueban las sondas.
  --     Ronda 4 (R10-08): el piso cuenta TODAS las terminadoras del borde, no solo las que calzan sondas; la de
  --     separadores codificados (`;`, `%2f`, `\`...) es la que corta `/aportes/..;/qr/simulador`. Y "ajena" por el
  --     primer segmento no alcanza por encima del piso: una route `/aportes(?:/.*)?` con hosts o methods le gana a la
  --     terminadora de separadores y le entrega al upstream `/aportes/..;/qr/simulador/...`, que un upstream que
  --     normaliza `..;/` resuelve a la ruta solo-TEST. Por encima del piso solo se admite la forma CERRADA del
  --     generador: segmentos literales o `[^/]+`, sin `.*` (no puede llevar segmentos de mas despues de un `..;`).
  local piso = nil -- la menor tapa entre las rutas solo-TEST y las terminadoras; sin terminadora que calce: 0 (todo)
  for _, ruta in ipairs(RUTAS_SOLO_TEST) do
    local p = tapa_minima[ruta] or 0ULL
    if piso == nil or p < piso then piso = p end
  end
  for _, t in ipairs(terminadoras) do
    local p = prioridad_de(t)
    if p < piso then piso = p end
  end
  for _, r in ipairs(otras) do
    for _, g in ipairs(prioridades(r)) do
      if (g.prioridad == nil or g.prioridad >= piso) and not ajena(g.caminos, true) then
        return nombre(r), "no queda por debajo de la terminadora del borde (prioridad real del router "
          .. (g.prioridad and tostring(g.prioridad):gsub("ULL$", "") or "incalculable") .. " >= "
          .. tostring(piso):gsub("ULL$", "") .. ") y no es demostrablemente ajena y cerrada a las rutas solo-TEST"
      end
    end
  end
  return nil
end

if not ENTORNOS_CON_RUTAS_DE_TEST[entorno] then
  local ruta, motivo = alcanza_ruta_de_test(cfg)
  if ruta then
    aviso("NO SE ARRANCA: el entorno '", entorno, "' no admite rutas solo-TEST y la config (",
      base, ") alcanza una: route/service '", ruta, "' ", motivo,
      ". Solo APORTAYA_ENTORNO=local o test las admiten (sin la variable cuenta como produccion);",
      " en produccion va la imagen de despliegue/kong/construir_produccion.sh (kong.desplegado.yml).")
    os.exit(4)
  end
end

-- CORS -----------------------------------------------------------------------------------
local crudos = os.getenv("APORTAYA_CORS_ORIGENES")
for _, plugin in ipairs(cfg.plugins or {}) do
  if plugin.name == "cors" then
    if crudos and crudos ~= "" then
      local origenes = {}
      for o in crudos:gmatch("[^,]+") do
        o = o:match("^%s*(.-)%s*$")
        if o == "*" then morir("APORTAYA_CORS_ORIGENES con '*': no se arranca con CORS abierto") end
        -- Como regex anclada, igual que generar_gateway.origen_cors: con un origen literal
        -- unico Kong le devuelve Access-Control-Allow-Origin a cualquiera.
        if o ~= "" then origenes[#origenes + 1] = "^" .. o:gsub("[%^%$%(%)%%%.%[%]%*%+%-%?{}|\\]", "\\%0") .. "$" end
      end
      plugin.config.origins = origenes
    end
    -- La misma guarda que tenia ConfiguracionCors (AMB-12), mas estricta: Kong trata una
    -- lista VACIA como `*` (cors/handler.lua), asi que sin origenes no se arranca en ningun
    -- entorno. `kong.yml` (local) ya trae http://localhost:4200.
    if #plugin.config.origins == 0 then
      morir("sin origenes de CORS en el entorno '", entorno, "': falta APORTAYA_CORS_ORIGENES")
    end
    for _, o in ipairs(plugin.config.origins) do
      if o == "*" then morir("origen de CORS '*' en el entorno '", entorno, "'") end
    end
  end
end

-- JWKS -----------------------------------------------------------------------------------
local function jwks()
  local uri = os.getenv("JWKS_URI")
  if not uri or uri == "" then return nil, "JWKS_URI no definida" end
  local cliente = http.new()
  cliente:set_timeout(2000)
  local res, err = cliente:request_uri(uri, { method = "GET" })
  if not res then return nil, err end
  if res.status ~= 200 then return nil, "HTTP " .. res.status end
  local cuerpo = cjson.decode(res.body)
  if type(cuerpo) ~= "table" or type(cuerpo.keys) ~= "table" then return nil, "JWKS sin 'keys'" end
  return cuerpo.keys
end

local limite = ngx.now() + espera
local claves, err = jwks()
while not claves and ngx.now() < limite do
  ngx.sleep(2)
  claves, err = jwks()
end

local secretos = {}
for _, jwk in ipairs(claves or {}) do
  if jwk.kty == "RSA" and jwk.kid and (jwk.alg == nil or jwk.alg == "RS256") then
    local publica = { kty = jwk.kty, n = jwk.n, e = jwk.e, kid = jwk.kid }
    local k, e = pkey.new(cjson.encode(publica), { format = "JWK" })
    if not k then morir("JWK invalida (kid ", jwk.kid, "): ", e) end
    secretos[#secretos + 1] = {
      key = jwk.kid,
      algorithm = "RS256",
      rsa_public_key = assert(k:tostring("public", "PEM")),
    }
  end
end

for _, consumidor in ipairs(cfg.consumers or {}) do
  if consumidor.username == "aportaya-identidad" and #secretos > 0 then
    consumidor.jwt_secrets = secretos
  end
end

local texto = assert(cjson.encode(cfg))
local destino = io.open(salida, "w") or morir("no se puede escribir ", salida)
destino:write(texto)
destino:close()

if #secretos == 0 then
  aviso("sin claves de identidad (", tostring(err), "): las routes protegidas responden 401 hasta la proxima sincronizacion")
  os.exit(3)
end

-- Huella de lo unico que cambia en caliente: las claves. cjson no serializa en orden
-- estable, asi que el texto (y el hash que Kong calcula) cambia en cada corrida aunque las
-- claves sean las mismas: sin esto Kong recargaba cada KONG_JWKS_INTERVALO (observado).
table.sort(secretos, function(a, b) return a.key < b.key end)
local partes = {}
for _, s in ipairs(secretos) do partes[#partes + 1] = s.key .. "\n" .. s.rsa_public_key end
local huella = ngx.md5(table.concat(partes, "\n"))
local ruta_huella = salida:match("^(.*)/[^/]*$") .. "/claves.huella"
local previa = io.open(ruta_huella, "r")
local aplicada = previa and previa:read("*a") or ""
if previa then previa:close() end

local function guardar_huella()
  local h = io.open(ruta_huella, "w")
  if h then h:write(huella) h:close() end
end

if modo ~= "recargar" then
  guardar_huella()
  os.exit(0)
end

if huella ~= aplicada then
  local cliente = http.new()
  cliente:set_timeout(5000)
  local res, e = cliente:request_uri("http://127.0.0.1:8001/config?check_hash=1", {
    method = "POST",
    body = cjson.encode({ config = texto }),
    headers = { ["Content-Type"] = "application/json" },
  })
  if not res then morir("POST /config: ", e) end
  if res.status == 201 or res.status == 200 then
    guardar_huella()
    aviso("configuracion recargada: ", #secretos, " clave(s) de identidad")
  elseif res.status ~= 304 then
    morir("POST /config respondio ", res.status)
  end
end
os.exit(0)
