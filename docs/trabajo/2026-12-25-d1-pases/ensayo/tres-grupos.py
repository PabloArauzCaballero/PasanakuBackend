"""Las condiciones de TEST en grupos. Falla si una condicion de la matriz queda afuera o en dos grupos.  python tres-grupos.py"""
import re, pathlib, datetime
D = pathlib.Path(__file__).resolve().parent.parent
p = D / 'MATRIZ-CONDICIONES.md'; m = p.read_text()
test = {l.split('|')[1].strip(): l.split('|')[2].strip() for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l) and l.split('|')[-2].strip().startswith('TEST')}
FUSIONADA = {'4': '#982', '5': '#996', '6': '#1034', '9': '#1007', '10': '#1034 y #1036', '17': '#1002', '20': '#994', '31': '#1043', '67': '#1053', '90': '#1063', '91': '#1063', '109': '#1084', '51': '#1048', '73': '#1048', '77': '#1072', '101': '#1077'}
APROBADA = {'34': '#1098', '1': '#1033, #1056 y #977', '11': '#1070', '15': '#1070', '18': '#995', '29': '#1075', '36': '#979 y #1026', '40': '#1052', '43': '#1069', '44': '#1045', '45': '#1041 y #1042', '46': '#1026',
            '49': '#1040', '55': '#1029 y #1075', '79': '#1057', '83': '#1057', '103': '#1083, dentro de #1097', '62': '#1097', '80': '#1097', '57': '#1099 y #1051', '72': '#1054', '32': '#1074, que incluye #1013'}
SERVIDOR = {'144': 'crear y comparar los canales, paso 5-B', '2': 'cargar las dos variables', '3': 'recorrido de T2', '19': 'mirar la variable', '22': 'pasada final de A1 y T2', '23': 'crear el portal en Coolify', '27': 'asignar los roles', '41': 'mirar el permiso',
            '59': 'cargar las dos variables', '99': 'lanzar la corrida completa'}
SIN = {k: '' for k in test if k not in FUSIONADA and k not in APROBADA and k not in SERVIDOR}
ENVIADAS = {'165': '#1140', '172': 'E11 `-h14`, sin PR', '171': '#1136 y la rama de E17', '162': 'E12, sin PR', '135': 'E11 `-h14`, sin PR', '7': '#977', '16': '#977', '33': '#1080', '48': '#1068', '58': '#1018', '65': '#1073, falta la app', '66-A': '#1065', '70': '#1065', '93': '#1082', '96': '#1089',
            '104': '#998, falta E14', '105': '#1088', '106': '#1081', '8': '#1076', '110': '#1090', '28': 'E15 `-h2`, sin PR', '30': 'E15 `-h6`, sin PR', '39': '#1075', '78': '#1074 y E13 `-h13`; quedan 83 tareas que no cierran', '88': 'E18, sin PR', '94': 'E14 `-h7`, sin PR', '100': '#1092', '113': '#998', '115': '#1091', '116': 'E13 `-h16` y E7, sin PR', '64-A': 'E7, sin PR', '119': '#1095', '131': '#1116', '118': '#1101', '42': 'E11 `-h12`, sin PR', '52': 'E11 `-h9`, sin PR', '56': 'E13 `-h9`, sin PR'}
SIN.update({k: v for k, v in ENVIADAS.items() if k in SIN})
USUARIO = {'127': 'E9, `local/e9-subidas`', '120': 'E7, rama nueva', '53': 'E3 `-h2`', '54': 'E3 `-h2`', '97': 'E3 `-h2`', '63': 'E8 `-h5`', '65': 'E2 `-h7`; el servidor es #1073, aprobado', '111': 'E9, rama de fotos sin subir; el commit va a cambiar', '38': 'E15 `-h7`: falta decidir si la plata vuelve al saldo o al banco'}
SIN.update({k: v for k, v in USUARIO.items() if k in SIN})
for g in (USUARIO, FUSIONADA, APROBADA, SERVIDOR, ENVIADAS):
    assert set(g) <= set(test), set(g) - set(test)
todos = list(FUSIONADA) + list(APROBADA) + list(SERVIDOR) + list(SIN)
assert len(todos) == len(set(todos)) == len(test)
def lista(g): return '\n'.join(f'- **{k}** · {test[k]}' + (f' ({g[k]})' if g[k] else '') for k in test if k in g)
usu = {k: v for k, v in SIN.items() if k in USUARIO}
con, sinpr = {k: v for k, v in SIN.items() if v and k not in usu}, {k: v for k, v in SIN.items() if not v}
t = f"""# Las condiciones de TEST, en grupos

Foto del {datetime.datetime.now(datetime.timezone.utc):%Y-%m-%d %H:%M} UTC. Sale de `ensayo/tres-grupos.py`, cruzando la matriz con los PR y con el último veredicto escrito de cada revisora. Los pares condición–PR los
puse yo leyendo títulos y veredictos. Donde no pude enlazarla con un PR, va a «sin aprobar».

| Grupo | Cuántas |
|---|---|
| 1. Ya fusionada en `dev` | {len(FUSIONADA)} |
| 2. Aprobada, esperando CI y fusión | {len(APROBADA)} |
| 3. Todavía sin aprobar | {len(SIN)}: {len(con)} en revisión, {len(sinpr)} en trabajo y {len(usu)} esperando al usuario |
| 4. No dependen de un PR: se cierran en el servidor o en la pasada final | {len(SERVIDOR)} |
| **Total** | **{len(test)}** |

**Capacidad de TEST:** con la casilla actual, unos 7 grupos completos de 4 personas por día, si nadie usa autenticador (28 códigos por grupo; contado por E17 en el código, no medido). Con autenticador no se gasta correo: quien prueba lo
activa antes de empezar.

En el grupo 2, a varias les cambió la punta después de la aprobación (por unir `dev`): la revisora tiene que confirmarla.

## 1. Ya fusionada en `dev`

{lista(FUSIONADA)}

## 2. Aprobada, esperando CI y fusión

{lista(APROBADA)}

## 3. Todavía sin aprobar

**En revisión** (con PR o rama lista, o aprobado solo en parte):

{lista(con)}

**Espera al usuario**: un permiso en el chat de esa sesión para subir la rama, o una decisión:

{lista(usu)}

**En trabajo** (no encontré su PR; le pregunté a cada dueña):

{lista(sinpr)}

## 4. Se cierran en el servidor o en la pasada final

{lista(SERVIDOR)}
"""
(D / 'CONDICIONES-TEST.md').write_text(t); print(len(test), len(FUSIONADA), len(APROBADA), len(con), len(sinpr), len(usu), len(SERVIDOR))
