-- Completa la configuracion declarativa de Kong con lo que NO se versiona (ADR-060 §5 y §8):
--   * la clave publica de `identidad` (JWKS_URI) como jwt_secrets del consumer `aportaya-identidad`;
--   * los origenes de CORS del entorno desplegado (APORTAYA_CORS_ORIGENES).
--
--   resty inyectar.lua <base.yml> <salida.json> <segundos-de-espera> [recargar]
--
-- Salida: 0 = con al menos una clave · 3 = sin claves (Kong arranca igual y TODA route
-- protegida responde 401: fail closed) · 2 = configuracion invalida (no se arranca) ·
-- 4 = la config alcanza la pasarela simulada fuera de `local`/`test` (no se arranca: guardia de abajo).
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

-- Guardia de la pasarela simulada (H3.S2.M6, ronda 8) ------------------------------------
-- No depende de COMO se construyo la imagen (Makefile, compose, bake, `-f -`, una variable...):
-- mira la config que este Kong va a servir. Fuera de `local` y `test`, si alguna route que
-- reenvia a un service alcanza /qr/simulador, el contenedor NO arranca (exit 4). La falta de
-- APORTAYA_ENTORNO (o vacia) cuenta como PRODUCCION: un despliegue que la olvida falla cerrado.
local entorno = os.getenv("APORTAYA_ENTORNO")
if entorno == nil or entorno == "" then entorno = "produccion" end
local ENTORNOS_CON_SIMULADOR = { ["local"] = true, test = true }

-- Route que solo corta: request-termination activo, sin `trigger`, con estado >= 400, y nada
-- mas que paths regex (sin methods/hosts/headers/snis, que le ganarian en prioridad a otra).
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

local function terminadora(r)
  if type(r) ~= "table" or con_atributos(r) then return false end
  if presente(r.protocols) then
    if type(r.protocols) ~= "table" then return false end
    local p = {}
    for _, x in ipairs(r.protocols) do p[x] = true end
    if not (p.http and p.https) then return false end
  end
  if type(r.paths) ~= "table" or #r.paths == 0 then return false end
  for _, camino in ipairs(r.paths) do
    if type(camino) ~= "string" or camino:sub(1, 1) ~= "~" then return false end
  end
  for _, pl in ipairs(r.plugins or {}) do
    local c = type(pl) == "table" and type(pl.config) == "table" and pl.config or {}
    if type(pl) == "table" and pl.name == "request-termination" and pl.enabled ~= false
        and not presente(c.trigger) and c.echo ~= true
        and (c.status_code == nil or (tonumber(c.status_code) or 0) >= 400) then
      return true
    end
  end
  return false
end

-- Sondas: caminos ya normalizados como los ve el router de Kong.
local SONDAS = {
  "/api/v1/qr/simulador", "/api/v1/qr/simulador/",
  "/api/v1/qr/simulador/pagos/U", "/api/v1/qr/simulador/pagos/U/aviso",
  "/api/v1/qr/simulador/avisos-de-pago",
  "/api/v1/qr/simulador/grupos/G/pagos", "/api/v1/qr/simulador/grupos/G/avisos-de-pago",
  "/api/v1/QR/Simulador/pagos/U", "/api/v1/qr//simulador/pagos/U", "/api/v1/qr%2Fsimulador/pagos/U",
}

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

local function alcanza_simulador(c)
  -- (a) Texto: fuera de las routes terminadoras, ninguna cadena (clave o valor) nombra el simulador.
  --     Cubre un service con `path: /qr/simulador`, un request-transformer que reescribe ahi, etc.
  local function recorrer(t, donde, visto)
    if visto[t] then return nil end
    visto[t] = true
    if terminadora(t) then return nil end
    for k, v in pairs(t) do
      for _, x in ipairs({ k, v }) do
        if type(x) == "string" and x:lower():find("simul", 1, true) then
          return donde
        end
      end
      if type(v) == "table" then
        local hallado = recorrer(v, (type(v.name) == "string" and v.name) or donde, visto)
        if hallado then return hallado end
      end
    end
    return nil
  end
  local hallado = recorrer(c, "config", {})
  if hallado then return hallado, "nombra el simulador" end

  -- (b) Router: toda route no terminadora que calce una sonda tiene que quedar tapada por una
  --     terminadora que tambien la calce, con regex_priority ESTRICTAMENTE mayor, y ser ella
  --     misma solo-regex y sin mas atributos (si no, Kong podria preferirla). Si no, alcanza.
  local terminadoras, otras = {}, {}
  local function clasificar(r)
    if terminadora(r) then terminadoras[#terminadoras + 1] = r else otras[#otras + 1] = r end
  end
  for _, s in ipairs(c.services or {}) do
    for _, r in ipairs(s.routes or {}) do
      if type(r) == "table" then clasificar(r) end
    end
  end
  for _, r in ipairs(c.routes or {}) do
    if type(r) == "table" then clasificar(r) end
  end
  for _, sonda in ipairs(SONDAS) do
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
          return tostring(r.name or "sin nombre"), "calza " .. sonda .. " sin una terminadora que la tape"
        end
      end
    end
  end
  return nil
end

if not ENTORNOS_CON_SIMULADOR[entorno] then
  local ruta, motivo = alcanza_simulador(cfg)
  if ruta then
    aviso("NO SE ARRANCA: el entorno '", entorno, "' no admite la pasarela simulada y la config (",
      base, ") la alcanza: route/service '", ruta, "' ", motivo,
      ". Solo APORTAYA_ENTORNO=local o test la admiten (sin la variable cuenta como produccion);",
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
