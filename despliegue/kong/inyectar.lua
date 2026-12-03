-- Completa la configuracion declarativa de Kong con lo que NO se versiona (ADR-060 §5 y §8):
--   * la clave publica de `identidad` (JWKS_URI) como jwt_secrets del consumer `aportaya-identidad`;
--   * los origenes de CORS del entorno desplegado (APORTAYA_CORS_ORIGENES).
--
--   resty inyectar.lua <base.yml> <salida.json> <segundos-de-espera> [recargar]
--
-- Salida: 0 = con al menos una clave · 3 = sin claves (Kong arranca igual y TODA route
-- protegida responde 401: fail closed) · 2 = configuracion invalida (no se arranca).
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

-- CORS -----------------------------------------------------------------------------------
local entorno = os.getenv("APORTAYA_ENTORNO") or "local"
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
