"""Las condiciones de TEST en grupos. Falla si una condicion de la matriz queda afuera o en dos grupos.  python tres-grupos.py"""
import re, pathlib, datetime
D = pathlib.Path(__file__).resolve().parent.parent
p = D / 'MATRIZ-CONDICIONES.md'; m = p.read_text()
test = {l.split('|')[1].strip(): l.split('|')[2].strip() for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l) and l.split('|')[-2].strip().startswith('TEST')}
FUSIONADA = {'4': '#982',
            '5': '#996',
            '6': '#1034',
            '9': '#1007',
            '10': '#1034 y #1036',
            '17': '#1002',
            '20': '#994',
            '31': '#1043',
            '67': '#1053',
            '90': '#1063',
            '91': '#1063',
            '109': '#1084',
            '51': '#1048',
            '73': '#1048',
            '77': '#1072',
            '101': '#1077',
            '11': '#1070; falta cargar la llave en el servidor',
            '15': '#1070',
            '103': '#1083, dentro de #1097',
            '62': '#1097',
            '80': '#1097',
            '57': '#1099 y #1051',
            '72': '#1054',
            '44': '#1045',
            '49': '#1040',
            '40': '#1052; en TEST rige con la app de E2 `-h4`',
            '33': '#1080',
            '66-A': '#1065',
            '96': '#1089',
            '110': '#1090',
            '115': '#1091',
            '118': '#1101',
            '119': '#1095',
            '124': '#1102',
            '145': '#1122',
            '136': '#1120',
            '152': '#1113',
            '29': '#1075',
            '43': '#1069',
            '55': '#1029 y #1075',
            '162': '#1114',
            '171': '#1143',
            '131': '#1116, dentro de #1152',
            '39': '#1075',
            '113': '#998',
            '133': '#1129, dentro de #1152',
            '79': '#1057',
            '83': '#1057',
            '165': '#1140',
            '106': '#1081',
            '164': '#1130',
            '178': '#1161, R5',
            '183': '#1157, R3',
            '16': '#1033, R5 y R2; va en #1162',
            '172': '#1159',
            '135': '#1159',
            '42': '#1159',
            '52': '#1159'}
APROBADA = {'34': '#1098; choca con `dev`',
            '1': '#1033, y la cuota: E17 `-h7` con la app `-h4` de E2 en un mismo PR',
            '18': '#995; choca con `dev`',
            '36': '#979 y #1026; choca con `dev`',
            '45': '#1041 y #1042; choca con `dev`',
            '46': '#1026; choca con `dev`',
            '32': '#1074, que incluye #1013',
            '126': '#1109',
            '100': '#1092; choca con `dev`',
            '161': '#1147',
            '174': '#1142'}
SERVIDOR = {'144': 'crear y comparar los canales, paso 5-B', '2': 'cargar las dos variables', '3': 'recorrido de T2', '19': 'mirar la variable', '22': 'pasada final de A1 y T2', '23': 'crear el portal en Coolify',
            '27': 'asignar los roles', '41': 'mirar el permiso', '59': 'cargar las dos variables', '99': 'lanzar la corrida completa', '179': 'correr las comprobaciones de los pasos 1-D, 3, 7 y 8'}
SIN = {k: '' for k in test if k not in FUSIONADA and k not in APROBADA and k not in SERVIDOR}
ENVIADAS = {'206': 'el freno ya está en la guía; para encenderlos faltan E1 `-h38` y el portal de E3',
            '7': '#977 ya en `dev`; falta confirmar el alta de proveedor completa',
            '58': 'E10, sin subir, con la 209; la revisa R4',
            '65': '#1073, falta la app',
            '70': '#1065 ya en `dev`; falta confirmar la parte de E17',
            '104': 'unión de E14: R7 aprobó e754bb290; por mensaje de la orquestadora, falta escrito, y la rama avanzó',
            '28': '#1156: R7 aprobó 91049fa22; por mensaje de la orquestadora, falta escrito',
            '30': '#1156: R7 aprobó 91049fa22; por mensaje de la orquestadora, falta escrito',
            '78': '#1074 y E13 `-h13`; quedan 83 tareas que no cierran',
            '88': 'E18, unida a `dev` (1dcae004f), sin PR',
            '94': '`e14-firma-extra-20261225`, la revisa R7',
            '116': 'E13 `-h32` y E7, sin PR',
            '64-A': 'E7 (b9f1ae2f5), la revisa R4; puede pasar después si entra la 185',
            '56': 'E13 `-h32`, sin PR',
            '129': 'E13 `-h32`, sin PR',
            '121-A': '`e14-firma-extra-20261225`, la revisa R7',
            '185': '#1155, falta que R2 confirme 3819c3f29',
            '181': '#1160 en `dev` y #1169; falta la app de E2 `-h4`',
            '48': '#1068, y E13 `-h32`',
            '93': '#1082, y E13 `-h32`',
            '105': '#1088, la revisa R3',
            '8': '#1076: un P2 y chocaba con `dev`; puede pasar después si la pantalla no entra',
            '173': '#1141 y #1164, falta que R3 confirme',
            '176': '#1145, falta R6',
            '159': '#1153, conforme de R4; #1138, falta que R4 confirme; #1138 puede pasar después si entra #1153',
            '132': 'E5 `-h16`: R3 aprobó 453405875; por mensaje de la orquestadora, falta escrito',
            '53': 'E3 (6b24a3641): R2 aprobó; por mensaje de la orquestadora, falta escrito; falta R1',
            '54': 'E3 (6b24a3641): R2 aprobó; por mensaje de la orquestadora, falta escrito; falta R1',
            '97': 'E3 (6b24a3641): R2 aprobó; por mensaje de la orquestadora, falta escrito; falta R1',
            '120': 'E7 (b9f1ae2f5), la revisa R4',
            '197': 'E12 `-h23`, sin PR; puede pasar después',
            '198': 'E17 `-h17`, en curso',
            '203': '#1107, E6; la revisan R1, R7 y T2',
            '204': 'los frenos ya están en la guía; falta #1164 y repetirlo en el ensayo final',
            '194': '#1170, la revisa R7',
            '35': '#1163: conforme de R4; R6 lo rechazó (por F1). Se rehace',
            '158': '#1163: conforme de R4; R6 lo rechazó (por F1). Se rehace',
            '209': 'E10, sin subir (48fd83f73), con la 58; la revisa R4',
            '210': 'T1, en curso; la revisa R4',
            '214': 'E16; revisan R6 y R4',
            '215': 'E8 y V1; revisa R2',
            '216': 'E7; revisan R4 y R2',
            '217': 'E6 y E14; revisan R3 y R7',
            '218': 'E7; revisa R4'}
SIN.update({k: v for k, v in ENVIADAS.items() if k in SIN})
USUARIO = {'127': 'E9, `local/e9-subidas`',
            '63': 'E8 `-h5`',
            '65': 'E2 `-h7`; el servidor es #1073, aprobado',
            '111': 'E9, rama de fotos sin subir; el commit va a cambiar',
            '205': 'E2 `-h4` (7472fa57b), escrita sin subir; E8 la repite contra los servicios reales',
            '208': 'E2 `-h7` (adcabfbd0), escrita sin subir; E8 la repite contra los servicios reales'}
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
