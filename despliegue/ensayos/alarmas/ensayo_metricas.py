#!/usr/bin/env python3
"""Dispara y apaga las alarmas por metricas (ALR-09, 10, 12, 14, 15, 17, 24, 26, 29, 67, 69 y 83) con series inventadas, usando las consultas REALES de reglas.yml.

    python3 despliegue/ensayos/alarmas/ensayo_metricas.py            (usa promtool dentro de prom/prometheus, con Docker)

No necesita servicios. Cada caso dice que se ve en Prometheus y si la alarma tiene que sonar, callar o quedar sin medida.
"""
import pathlib
import re
import subprocess
import sys
import tempfile

import yaml

AQUI = pathlib.Path(__file__).resolve().parent
CONFIG = yaml.safe_load((AQUI.parent.parent / "alertas" / "reglas.yml").read_text(encoding="utf-8"))
REGLAS = {r["id"]: r for r in CONFIG["reglas"]}
IMAGEN = "prom/prometheus:v3.1.0"
SUENA, CALLA, SIN_MEDIDA = "suena", "calla", "sin medida"

COMPRAS, ERRORES = "aportaya_publicidad_compras_trabadas", "aportaya_errores_cliente_descartados_total"
SUPER = "identidad_avisos_sin_superusuario_total"
NEGOCIO, CADENAS = "aportaya_publicidad_cuenta_de_negocio_sin_destinatario_total", "aportaya_transparencia_control_de_cadenas_ultimo_exito_epoch_segundos"
LIBRO, SELLO = "aportaya_mayor_consumo_encendido", "aportaya_transparencia_control_del_sello_"
ERP = "aportaya_erp_libro_control_"
TITULAR = "entregas_titularidad_sin_comprobar_total"
SIN_MARCAR = "aportaya_chat_accesos_sin_marcar_total"
WHATSAPP = "aportaya_identidad_whatsapp_topes_agotados_total"
MUERTOS = 'aportaya_kafka_cola_muerta_pendientes{topico="t"}'
SIN_CONFIRMAR = 'aportaya_publicidad_correcciones_sin_confirmar'
RECORDATORIOS = "aportaya_notificaciones_recordatorios_ultimo_exito_epoch_segundos"
RECHAZO = "aportaya_notificaciones_recordatorios_ultimo_rechazo_epoch_segundos"
# Una muestra cada 5 minutos: 12 por hora. El control del sello corre a diario; `exito` es la hora (en segundos) del ultimo bueno.
DIA = 288

CASOS = [
    # (regla, que pasa, intervalo, series, {minuto: lo esperado})
    ("ALR-09", "publicidad se cae con 2 compras trabadas: no se da por resuelta", "1m", {COMPRAS: "2x30 _x200"},
     {20: SUENA, 40: SUENA, 60: SIN_MEDIDA, 200: SIN_MEDIDA}),
    ("ALR-09", "se arreglan de verdad", "1m", {COMPRAS: "2x30 0x60"}, {20: SUENA, 60: CALLA}),
    ("ALR-10", "un solo cliente en bucle no quita lugar a nadie", "1m", {ERRORES + '{motivo="sesion"}': "0+100x60"}, {30: CALLA}),
    ("ALR-10", "la replica llega a su tope total", "1m", {ERRORES + '{motivo="total"}': "_x10 100+100x60"}, {5: CALLA, 12: SUENA, 40: SUENA}),
    ("ALR-10", "demasiados errores distintos, y despues para", "1m", {ERRORES + '{motivo="grupos_nuevos"}': "_x10 4x60"}, {12: SUENA, 40: CALLA}),
    ("ALR-12", "todo encendido", "1m", {LIBRO + '{consumo="asientos"}': "1x30", LIBRO + '{consumo="aportes"}': "1x30"}, {20: CALLA}),
    ("ALR-12", "una de dos replicas lo tiene apagado", "1m",
     {LIBRO + '{consumo="asientos",instance="a"}': "1x30", LIBRO + '{consumo="asientos",instance="b"}': "0x30"}, {20: SUENA}),
    ("ALR-12", "nucleo todavia no informa la medida", "1m", {}, {20: SIN_MEDIDA}),
    ("ALR-14", "hay 3 sin sellar; un reinicio pone NaN y no la calla; la corrida siguiente da 0", "5m",
     {SELLO + "asientos_sin_sellar": f"3x{DIA // 2} NaNx{DIA // 2} 0x{DIA * 2}"}, {600: SUENA, 1200: SUENA, 1500: CALLA}),
    ("ALR-14", "recien desplegado: solo NaN", "5m", {SELLO + "asientos_sin_sellar": f"NaNx{DIA}"}, {600: SIN_MEDIDA}),
    ("ALR-14", "transparencia sin esta version", "5m", {}, {600: SIN_MEDIDA}),
    ("ALR-15", "corre todos los dias (la ultima buena se mueve)", "5m",
     {SELLO + "ultimo_exito_epoch_segundos": f"0x{DIA} 86400x{DIA} 172800x{DIA} 259200x{DIA}"}, {1700: CALLA, 3000: CALLA, 5000: CALLA}),
    ("ALR-15", "dejo de correr despues del primer dia", "5m", {SELLO + "ultimo_exito_epoch_segundos": f"3600x{DIA * 4}"},
     {1500: CALLA, 1700: SUENA, 5000: SUENA}),
    ("ALR-15", "nunca corrio: NaN desde el despliegue", "5m", {SELLO + "ultimo_exito_epoch_segundos": f"NaNx{DIA * 3}"},
     {1200: CALLA, 1700: SUENA}),
    ("ALR-15", "un reinicio pone NaN despues de una corrida buena", "5m",
     {SELLO + "ultimo_exito_epoch_segundos": f"86400x{DIA + 100} NaNx{DIA}"}, {2000: CALLA, 2600: CALLA}),
    ("ALR-15", "transparencia sin esta version", "5m", {}, {3000: CALLA}),
    ("ALR-17", "nunca falto: el contador no existe", "5m", {}, {600: CALLA}),
    ("ALR-17", "falto una vez: suena un dia y se apaga", "5m", {SUPER: f"_x20 1x{DIA * 2}"}, {90: CALLA, 110: SUENA, 1400: SUENA, 1700: CALLA}),
    ("ALR-17", "un reinicio vuelve el contador a cero y falta otra vez", "5m", {SUPER: f"3x{DIA * 2} 1x{DIA}"}, {2700: CALLA, 2900: SUENA}),
    ("ALR-24", "nadie cambio nada: el contador no existe", "5m", {}, {600: CALLA}),
    ("ALR-24", "suena un dia desde el caso y se apaga", "5m", {NEGOCIO: f"_x20 1x{DIA * 2}"},
     {90: CALLA, 110: SUENA, 1400: SUENA, 1700: CALLA}),
    ("ALR-24", "un reinicio vuelve el contador a cero y pasa otra vez", "5m", {NEGOCIO: f"3x{DIA * 2} 1x{DIA}"}, {2700: CALLA, 2900: SUENA}),
    ("ALR-26", "corre todos los dias", "5m", {CADENAS: f"0x{DIA} 86400x{DIA} 172800x{DIA} 259200x{DIA}"}, {1700: CALLA, 3000: CALLA, 5000: CALLA}),
    ("ALR-26", "dejo de correr despues del primer dia", "5m", {CADENAS: f"3600x{DIA * 4}"}, {1500: CALLA, 1700: SUENA, 5000: SUENA}),
    ("ALR-69", "nunca paso: el contador nace en cero", "1m", {SIN_MARCAR: "0x60"}, {30: CALLA}),
    ("ALR-69", "se esta reintentando: suena, y calla cuando se arregla", "1m", {SIN_MARCAR: "0x10 1+12x10 121x40"},
     {8: CALLA, 13: SUENA, 25: SUENA, 55: CALLA}),
    ("ALR-69", "conversaciones todavia no informa la medida", "1m", {}, {30: CALLA}),
    ("ALR-83", "auditoria no informa ninguna cola", "5m", {}, {600: CALLA}),
    ("ALR-83", "cae un mensaje: suena hasta que se atiende", "5m", {MUERTOS: f"0x20 1x{DIA * 2} 0x{DIA}"},
     {90: CALLA, 110: SUENA, 1700: SUENA, 2900: SUENA, 4000: CALLA}),
    ("ALR-83", "tras un reinicio con la cola todavia llena vuelve a sonar", "5m", {MUERTOS: f"1x20 _x20 1x{DIA}"},
     {50: SUENA, 1400: SUENA}),
    ("ALR-88", "canal apagado: no hay medida y calla", "5m", {}, {600: CALLA}),
    ("ALR-88", "se agota la parte del alta: suena una hora y se apaga", "5m", {WHATSAPP + '{parte="alta"}': "_x20 1x60"},
     {90: CALLA, 110: SUENA, 150: SUENA, 200: CALLA}),
    ("ALR-88", "se agota la reserva del ingreso, y otra vez", "5m", {WHATSAPP + '{parte="ingreso"}': "_x20 1x40 2x40"},
     {110: SUENA, 200: CALLA, 310: SUENA, 400: CALLA}),
    ("ALR-84", "nada sin confirmar", "5m", {SIN_CONFIRMAR: f"0x{DIA}"}, {600: CALLA}),
    ("ALR-84", "una correccion sin confirmar: suena, y calla cuando erp confirma", "5m", {SIN_CONFIRMAR: "0x20 1x60 0x60"},
     {90: CALLA, 130: SUENA, 300: SUENA, 600: CALLA}),
    ("ALR-29", "nunca fallo", "1m", {}, {30: CALLA}),
    ("ALR-29", "la credencial no sirve: suena al primer caso", "1m", {TITULAR + '{causa="http_401"}': "_x20 1x60"}, {18: CALLA, 22: SUENA, 50: CALLA}),
    ("ALR-29", "un corte de un minuto no despierta a nadie", "1m", {TITULAR + '{causa="red"}': "_x20 3x60"}, {22: CALLA, 40: CALLA}),
    ("ALR-29", "sigue sin contestar: suena, y calla cuando se arregla", "1m", {TITULAR + '{causa="red"}': "_x20 1+1x20 21x40"}, {22: CALLA, 28: SUENA, 40: SUENA, 60: CALLA}),
    ("ALR-67", "corre todos los dias y no falta nada", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA} 86400x{DIA} 172800x{DIA} 259200x{DIA}"}, {1700: CALLA, 3000: CALLA, 5000: CALLA}),
    ("ALR-67", "falla una noche: suena, y calla despues de la buena", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA} 86400x{DIA * 2}", ERP + 'total{hallazgo="fallos",hecho=""}': f"0x20 1x{DIA * 2}"},
     {90: CALLA, 110: SUENA, 1400: SUENA, 1700: CALLA}),
    ("ALR-67", "quedaron documentos sin informar dos noches seguidas", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA} 86400x{DIA} 172800x{DIA}",
      ERP + 'total{hallazgo="sin_informar",hecho="PAGO_PROVEEDOR"}': f"0x20 2x{DIA - 1} 4x{DIA}"}, {110: SUENA, 1600: SUENA, 2500: SUENA, 3100: CALLA}),
    ("ALR-67", "informado y sin asiento: de eso avisa ALR-59, aca calla", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA * 2}", ERP + 'total{hallazgo="sin_asiento",hecho="PAGO_PROVEEDOR"}': f"0x20 3x{DIA}"}, {110: CALLA, 600: CALLA}),
    ("ALR-67", "dejo de correr despues del primer dia", "5m", {ERP + "ultimo_exito_epoch_segundos": f"3600x{DIA * 4}"},
     {1500: CALLA, 1700: SUENA, 5000: SUENA}),
    ("ALR-67", "un reinicio pone cero despues de una corrida buena", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"86400x{DIA + 100} 0x{DIA}"}, {2000: CALLA, 2600: CALLA}),
    ("ALR-67", "un documento fallo al informarse, y nada mas", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA * 2}", ERP + 'total{hallazgo="no_informado",hecho="PAGO_REGISTRADO"}': f"0x20 1x{DIA * 2}"},
     {90: CALLA, 110: SUENA, 1400: SUENA}),
    ("ALR-67", "falla, y erp se reinicia entre dos noches: sigue sonando hasta la siguiente", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"0x{DIA} 86400x{DIA}", ERP + 'total{hallazgo="fallos",hecho=""}': f"0x20 1x100 0x{DIA * 2}"},
     {110: SUENA, 600: SUENA, 620: SUENA, 900: SUENA, 1300: SUENA, 1700: CALLA}),
    ("ALR-67", "recien desplegado: en cero y sin corrida todavia, 26 horas de gracia", "5m",
     {ERP + "ultimo_exito_epoch_segundos": f"_x{DIA * 3} 0x{DIA * 3}"}, {4400: CALLA, 5000: CALLA, 5800: CALLA, 6000: SUENA}),
    ("ALR-67", "erp sin esta version", "5m", {}, {3000: CALLA}),
    ("ALR-26", "siempre falla algun grupo: NaN desde el despliegue", "5m", {CADENAS: f"NaNx{DIA * 3}"}, {1200: CALLA, 1700: SUENA}),
    ("ALR-87", "recordatorios apagados: no hay medida", "5m", {}, {3000: CALLA}),
    ("ALR-87", "encendidos y con vueltas buenas cada dia", "5m",
     {RECORDATORIOS: f"0x{DIA} 86400x{DIA} 172800x{DIA} 259200x{DIA}"}, {1700: CALLA, 3000: CALLA, 5000: CALLA}),
    ("ALR-87", "cuenta de servicio mal puesta: ninguna vuelta buena desde que se encendio", "5m",
     {RECORDATORIOS: f"NaNx{DIA * 3}"}, {1200: CALLA, 1700: SUENA}),
    ("ALR-87", "dejaron de terminar bien", "5m", {RECORDATORIOS: f"3600x{DIA * 4}"}, {1500: CALLA, 1700: SUENA, 5000: SUENA}),
    ("ALR-87", "se apagan despues de fallar: se calla", "5m", {RECORDATORIOS: f"3600x{DIA * 2} stale"}, {1700: SUENA, 3500: CALLA}),
    ("ALR-87", "una fila que no se cumple: suena sin esperar el dia", "5m",
     {RECORDATORIOS: f"NaNx{DIA}", RECHAZO: f"NaNx12 3600x{DIA}"}, {30: CALLA, 90: SUENA}),
    ("ALR-87", "se corrige la fila y la vuelta siguiente termina bien", "5m",
     {RECORDATORIOS: f"NaNx24 7200x{DIA}", RECHAZO: f"3600x{DIA}"}, {90: SUENA, 200: CALLA}),
]


def consulta(regla, campo):
    texto = regla[campo]
    for clave, valor in CONFIG["parametros"].items():
        texto = re.sub(rf":{clave}\b", str(valor), texto)
    return " ".join(texto.split())


def main():
    pruebas = []
    for rid, que, intervalo, series, esperado in CASOS:
        regla = REGLAS[rid]
        chequeos = []
        for minuto, quiero in esperado.items():
            # Con «> bool 0» el resultado es siempre 0 o 1, sin atarse a cuantos casos cuenta la regla.
            hay = lambda e: f"count(({e}) != 0) or vector(0)"  # noqa: E731
            suena = f"clamp_max({hay(consulta(regla, 'detector'))}, 1)"
            medida = f"clamp_max({hay(consulta(regla, 'requiere'))}, 1)" if "requiere" in regla else "vector(1)"
            chequeos.append({"expr": f"{medida} * (1 + {suena})", "eval_time": f"{minuto}m",
                             "exp_samples": [{"labels": "{}", "value": {SIN_MEDIDA: 0, CALLA: 1, SUENA: 2}[quiero]}]})
        pruebas.append({"name": f"{rid} · {que}", "interval": intervalo, "promql_expr_test": chequeos,
                        "input_series": [{"series": s, "values": re.sub(r"NaNx(\d+)", lambda m: "NaN " * int(m[1]), v).strip()}
                                         for s, v in series.items()]})
    with tempfile.TemporaryDirectory() as d:
        pathlib.Path(d).chmod(0o755)
        (pathlib.Path(d) / "t.yml").write_text(yaml.safe_dump({"evaluation_interval": "1m", "tests": pruebas}, allow_unicode=True))
        r = subprocess.run(["docker", "run", "--rm", "-v", f"{d}:/t:ro", "--entrypoint", "promtool", IMAGEN, "test", "rules", "/t/t.yml"],
                           capture_output=True, text=True)
    if r.returncode:
        print("FALLA: al menos un caso no dio lo esperado (`exp` contra `got`; 0 sin medida, 1 calla, 2 suena)", file=sys.stderr)
        print(r.stdout, r.stderr, file=sys.stderr)
        return r.returncode
    for p in pruebas:
        print("OK · " + p["name"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
