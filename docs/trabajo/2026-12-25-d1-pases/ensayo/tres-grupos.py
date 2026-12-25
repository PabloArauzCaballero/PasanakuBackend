"""Las condiciones de TEST en grupos. Falla si una condicion de la matriz queda afuera o en dos grupos.  python tres-grupos.py"""
import re, pathlib, datetime
D = pathlib.Path(__file__).resolve().parent.parent
p = D / 'MATRIZ-CONDICIONES.md'; m = p.read_text()
test = {l.split('|')[1].strip(): l.split('|')[2].strip() for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l) and l.split('|')[-2].strip().startswith('TEST')}
FUSIONADA = {'4': '#982', '5': '#996', '6': '#1034', '9': '#1007', '10': '#1034 y #1036', '17': '#1002',
            '20': '#994', '31': '#1043', '67': '#1053', '90': '#1063', '91': '#1063', '109': '#1084',
            '51': '#1048', '73': '#1048', '77': '#1072', '101': '#1077', '11': '#1070; falta cargar la llave en el servidor', '15': '#1070',
            '103': '#1083, dentro de #1097', '62': '#1097', '80': '#1097', '57': '#1099 y #1051', '72': '#1054', '44': '#1045',
            '49': '#1040', '40': '#1052; en TEST rige con la app de E2 `-h4`', '33': '#1080', '66-A': '#1065', '96': '#1089', '110': '#1090',
            '115': '#1091', '118': '#1101', '119': '#1095', '124': '#1102', '145': '#1122', '136': '#1120',
            '152': '#1113'}
APROBADA = {'34': '#1098; choca con `dev`', '1': '#1033, y la cuota: E17 `-h7` con la app `-h4` de E2 en un mismo PR', '18': '#995; choca con `dev`', '29': '#1075', '36': '#979 y #1026; choca con `dev`', '43': '#1069',
            '45': '#1041 y #1042; choca con `dev`', '46': '#1026; choca con `dev`', '55': '#1029 y #1075', '79': '#1057; choca con `dev`', '83': '#1057; choca con `dev`', '32': '#1074, que incluye #1013',
            '126': '#1109', '165': '#1140', '162': '#1114', '106': '#1081; choca con `dev`', '171': '#1143', '131': '#1116, dentro de #1152',
            '39': '#1075', '113': '#998; choca con `dev`', '100': '#1092; choca con `dev`', '133': '#1129, dentro de #1152', '161': '#1147', '164': '#1130',
            '174': '#1142'}
SERVIDOR = {'144': 'crear y comparar los canales, paso 5-B', '2': 'cargar las dos variables', '3': 'recorrido de T2', '19': 'mirar la variable', '22': 'pasada final de A1 y T2', '23': 'crear el portal en Coolify',
            '27': 'asignar los roles', '41': 'mirar el permiso', '59': 'cargar las dos variables', '99': 'lanzar la corrida completa', '179': 'correr las comprobaciones de los pasos 1-D, 3, 7 y 8'}
SIN = {k: '' for k in test if k not in FUSIONADA and k not in APROBADA and k not in SERVIDOR}
ENVIADAS = {'172': 'E11 `-h15`, sin PR', '135': 'E11 `-h15`, sin PR', '7': '#977 ya en `dev`; falta confirmar el alta de proveedor completa', '16': '#977 ya en `dev`; la omisión pasa a `true` con #1033', '58': '#1018, dentro de la unión de E14', '65': '#1073, falta la app',
            '70': '#1065 ya en `dev`; falta confirmar la parte de E17', '104': '#998 y `e14-liquidacion-publicidad-20261225`', '28': 'E15 `-h18`, sin PR', '30': 'E15 `-h18`, sin PR', '78': '#1074 y E13 `-h13`; quedan 83 tareas que no cierran', '88': '`e18-uif-eventos-20261225`, sin PR',
            '94': '`e14-firma-extra-20261225`, sin PR', '116': 'E13 `-h32` y E7, sin PR', '64-A': 'E7, sin PR', '42': 'E11 `-h15`, sin PR', '52': 'E11 `-h15`, sin PR', '56': 'E13 `-h32`, sin PR',
            '35': 'E17 `-h8`, sin PR', '158': 'E17 `-h12`, sin PR', '129': 'E13 `-h32`, sin PR', '183': 'E6 `-h26`, sin PR', '121-A': '`e14-firma-extra-20261225`, sin PR', '178': 'E11 `-h15`, sin PR',
            '185': 'E12 `-h24`, sin subir', '181': 'E1 #1146, `-h41` y `-h43`; E6 #1151; faltan E2 `-h4`, E3 y E4', '48': '#1068, y E13 `-h32`', '93': '#1082, y E13 `-h32`', '105': '#1088; choca con `dev`', '8': '#1076; choca con `dev`',
            '173': '#1141; choca con `dev`', '176': '#1145', '159': '#1138 y #1146', '132': 'E5 `-h14`, sin PR'}
SIN.update({k: v for k, v in ENVIADAS.items() if k in SIN})
USUARIO = {'127': 'E9, `local/e9-subidas`', '120': 'E7, rama nueva', '53': 'E3 `-h2`', '54': 'E3 `-h2`', '97': 'E3 `-h2`', '63': 'E8 `-h5`',
            '65': 'E2 `-h7`; el servidor es #1073, aprobado', '111': 'E9, rama de fotos sin subir; el commit va a cambiar', '38': 'E15 `-h7`: falta decidir si la plata vuelve al saldo o al banco'}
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
