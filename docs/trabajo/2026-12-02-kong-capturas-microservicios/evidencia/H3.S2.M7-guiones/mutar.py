"""mutar.py <repo> <id>: aplica UN mutante a inyectar.lua o rutas-solo-test.yml (falla si el texto no esta)."""
import sys, pathlib
repo, m = pathlib.Path(sys.argv[1]), sys.argv[2]
L, R = "despliegue/kong/inyectar.lua", "despliegue/kong/rutas-solo-test.yml"
M = {
 "M1-consumer-sin-alcance": [(L, "  id = true, created_at", "  consumer = true, id = true, created_at")],
 "M2-consumer_group-sin-alcance": [(L, "  id = true, created_at", "  consumer_group = true, id = true, created_at")],
 "M3-terminadora-dentro-de-un-service-vale": [
   (L, "    if terminadora(r) then del_borde[r] = true end\n  end\n",
       "    if terminadora(r) then del_borde[r] = true end\n  end\n  for _, s in ipairs(c.services or {}) do for _, r in ipairs(s.routes or {}) do if terminadora(r) then del_borde[r] = true end end end\n"),
   (L, "      if type(r) == \"table\" then otras[#otras + 1] = r end\n    end\n  end\n  for _, r in ipairs(c.routes or {}) do",
       "      if del_borde[r] then terminadoras[#terminadoras + 1] = r elseif type(r) == \"table\" then otras[#otras + 1] = r end\n    end\n  end\n  for _, r in ipairs(c.routes or {}) do")],
 "M4-sin-service-en-terminadora": [(L, " or con_atributos(r) or presente(r.service) then return false end", " or con_atributos(r) then return false end")],
 "M5-protocols-del-plugin-ignorado": [(L, "  if not http_y_https(pl.protocols) then return false end\n", "")],
 "M6-vp-fuera-de-la-lista": [(R, "  # #591 (CORR-A H2)", "rutas_retiradas:\n  # #591 (CORR-A H2)")],
 "M7-regex_priority-crudo": [(L, "    local ok, p = pcall(transformar.get_priority, copia)", "    local ok, p = true, tonumber(r.regex_priority) or 0")],
 "M8-sin-chequeo-sin-sondas": [(L, "      if (g.prioridad == nil or g.prioridad >= piso) and not ajena(g.caminos) then", "      if false then")],
 "M9-ajena-sin-mirar-el-primer-segmento": [(L, "    if PRIMEROS[(m[1]:gsub(", "    if false and PRIMEROS[(m[1]:gsub(")],
 "M10-sin-sondas-con-uuid": [(R, "      - /api/v1/qr/simulador/pagos/7d1c2e4a-0000-4000-8000-00000000abcd\n", ""),
                             (R, "      - /api/v1/cuentas-bancarias/7d1c2e4a-0000-4000-8000-00000000abcd/verificacion-de-prueba\n", "")],
}
for f, a, b in M[m]:
    p = repo / f; s = p.read_text()
    assert s.count(a) == 1, (m, a); p.write_text(s.replace(a, b))
print("\n".join(sorted({f for f, _, _ in M[m]})))
