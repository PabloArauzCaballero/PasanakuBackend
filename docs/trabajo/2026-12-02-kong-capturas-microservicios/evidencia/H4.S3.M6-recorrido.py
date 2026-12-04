#!/usr/bin/env python3
"""H4.S3.M6 · alta CU-01 de punta a punta via Kong con identidad + kyc, hasta la cuenta habilitada (EJEC-F6).

    bash .../evidencia/H4.S3.M6-stack.sh                      # stack real arriba (identidad, kyc, Kong, Kafka, PostgreSQL)
    CICLO_SECRETOS=/tmp/kyc_m6/secretos CICLO_PYLIB=/tmp/kyc_m6/pylib \
      python3 .../evidencia/H4.S3.M6-recorrido.py --evidencia <dir>

Reusa los ayudantes de scripts/ciclo_central_recorrido.py (no los copia): el doble del BUZON (el OTP del alta se recupera
del HMAC con la pimienta LOCAL), los operadores sinteticos con TOTP real, la sesion, el enmascarado de datos personales.
Habla SOLO con Kong (http://127.0.0.1/api/v1). Lo que lee de la base es solo lectura, para comprobar.

Pasos: sesion del operador -> pedir y confirmar OTP -> alta (identidad registra el documento en kyc, AMB-F11) -> fotos
(kyc) -> estado con el token de alta (kyc) -> cola del backoffice (kyc -> identidad por titulares, AMB-F10) -> aprobacion
(kyc) -> evento kyc.verificacion_resuelta por Kafka -> identidad activa la cuenta -> la persona inicia sesion.
"""

from __future__ import annotations

import argparse
import datetime as dt
import pathlib
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as R  # noqa: E402


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--evidencia", type=pathlib.Path, required=True)
    a = ap.parse_args()
    a.evidencia.mkdir(parents=True, exist_ok=True)
    marca = dt.datetime.now().strftime("%Y%m%d-%H%M%S")
    R.B = B = R.Bitacora(a.evidencia.resolve() / f"H4.S3.M6-recorrido-{marca}.txt")
    B.linea(f"# H4.S3.M6 · alta CU-01 de punta a punta via Kong · {marca} · {R.BASE_URL}")
    B.linea("## preparacion (clave_dev.py + operadores sinteticos con TOTP)")
    prep = R.preparar()

    B.linea("\n## 1 · sesion del operador del portal de riesgo (identidad, via Kong)")
    tel_cum, sem_cum = prep["ops"]["cumplimiento"]
    tok_cum, operador = R.ingresar(tel_cum, prep["clave"], prep["huella"], sem_cum, etiqueta="sesion OFICIAL_CUMPLIMIENTO")
    R.CTX["tok_cum"] = tok_cum

    B.linea("\n## 2 · alta CU-01 (identidad; el documento lo registra kyc en sincronico, AMB-F11)")
    n = R.alta(prep, "M6")
    uid, ver = n["uid"], n["ver"]
    cuenta = R.uno(f"SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = '{uid}'")
    docs = R.uno(f"SELECT count(*) FROM kyc.documento_identidad WHERE usuario_id = '{uid}'")
    est_ver = R.uno(f"SELECT estado FROM kyc.verificacion_kyc WHERE id = '{ver}'")
    B.linea(f"  base: usuario(estado/nivel_kyc)={cuenta}")
    B.linea(f"  base: kyc.documento_identidad del alta = {docs} · kyc.verificacion_kyc(estado) = {est_ver}")

    B.linea("\n## 3 · fotos del expediente (kyc, token de alta)")
    R.subir_fotos(n)
    est = R.http("GET", f"/usuarios/{uid}/verificacion", cabeceras=n["cab"], etiqueta="estado KYC con el token de alta")

    B.linea("\n## 4 · backoffice: cola, foto y aprobacion (kyc)")
    cola = R.http("GET", "/identidad/verificaciones?estado=EN_REVISION", token=tok_cum, etiqueta="cola del portal de riesgo")
    foto = R.http("GET", f"/identidad/verificaciones/{ver}/fotos/ANVERSO/contenido", token=tok_cum, texto=True,
                  etiqueta="bytes de la foto ANVERSO")
    ok = R.aprobar(n)
    decidida = R.sql(f"SELECT estado, revisada_por IS NOT NULL FROM kyc.verificacion_kyc WHERE id = '{ver}'")
    B.linea(f"  base: kyc.verificacion_kyc(estado, revisada_por) = {decidida}")
    outbox = R.esperar(f"SELECT string_agg(tipo || ':' || estado || ':' || (publicado_en IS NOT NULL), ',') "
                       f"FROM kyc.evento_dominio WHERE agregado_id = '{ver}'",
                       condicion=lambda v: v is not None and "verificacion_resuelta" in v and ":true" in v.split("resuelta")[-1],
                       tope_s=60)
    B.linea(f"  base: outbox kyc.evento_dominio(tipo:estado:publicado) = {outbox}")

    B.linea("\n## 5 · Kafka: identidad consume kyc.verificacion_resuelta y habilita la cuenta (espera por condicion)")
    activo = R.esperar(f"SELECT estado || '/' || nivel_kyc FROM identidad.usuario WHERE id = '{uid}'",
                       condicion=lambda v: v is not None and v.startswith("ACTIVO"), tope_s=90)
    B.linea(f"  base: usuario(estado/nivel_kyc) = {activo}")
    consumidos = R.sql(f"SELECT c.consumidor, count(*) FROM identidad.evento_consumido c "
                       f"JOIN kyc.evento_dominio e ON e.id = c.id_evento WHERE e.agregado_id = '{ver}' GROUP BY 1")
    B.linea(f"  base: identidad.evento_consumido del aviso (consumidor, veces) = {consumidos}")

    B.linea("\n## 6 · la persona entra con su cuenta habilitada (identidad, via Kong)")
    try:
        _, sub = R.ingresar(n["tel"], prep["clave"], prep["huella"], etiqueta="sesion de la persona dada de alta")
        login = f"200 sub={sub[:8]}…"
    except RuntimeError as e:
        login = f"sin sesion: {str(e)[:160]}"
    B.linea(f"  {login}")

    B.linea("\n## 7 · rastro de lectura (90.2.7) del expediente de la persona")
    for fila in R.sql(f"""SELECT CASE WHEN usuario_consultor_id = '{uid}' THEN 'la persona'
                                      WHEN usuario_consultor_id = '{operador}' THEN 'el operador' ELSE 'otro' END,
                                 tipo_dato, operacion, justificacion
                            FROM comun.registro_acceso_datos WHERE usuario_afectado_id = '{uid}' ORDER BY fecha_hora"""):
        B.linea(f"  {' | '.join(fila)}")

    criterios = {
        "alta con usuarioId y verificacion": bool(uid and ver),
        "estado EN_REVISION": est.estado == 200 and est.get("estado") == "EN_REVISION",
        "cola 200 con el expediente": cola.estado == 200 and ver in str(cola.cuerpo),
        "foto 200": foto.estado == 200,
        "aprobar 200 APROBADA": ok.estado == 200 and ok.get("estado") == "APROBADA",
        "cuenta ACTIVO por Kafka": bool(activo and activo.startswith("ACTIVO")),
    }
    for c, v in criterios.items():
        B.linea(f"  [{'PASS' if v else 'FAIL'}] {c}")
    todo = all(criterios.values())
    B.veredicto("M6", "PASS" if todo else "FAIL",
                f"cola={cola.estado} foto={foto.estado} aprobar={ok.estado} {ok.get('estado') if ok.estado == 200 else ok.cuerpo} "
                f"cuenta={activo} login={login}")
    B.linea(f"\nevidencia: {B.ruta}")
    return 0 if todo else 1


if __name__ == "__main__":
    sys.exit(main())
