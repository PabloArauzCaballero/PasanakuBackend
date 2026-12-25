"""Arranca los servicios REALES con cada interruptor mal escrito y mira que hacen.

  python3 interruptores.py <arbol-compilado> <salida.txt>

Sin base ni Kafka: un interruptor malo tiene que cortar ANTES de conectarse a nada; con uno bueno alcanza con ver en el log su
valor efectivo, y ahi se corta el proceso. Todos los interruptores del servicio llevan el mismo valor en cada corrida, y se exige
que el error los nombre a TODOS.
"""
import glob, os, re, subprocess, sys, time
from concurrent.futures import ThreadPoolExecutor

arbol, salida = sys.argv[1], sys.argv[2]
SI_NO = re.compile(r'^\s*[a-z0-9-]+:\s*["\']?\$\{([A-Z0-9_]+):(true|false)\}', re.M)
SIN_OMISION = re.compile(r'^\s*[a-z0-9-]+:\s*["\']?\$\{([A-Z0-9_]+_HABILITAD[OA]S?):\}', re.M)
# Las que agrega plataforma a todos los servicios.
COMUNES = {'TRAZAS_HABILITADAS': 'false', 'METRICAS_OTLP_HABILITADAS': 'false'}
MALOS = ['true ', 'TRUE', '1', 'si', '']


def correr(tarea):
    servicio, jar, variables, valor = tarea
    entorno = {k: v for k, v in os.environ.items() if k in ('PATH', 'HOME', 'JAVA_HOME', 'LANG')}
    entorno['SPRING_PROFILES_ACTIVE'] = 'local'
    if valor is not None:
        entorno.update({v: valor for v in variables})
    p = subprocess.Popen(['java', '-Xmx160m', '-XX:TieredStopAtLevel=1', '-jar', jar], env=entorno, text=True,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    texto, limite = '', time.time() + 90
    for linea in p.stdout:
        texto += linea
        if 'interruptor ' in texto and 'interruptor ' not in linea:
            break
        if time.time() > limite:
            break
    p.kill()
    p.wait()
    corto = re.search(r'Interruptores con un valor que no es exactamente.*', texto)
    efectivos = dict(re.findall(r'interruptor ([a-z0-9.-]+)=(\S.*)', texto))
    return servicio, valor, variables, corto.group(0) if corto else None, efectivos, texto


tareas = []
for jar in sorted(glob.glob(f'{arbol}/servicios/*/build/libs/*.jar')):
    if 'plain' in jar:
        continue
    servicio = jar.split('/servicios/')[1].split('/')[0]
    yml = open(f'{arbol}/servicios/{servicio}/src/main/resources/application.yml').read()
    omision = dict(SI_NO.findall(yml)) | COMUNES
    sin = SIN_OMISION.findall(yml)
    for valor in MALOS:
        # Vacio, para los que no tienen omision, lo decide su propia guardia.
        tareas.append((servicio, jar, sorted(omision) + ([] if valor == '' else sin), valor))
    for valor in ('true', 'false', None):
        tareas.append((servicio, jar, sorted(omision) + ([] if valor is None else sin), valor))

mal, lineas = 0, []
with ThreadPoolExecutor(3) as ex:
    for servicio, valor, variables, corto, efectivos, texto in ex.map(correr, tareas):
        if valor in MALOS:
            bien = corto is not None and all(f'{v} (' in corto for v in variables) and not efectivos
            que = 'no arranca y nombra las %d' % len(variables) if bien else 'MAL: ' + (corto or texto[-300:])
        else:
            bien = corto is None and len(efectivos) >= len(variables) and (valor is None or valor in efectivos.values())
            que = 'pasa el control; %d valores en el log' % len(efectivos) if bien else 'MAL: ' + (corto or texto[-300:])
        mal += not bien
        lineas.append(f"{servicio:18} {'ausente' if valor is None else repr(valor):9} {que}")
        if valor is None and bien:
            lineas += [f'{"":28} {k}={v}' for k, v in sorted(efectivos.items()) if not k.startswith('management')]
lineas.append(f'corridas: {len(tareas)}  mal: {mal}')
open(salida, 'w').write('\n'.join(lineas) + '\n')
print(lineas[-1])
sys.exit(mal > 0)
