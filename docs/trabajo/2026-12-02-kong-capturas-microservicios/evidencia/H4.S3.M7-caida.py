#!/usr/bin/env python3
"""H4.S3.M7 · caida de kyc DE VERDAD (docker stop aportaya-kyc): el login y el step-up siguen; la carga del expediente
responde un error del contrato, no un 500 (EJEC-F6).

    bash .../evidencia/H4.S3.M6-stack.sh        # stack real arriba
    CICLO_SECRETOS=/tmp/kyc_m6/secretos CICLO_PYLIB=/tmp/kyc_m6/pylib python3 .../evidencia/H4.S3.M7-caida.py --evidencia <dir>

Todo por Kong (http://127.0.0.1/api/v1). Reusa los ayudantes de scripts/ciclo_central_recorrido.py.
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import pathlib
import subprocess
import sys
import time
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as R  # noqa: E402

# La evidencia step-up es un JWT firmado: no va a la evidencia (regla 90.2.9).
R.CLAVES_SENSIBLES = (*R.CLAVES_SENSIBLES, "evidencia")


def docker(*args: str) -> str:
    p = subprocess.run(["docker", *args], capture_output=True, text=True)
    return (p.stdout + p.stderr).strip()


def totp_nuevo(semilla: str) -> str:
    """El TOTP del paso siguiente al ultimo usado por ese operador (no se acepta dos veces el mismo)."""
    marca = R.SECRETOS / ("paso-" + hashlib.sha256(semilla.encode()).hexdigest()[:12])
    ultimo = int(marca.read_text()) if marca.exists() else 0
    while int(time.time() // 30) <= ultimo:
        time.sleep(0.5)
    paso = int(time.time() // 30)
    marca.write_text(str(paso))
    return R.totp(semilla, paso)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--evidencia", type=pathlib.Path, required=True)
    a = ap.parse_args()
    a.evidencia.mkdir(parents=True, exist_ok=True)
    marca = dt.datetime.now().strftime("%Y%m%d-%H%M%S")
    R.B = B = R.Bitacora(a.evidencia.resolve() / f"H4.S3.M7-caida-{marca}.txt")
    B.linea(f"# H4.S3.M7 · caida de kyc · {marca} · {R.BASE_URL}")
    prep = R.preparar()
    uid = R.uno("SELECT usuario_id FROM kyc.verificacion_kyc ORDER BY iniciada_en DESC LIMIT 1") or str(uuid.uuid4())

    B.linea("\n## 0 · se APAGA kyc de verdad")
    B.linea(f"  $ docker stop aportaya-kyc -> {docker('stop', 'aportaya-kyc')}")
    B.linea(f"  $ docker inspect -f '{{{{.State.Status}}}}' aportaya-kyc -> {docker('inspect', '-f', '{{.State.Status}}', 'aportaya-kyc')}")

    B.linea("\n## 1 · login (identidad) con kyc apagado")
    login_p = login_o = None
    try:
        R.ingresar("+59171000002", prep["clave"], prep["huella"], etiqueta="login participante sembrada")
        login_p = 200
    except RuntimeError as e:
        B.linea(f"  login participante: {str(e)[:200]}")
    tel_cum, sem_cum = prep["ops"]["cumplimiento"]
    try:
        tok_op, _ = R.ingresar(tel_cum, prep["clave"], prep["huella"], sem_cum, etiqueta="login operador (TOTP)")
        login_o = 200
    except RuntimeError as e:
        tok_op = None
        B.linea(f"  login operador: {str(e)[:200]}")

    B.linea("\n## 2 · step-up (identidad) con kyc apagado: abrir desafio y presentar el TOTP")
    d = R.http("POST", "/sesiones/desafios", token=tok_op, cuerpo={"proposito": "ADMIN"}, idem=True, etiqueta="step-up: desafio")
    v = R.http("POST", f"/sesiones/desafios/{d.get('desafioId')}/verificacion", token=tok_op,
               cuerpo={"factor": {"tipo": "TOTP", "valor": totp_nuevo(sem_cum)}}, etiqueta="step-up: verificacion")

    B.linea("\n## 3 · lo que es de kyc, con kyc apagado (via Kong)")
    carga = R.http("POST", f"/usuarios/{uid}/documentos", idem=True, cabeceras={"Token-De-Alta": "sintetico"},
                   multipart=({"cara": "ANVERSO"}, ("anverso.png", R.png_sintetico(1), "image/png")),
                   etiqueta="carga del expediente (kyc apagado)")
    estado = R.http("GET", f"/usuarios/{uid}/verificacion", cabeceras={"Token-De-Alta": "sintetico"},
                    etiqueta="estado del expediente (kyc apagado)")

    B.linea("\n## 3b · alta CU-01 con kyc apagado (identidad le registra el documento a kyc en sincronico, AMB-F11)")
    try:
        R.alta(prep, "M7 kyc apagado")
        alta_estado = "completo (inesperado)"
    except R.Detener:
        alta_estado = "rechazada (el guion del recorrido la marca como «P1 FAIL»: es lo esperado con kyc apagado)"
    except Exception as e:  # noqa: BLE001 - se registra lo que respondio, no se oculta
        alta_estado = f"{type(e).__name__}: {str(e)[:160]}"
    B.linea(f"  alta: {alta_estado}")
    cuenta_sin_doc = R.uno("SELECT count(*) FROM identidad.usuario u WHERE u.fecha_registro > now() - interval '2 minutes' "
                           "AND NOT EXISTS (SELECT 1 FROM kyc.documento_identidad d WHERE d.usuario_id = u.id)")
    B.linea(f"  base: cuentas creadas en los ultimos 2 min SIN documento en kyc = {cuenta_sin_doc}")

    B.linea("\n## 4 · se PRENDE kyc otra vez y se mide que vuelve")
    B.linea(f"  $ docker start aportaya-kyc -> {docker('start', 'aportaya-kyc')}")
    fin, sano = time.time() + 180, ""
    while time.time() < fin:
        sano = docker("inspect", "-f", "{{.State.Health.Status}}", "aportaya-kyc")
        if sano == "healthy":
            break
        time.sleep(2)
    B.linea(f"  salud de kyc (docker): {sano}")
    # Kong la vuelve a usar cuando SU healthcheck activo la ve sana (5 s x 2 exitos, ADR-060): se espera por condicion.
    t0, vuelta = time.time(), None
    while time.time() - t0 < 180:
        vuelta = R.http("GET", f"/usuarios/{uid}/verificacion", cabeceras={"Token-De-Alta": "sintetico"},
                        etiqueta="sondeo: Kong vuelve a rutear a kyc")
        if vuelta.estado != 503:
            break
        time.sleep(2)
    B.linea(f"  Kong vuelve a rutear a kyc {round(time.time() - t0, 1)} s despues de que docker la ve sana")
    vuelta = R.http("POST", f"/usuarios/{uid}/documentos", idem=True, cabeceras={"Token-De-Alta": "sintetico"},
                    multipart=({"cara": "ANVERSO"}, ("anverso.png", R.png_sintetico(1), "image/png")),
                    etiqueta="carga del expediente con kyc de vuelta (token sintetico: 403 de kyc)")

    def controlado(r) -> bool:
        return r.estado != 500 and r.estado >= 400 and "trace" not in str(r.cuerpo).lower() \
            and "exception" not in str(r.cuerpo).lower()

    def con_codigo(r) -> bool:
        return isinstance(r.cuerpo, dict) and "codigo" in r.cuerpo

    criterios = {
        "login participante 200": login_p == 200,
        "login operador 200": login_o == 200,
        "step-up desafio 201": d.estado == 201,
        "step-up verificacion 200": v.estado == 200,
        "carga del expediente: error controlado, no 500 ni traza": controlado(carga),
        "estado del expediente: error controlado, no 500 ni traza": controlado(estado),
        "carga del expediente: cuerpo del contrato de errores {codigo,...}": con_codigo(carga),
        "alta con kyc apagado: no deja cuenta sin documento": cuenta_sin_doc == "0",
        "kyc de vuelta: responde kyc (403)": vuelta.estado == 403,
    }
    for c, ok in criterios.items():
        B.linea(f"  [{'PASS' if ok else 'FAIL'}] {c}")
    todo = all(criterios.values())
    B.veredicto("M7", "PASS" if todo else "FAIL",
                f"login={login_p}/{login_o} stepup={d.estado}/{v.estado} carga={carga.estado} {carga.get('codigo') if isinstance(carga.cuerpo, dict) else carga.cuerpo} "
                f"estado={estado.estado} vuelta={vuelta.estado}")
    B.linea(f"\nevidencia: {B.ruta}")
    return 0 if todo else 1


if __name__ == "__main__":
    sys.exit(main())
