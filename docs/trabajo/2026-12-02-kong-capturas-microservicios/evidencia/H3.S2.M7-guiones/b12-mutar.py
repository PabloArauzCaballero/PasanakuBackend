"""b12-mutar.py <repo> <id>: aplica UN mutante de la lista blanca (ronda 3) a inyectar.lua (falla si el texto no esta)."""
import pathlib, sys

repo, m = pathlib.Path(sys.argv[1]), sys.argv[2]
L = "despliegue/kong/inyectar.lua"
M = {
 "N1-entidad-filter_chains-admitida": [("  consumers = true, plugins = true }", "  consumers = true, plugins = true, filter_chains = true }")],
 "N2-service-path-admitido": [("  routes = true, plugins = true }", "  routes = true, plugins = true, path = true }")],
 "N3-service-url-admitido": [("  routes = true, plugins = true }", "  routes = true, plugins = true, url = true }")],
 "N4-route-path_handling-admitido": [("  service = true, snis = true,", "  service = true, path_handling = true, snis = true,")],
 "N5-route-expression-admitida": [("  service = true, snis = true,", "  service = true, expression = true, snis = true,")],
 "N6-sin-strip_path-false": [('      if r.strip_path ~= false then return nombre, "reenvia sin strip_path: false" end\n', "")],
 "N7-camino_es_el_sufijo-siempre": [("local function camino_es_el_sufijo(p)\n", "local function camino_es_el_sufijo(p)\n  do return true end\n")],
 "N8-escape-siempre-admitido": [("local function escape_admitido(x)\n", "local function escape_admitido(x)\n  do return true end\n")],
 "N9-todo-(?-admitido": [("        else return false end -- (?<nombre>", "        else i = i + 2 end -- (?<nombre>")],
 "N10-sin-nivel-negativo": [("      if nivel < 0 then return false end\n", "")],
 "N11-rt-vacio-en-cualquier-route": [("    return en_terminadora and not presente(pl.config)", "    return not presente(pl.config)")],
 "N12-rt-global-sin-mirar-la-uri": [("        and not clave_ajena(cf.replace, { uri = true }) and cf.replace.uri == URI_GLOBAL",
                                       "        and not clave_ajena(cf.replace, { uri = true })")],
 "N13-rt-global-sin-mirar-el-alcance": [('  if pl.name == "request-transformer" then\n    if clave_ajena(pl, SOLO) then return false end\n',
                                          '  if pl.name == "request-transformer" then\n')],
 "N14-pre-function-sin-huella": [("    return ngx.md5(a[1]) == HUELLA_PRE_FUNCTION", "    return true")],
 "N15-pre-function-cualquier-fase": [("clave_ajena(pl.config, { access = true }) then", "false then")],
 "N16-plugin-desconocido-admitido": [("    return ngx.md5(a[1]) == HUELLA_PRE_FUNCTION\n  end\n  return false\nend",
                                       "    return ngx.md5(a[1]) == HUELLA_PRE_FUNCTION\n  end\n  return true\nend")],
 "N17-sin-plugins-de-consumers": [('    local donde, motivo = plugins_de(u, tostring(type(u) == "table" and u.username or "consumer"), false, false)\n',
                                    "    local donde, motivo = nil, nil\n")],
 "N18-sin-routes-de-primer-nivel": [("  for _, r in ipairs(type(c.routes) == \"table\" and c.routes or {}) do\n    local donde, motivo = route(r, false)\n",
                                      "  for _, r in ipairs({}) do\n    local donde, motivo = route(r, false)\n")],
 "N19-sin-plugins-globales": [('  return plugins_de(c, "config (plugins globales)", true, false)', "  return nil")],
 "N20-sin-lista-blanca": [("  if fuera then return fuera, por_que end\n", "")],
}
for a, b in M[m]:
    p = repo / L; s = p.read_text()
    assert s.count(a) == 1, (m, a); p.write_text(s.replace(a, b))
print(L)
