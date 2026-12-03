#!/usr/bin/env python3
"""Ronda 3 (REV-G2 punto 1) y ronda 4 (REV-G3 O-1): `_metodo_de_enum` resuelve el enum del TIPO DEL RECEPTOR. Fuentes Java SINTETICAS
(en un directorio temporal, nada del producto), tres niveles: correcto, limite, invalido. Sale 1 si algun caso falla."""
import importlib.util, pathlib, sys, tempfile, textwrap

R = pathlib.Path(__file__).resolve().parents[4]
spec = importlib.util.spec_from_file_location("re_", R / "scripts/registrar_esquemas.py")
mod = importlib.util.module_from_spec(spec); spec.loader.exec_module(mod)

ENUM_A = 'public record HechoA(Accion accion) { public enum Accion { UNO("svc.a_uno"), DOS("svc.a_dos");\n private final String t; Accion(String t){this.t=t;} public String tipoDeEvento(){return t;} } }'
ENUM_B = 'public class EmisorB { public enum Accion { TRES("svc.b_tres");\n private final String t; Accion(String t){this.t=t;} public String tipoDeEvento(){return t;} }\n'

CASOS = {
    # correcto: local calificado `HechoA.Accion`, y parametro no calificado del enum anidado en el propio archivo
    "correcto": ({"HechoA": ENUM_A,
                  "EmisorA": 'class EmisorA { void f(HechoA h){ HechoA.Accion accion = h.accion();\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }',
                  "EmisorB": ENUM_B + ' void g(Accion accion){\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }'},
                 {"EmisorA.java:2": {"svc.a_uno", "svc.a_dos"}, "EmisorB.java:4": {"svc.b_tres"}}, set()),
    # limite: el receptor es un CAMPO, con import del enum anidado de otro archivo
    "limite": ({"HechoA": ENUM_A, "EmisorB": ENUM_B + "}",
                "EmisorC": 'import bo.x.HechoA.Accion;\nclass EmisorC { private final Accion accion = null; void h(){\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }'},
               {"EmisorC.java:3": {"svc.a_uno", "svc.a_dos"}}, set()),
    # invalido: `Accion` sin calificar ni import con dos candidatos, y `var` -> DESCARTE, nunca la union
    "invalido": ({"HechoA": ENUM_A, "EmisorB": ENUM_B + "}",
                  "EmisorD": 'class EmisorD { void i(Accion accion){\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); }\n void j(HechoA h){ var accion = h.accion();\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }'},
                 {}, {"EmisorD.java:2", "EmisorD.java:4"}),
    # limite (ronda 4, REV-G3 O-1): `import bo.x.HechoA.Accion;` + `Accion.java` top-level en el MISMO paquete. En Java
    # el import de tipo simple tapa al tipo del paquete (JLS 6.4.1): tiene que dar el enum importado, no el top-level.
    "import_tapa_toplevel": ({"HechoA": ENUM_A,
                              "Accion": 'public enum Accion { CUATRO("svc.top_cuatro");\n private final String t; Accion(String t){this.t=t;} public String tipoDeEvento(){return t;} }',
                              "EmisorE": 'import bo.x.HechoA.Accion;\nclass EmisorE { void k(Accion accion){\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }',
                              "EmisorF": 'class EmisorF { void m(Accion accion){\n new EventoDominio(accion.tipoDeEvento(), "x", id, Map.of(), c); } }'},
                             {"EmisorE.java:3": {"svc.a_uno", "svc.a_dos"}, "EmisorF.java:2": {"svc.top_cuatro"}}, set()),
}

fallos = 0
for nivel, (archivos, esperado, descartes_esperados) in CASOS.items():
    with tempfile.TemporaryDirectory() as d:
        mod.R = pathlib.Path(d)
        base = mod.R / "servicios/svc/src/main/java/bo/x"; base.mkdir(parents=True)
        for nombre, texto in archivos.items():
            (base / f"{nombre}.java").write_text(texto)
        res, desc, _ = mod.sitios([mod._Fuente(a) for a in sorted(base.glob("*.java"))])
        obtenido = {s["cita"].split("/")[-1]: {t for t, _ in s["tipos"]} for s in res}
        descartes = {x["cita"].split("/")[-1] for x in desc}
        ok = obtenido == esperado and descartes == descartes_esperados
        fallos += not ok
        print(f"{'PASS' if ok else 'FAIL'} {nivel}: resueltos={ {k: sorted(v) for k, v in sorted(obtenido.items())} } descartes={sorted(descartes)}")
        for x in desc:
            print(f"     DESCARTE {x['cita'].split('/')[-1]}: {x['motivo']}")
print(f"casos={len(CASOS)} fallos={fallos}")
sys.exit(1 if fallos else 0)
