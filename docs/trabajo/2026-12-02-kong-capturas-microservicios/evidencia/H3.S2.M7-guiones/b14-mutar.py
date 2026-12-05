"""b14-mutar.py <repo> <id>: aplica UN mutante de la ronda 4 a inyectar.lua (falla si el texto no esta). Imprime el archivo."""
import pathlib, sys

repo, m = pathlib.Path(sys.argv[1]), sys.argv[2]
L = "despliegue/kong/inyectar.lua"
M = {
 # (a) marca decodificada
 "Q1-sin-decodificar": [("      local siguiente = paso:gsub(", "      do return nil end\n      local siguiente = paso:gsub(")],
 "Q2-decodifica-una-sola-vez": [("      if siguiente == paso then return nil end\n",
                                  "      if siguiente == paso or paso ~= x then return nil end\n")],
 # (f) upstreams
 "Q3-sin-upstreams": [("    local motivo = upstream_fuera(u)\n", "    local motivo = nil\n")],
 "Q4-healthcheck-sin-mirar-http_path": [("      if h.active.http_path ~= HTTP_PATH_SALUD then", "      if false then")],
 "Q5-target-con-camino-admitido": [('    if not t.target:match("^[%w%.%-%[%]:]+$") then', "    if false then")],
 "Q6-claves-de-upstream-libres": [("  local clave = clave_ajena(u, CLAVES_UPSTREAM)\n", "  local clave = nil\n")],
 # (f) plugins globales
 "Q7-globales-sin-comparar": [("  local motivo = globales_fuera(c.plugins)\n", "  local motivo = nil\n")],
 "Q8-globales-sin-mirar-la-huella": [("    if huella(sin_origenes(pl)) ~= esperada then", "    if false then")],
 "Q9-globales-de-menos-admitidos": [('    if not vistos[nombre] then return "no lleva', '    if false then return "no lleva')],
 "Q10-globales-repetidos-admitidos": [('    if vistos[pl.name] then return "repite', '    if false then return "repite')],
 "Q11-cors-con-origins-en-la-huella": [('  if pl.name ~= "cors" or type(pl.config) ~= "table" then return pl end',
                                        '  do return pl end')],
 # (f) salidas fuera de global
 "Q12-otel-fuera-de-global-admitido": [('  if pl.name == "opentelemetry" then return "opentelemetry fuera', '  if false then return "opentelemetry fuera')],
 "Q13-redis-sin-comparar": [("    if not ausente(pl.config.redis) and huella(pl.config.redis) ~= HUELLA_REDIS then", "    if false then")],
 "Q14-redis_-admitido": [('      if type(k) == "string" and k:match("^redis_") and presente(v) then', "      if false then")],
 # (e) forma
 "Q15-sin-forma": [("  local donde_forma, por_que_forma = forma_invalida(c)", "  local donde_forma, por_que_forma = nil, nil")],
 "Q16-secuencia-sin-densidad": [("local function secuencia(t) -- claves exactamente 1..n, sin huecos\n  if type(t) ~= \"table\" then return false end\n",
                                 "local function secuencia(t) -- claves exactamente 1..n, sin huecos\n  do return type(t) == \"table\" end\n")],
 "Q17-sin-tipos-escalares": [("  return type(v) == t\nend", "  return true\nend")],
 # (c) piso y forma cerrada
 "Q18-piso-sin-todas-las-terminadoras": [("    if p < piso then piso = p end\n", "")],
 "Q19-ajena-abierta-por-encima-del-piso": [("and not ajena(g.caminos, true) then", "and not ajena(g.caminos) then")],
}
for viejo, nuevo in M[m]:
    p = repo / L
    t = p.read_text(encoding="utf-8")
    assert t.count(viejo) == 1, (m, viejo, t.count(viejo))
    p.write_text(t.replace(viejo, nuevo), encoding="utf-8")
print(L)
