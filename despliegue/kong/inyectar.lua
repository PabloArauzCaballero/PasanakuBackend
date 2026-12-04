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
        or type(r.sondas) ~= "table" or #r.sondas == 0 then
      morir("ruta solo-TEST sin nombre, marca o sondas en ", LISTA)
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

-- H3.S2.M7 (X15): campos de un plugin que NO le dan alcance (schema `plugins` de Kong 3.9.1:
-- kong/db/schema/entities/plugins.lua). Cualquier otro con valor -- `consumer`, `consumer_group`,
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

-- `de_borde`: la route esta en la lista `routes` de primer nivel. Una route que cuelga de un
-- service (o que nombra uno) no es terminadora aunque corte: en produccion las rutas solo-TEST
-- se cortan SOLO en el borde (H3.S2.M7, recomendacion de REV-B8).
local function terminadora(r, de_borde)
  if not de_borde or type(r) ~= "table" or con_atributos(r) or presente(r.service) then return false end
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

local function alcanza_ruta_de_test(c)
  local del_borde = {}
  for _, r in ipairs(type(c.routes) == "table" and c.routes or {}) do
    if terminadora(r, true) then del_borde[r] = true end
  end

  -- (a) Texto: fuera de las routes del borde que cortan, ninguna cadena (clave o valor) lleva la
  --     marca de una ruta solo-TEST. Cubre un service con `path: /qr/simulador`, un
  --     request-transformer que reescribe ahi, etc.
  local function recorrer(t, donde, visto)
    if visto[t] then return nil end
    visto[t] = true
    if del_borde[t] then return nil end
    for k, v in pairs(t) do
      for _, x in ipairs({ k, v }) do
        if type(x) == "string" then
          local minusculas = x:lower()
          for _, ruta in ipairs(RUTAS_SOLO_TEST) do
            if minusculas:find(ruta.marca, 1, true) then return donde, ruta.nombre end
          end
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

  -- (b) Router: toda route no terminadora que calce una sonda tiene que quedar tapada por una
  --     terminadora que tambien la calce, con regex_priority ESTRICTAMENTE mayor, y ser ella
  --     misma solo-regex y sin mas atributos (si no, Kong podria preferirla). Si no, alcanza.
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
  for _, ruta in ipairs(RUTAS_SOLO_TEST) do
    for _, sonda in ipairs(ruta.sondas) do
      local tapa = nil
      for _, t in ipairs(terminadoras) do
        for _, camino in ipairs(t.paths) do
          if calza(camino, sonda) then
            local p = tonumber(t.regex_priority) or 0
            if tapa == nil or p > tapa then tapa = p end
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
          local solo_regex = caminos ~= nil
          for _, camino in ipairs(caminos or {}) do
            if type(camino) ~= "string" or camino:sub(1, 1) ~= "~" then solo_regex = false end
          end
          if con_atributos(r) then solo_regex = false end
          if not (solo_regex and tapa ~= nil and tapa > (tonumber(r.regex_priority) or 0)) then
            return tostring(r.name or "sin nombre"), "calza " .. sonda .. " (ruta solo-TEST '" .. ruta.nombre
              .. "') sin una terminadora que la tape"
          end
        end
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
