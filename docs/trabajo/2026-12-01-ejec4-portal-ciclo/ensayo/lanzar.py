#!/usr/bin/env python3
"""Arranca un servicio (bootJar) con el entorno LOCAL de despliegue/compose/servicios.yml, apuntado a 127.0.0.1.

    python3 lanzar.py entregas      -> java -jar ... en su puerto, log en scratchpad/logs/<svc>.log
Sin gateway ni pgbouncer: BD directa en 5433. Kafka en 127.0.0.1:9092 (si no esta, el servicio igual arranca).
"""
import os, re, subprocess, sys, pathlib

RAIZ = pathlib.Path(__file__).resolve().parents[4]
SP = pathlib.Path(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'))  # secretos y logs: FUERA del repo
SP.mkdir(parents=True, exist_ok=True)
PUERTOS = {'identidad': 8081, 'entregas': 8082, 'aportes': 8083, 'cumplimiento': 8084, 'organizador': 8085,
           'grupos': 8086, 'nucleo-financiero': 8087, 'auditoria': 8088, 'garantia': 8089, 'transparencia': 8090,
           'notificaciones': 8091, 'tarifas': 8092}


def entorno_de(servicio: str) -> dict:
    texto = (RAIZ / 'despliegue/compose/servicios.yml').read_text()
    m = re.search(rf'^  {re.escape(servicio)}:\n(.*?)(?=^  [a-z-]+:\n|\Z)', texto, re.S | re.M)
    bloque = m.group(1)
    env = {}
    dentro = False
    for linea in bloque.splitlines():
        if re.match(r'^    environment:', linea):
            dentro = True
            continue
        if dentro:
            mm = re.match(r'^      ([A-Z0-9_]+):\s*(.*)$', linea)
            if mm:
                env[mm.group(1)] = mm.group(2).strip().strip('"')
            elif re.match(r'^    \S', linea):
                dentro = False
    return env


def main():
    svc = sys.argv[1]
    env = entorno_de(svc)
    env['BD_URL'] = 'jdbc:postgresql://127.0.0.1:5433/pasanaku'
    env['KAFKA_URL'] = '127.0.0.1:9092'
    env['JWKS_URI'] = f"http://127.0.0.1:{PUERTOS['identidad']}/.well-known/jwks.json"
    env['TRAZAS_HABILITADAS'] = 'false'
    env['METRICAS_OTLP_HABILITADAS'] = 'false'
    for k, v in list(env.items()):
        mm = re.match(r'http://([a-z-]+):8080(.*)', v)
        if mm and mm.group(1) in PUERTOS:
            env[k] = f'http://127.0.0.1:{PUERTOS[mm.group(1)]}{mm.group(2)}'
    env['SERVER_PORT'] = str(PUERTOS[svc])
    env['APORTAYA_ENTORNO_DESCARTABLE'] = 'true'
    for extra in sys.argv[2:]:
        k, v = extra.split('=', 1)
        env[k] = v
    jar = next((RAIZ / f'servicios/{svc}/build/libs').glob('*[!n].jar'))
    (SP / 'logs').mkdir(exist_ok=True)
    log = open(SP / f'logs/{svc}.log', 'w')
    p = subprocess.Popen(['java', '-Xmx256m', '-XX:+UseSerialGC', '-jar', str(jar)], env={**os.environ, **env},
                         stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    (SP / f'logs/{svc}.pid').write_text(str(p.pid))
    print(f'{svc} pid={p.pid} puerto={PUERTOS[svc]} jar={jar.name}')


if __name__ == '__main__':
    main()
