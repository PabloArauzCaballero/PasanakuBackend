#!/usr/bin/env python3
"""Traspasar un cupo con el grupo en curso y el reglamento firmado, con la funcion apagada (como en TEST)."""
import pathlib

from base import c, ver, cierto, fin, nueva


class Bitacora(c.Bitacora):
    def linea(self, texto=""):
        with self.ruta.open("a") as f:
            f.write(texto + "\n")

    def veredicto(self, paso, estado, detalle, firma=None):
        print(f"PASO {paso}: {estado} {detalle[:300]}", flush=True)


c.B = Bitacora(pathlib.Path("evidencia-matriz/traspaso-pasos.txt").resolve())
prep = c.preparar()
for paso in (c.paso1_alta_y_kyc, c.paso2_organizador_y_grupo, c.paso3_participantes, c.paso4_inicio):
    paso(prep)

gid = c.CTX["grupo"]
(_, tk1, u1), (_, _tk2, u2) = c.CTX["miembros"][1:3]
cupo = c.uno(f"SELECT k.id FROM grupos.cupo k JOIN grupos.participante p ON p.id=k.participante_id "
             f"WHERE k.grupo_id='{gid}' AND p.usuario_id='{u1}'")
estado = c.uno(f"SELECT estado FROM grupos.grupo WHERE id='{gid}'")
cierto("el grupo ya inicio y quien prueba tiene cupo", estado != "ABIERTO_A_INSCRIPCION" and bool(cupo), estado)
texto = "Traspaso sintetico de un cupo para la matriz de lo mostrado"
for tipo, codigo in (("TRASPASO_CUPO", "AP-CU63-09"), ("DISOLUCION", "AP-CU63-07")):
    cuerpo = {"grupoId": gid, "tipo": tipo, "descripcion": texto}
    if tipo == "TRASPASO_CUPO":
        cuerpo.update(referenciaAfectadaId=cupo, usuarioEntranteId=u2)
    ver(f"proponer {tipo} estando apagado", c.http("POST", "/acuerdos", tk1, cuerpo, idem=True), 422, codigo)
ver("traspasar por fuera de la app", c.http("POST", f"/grupos/{gid}/cupos/{cupo}/traspasos", tk1,
                                             {"usuarioEntranteId": u2, "motivo": texto}, idem=True), 422, "AP-CU64-08")
cierto("no quedo ningun traspaso", c.uno("SELECT count(*) FROM grupos.traspaso_cupo t JOIN grupos.cupo k "
                                         f"ON k.id=t.cupo_id WHERE k.grupo_id='{gid}'") == "0")
cierto("no quedo ningun acuerdo", c.uno(f"SELECT count(*) FROM grupos.acuerdo_grupo WHERE grupo_id='{gid}'") == "0")
fin()
