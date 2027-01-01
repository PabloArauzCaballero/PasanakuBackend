#!/usr/bin/env python3
"""Grupos SINTÉTICOS para el modo `grupo` del emulador. Corre después de `preparar.py datos <carpeta>`.

    grupos.py <carpeta>   # QR de invitación para quien prueba y el código de un grupo ya completo

Crear un grupo no lo abre: nace BORRADOR y pasa solo a ABIERTO_A_INSCRIPCION cuando `tarifas` le congela el precio
(CU-20). Antes de eso invitar responde AP-CU69-17, así que primero se espera ese estado.
"""
import datetime, json, pathlib, subprocess, sys, time

from preparar import QUIEN_COBRA, QUIEN_PAGA, exigir, http, ingresar, png

OTRAS = ("+59171000005", "+59171000006")


def sql(consulta):
    return subprocess.run(["docker", "exec", "-e", "PGPASSWORD=pasanaku", "aportaya-postgres", "psql", "-U",
                           "pasanaku", "-d", "pasanaku", "-tAc", consulta], check=True, capture_output=True,
                          text=True).stdout.strip()


def abrir(token, nombre, cupos):
    inicio = (datetime.date.today() + datetime.timedelta(days=7)).isoformat()
    gid = exigir(f"crear «{nombre}»", http("POST", "/grupos", token, {
        "nombre": nombre, "montoAporte": {"monto": "100.00", "moneda": "BOB"}, "periodicidad": "SEMANAL",
        "cupos": cupos, "diaCobro": 5, "fechaDeInicio": inicio}, idem=True))["grupoId"]
    estado = ""
    for _ in range(90):
        estado = sql(f"SELECT estado FROM grupos.grupo WHERE id = '{gid}'")
        if estado == "ABIERTO_A_INSCRIPCION":
            print(f"PREPARAR|OK|«{nombre}»: {estado}")
            return gid
        time.sleep(1)
    sys.exit(f"PREPARAR|FALLA|«{nombre}» quedó en {estado} tras 90 s")


def firmar(token, gid):
    det = exigir("detalle del grupo", http("GET", f"/grupos/{gid}/detalle", token))
    huella = (det.get("reglamento") or {}).get("hash")
    exigir("firma del reglamento", http("POST", f"/grupos/{gid}/reglamento/firma", token,
                                        {"hashReglamento": huella, "aceptaReglamento": True}))


def main(carpeta):
    s = json.loads((carpeta / "sesion.json").read_text())
    organiza = ingresar(QUIEN_COBRA, s["clave"], s["huella"])
    invitado = ingresar(QUIEN_PAGA, s["clave"], s["huella"])

    gid = abrir(organiza, "Pasanaku de prueba emulador", 4)
    enlace = exigir("invitar a quien prueba", http("POST", f"/grupos/{gid}/invitaciones", organiza,
                    {"telefonoInvitado": QUIEN_PAGA, "canal": "ENLACE"}, idem=True))["enlace"]
    print(f"PREPARAR|OK|invitación emitida, esquema «{enlace.split(':')[0]}»")
    if not enlace.startswith("aportaya:"):
        enlace = "aportaya://unirse/" + enlace.rstrip("/").split("/")[-1]
    png(enlace, carpeta / "qr-invitacion.png")

    lleno = abrir(organiza, "Pasanaku lleno emulador", 3)
    firmar(organiza, lleno)
    codigo = exigir("enlace del grupo", http("POST", f"/grupos/{lleno}/enlace-del-grupo", organiza))["codigo"]
    for tel in OTRAS:
        otra = ingresar(tel, s["clave"], s["huella"])
        solicitud = exigir("pedir unirse", http("POST", "/grupos/enlace-del-grupo/solicitudes", otra,
                           {"codigo": codigo, "mensaje": "Quiero participar"}))["solicitudId"]
        exigir("aceptar", http("POST", f"/grupos/solicitudes/{solicitud}/decision", organiza,
                               {"decision": "ACEPTAR"}, idem=True))
        firmar(otra, lleno)
    visto = exigir("ver el enlace", http("POST", "/grupos/enlace-del-grupo/consultar", invitado, {"codigo": codigo}))
    print(f"PREPARAR|CUPOS-LIBRES|{visto.get('cuposLibres')}")
    if visto.get("cuposLibres") != 0:
        sys.exit("PREPARAR|FALLA|el grupo de la prueba no quedó completo")
    (carpeta / "codigo-lleno").write_text(codigo)


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
