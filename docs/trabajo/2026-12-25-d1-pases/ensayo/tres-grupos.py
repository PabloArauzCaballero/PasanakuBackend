"""Las condiciones de TEST en grupos. Falla si una condicion de la matriz queda afuera o en dos grupos.  python tres-grupos.py"""
import re, pathlib, datetime
D = pathlib.Path(__file__).resolve().parent.parent
p = D / 'MATRIZ-CONDICIONES.md'; m = p.read_text()
test = {l.split('|')[1].strip(): l.split('|')[2].strip() for l in m.split('\n') if re.match(r'^\| \d+(-[AB])? \|', l) and l.split('|')[-2].strip().startswith('TEST')}
FUSIONADA = {'227': '#1184, y en `test` con #1183',
            '64-A': 'la cubre la 185; T2 comprobó en ejecución, sobre 4452dfc2a, que están apagados. El resto es la 237, de producción',
            '176': '#1145, dentro de #1173; R6 cumplida en f1bf21630, con respuestas simuladas',
            '34': '#1098, dentro de #1173',
            '35': '#1163, dentro de #1173',
            '158': '#1163, dentro de #1173',
            '185': '#1155, dentro de #1173; T2 la comprobó en ejecución sobre 4452dfc2a',
            '198': '934cf308f, dentro de #1173',
            '4': '#982',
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
            '52': '#1159',
            '159': '#1153; elegir de una lista (#1138) queda para después de TEST'}
APROBADA = {'217': 'dentro de 578fd82f1 (ERP): R5, por mensaje de F1; última unión',
            '250': 'E1 en 59e8c56a6: R1 y R7, por mensaje de F1 y de E1; pide CI en verde y que en TEST quede encendido; T2 lleva 3 de 12 casos, los 3 bien; última unión',
            '1': '#1033, y la cuota: E17 `-h7` con la app `-h4` de E2 en un mismo PR',
            '18': '#995 en 1a78aa9d5, R4',
            '36': 'dentro de la 8',
            '45': 'dentro de la 8',
            '46': 'dentro de la 8',
            '32': '#1074, que incluye #1013',
            '126': '#1109, R5; dentro de la 8',
            '8': '#1076 en 4711bc003, R5 y R2; última unión, dentro de #1168',
            '173': '#1164 en d543fd64a, R3 y R4; la 8 la trae',
            '105': '#1174 en c8a576eb2, R5, R7 y R3; última unión',
            '132': '#1174 en c8a576eb2, R5, R7 y R3; última unión',
            '88': 'E18 en 99ea7709f: R1, R4 y R6; visto por mensaje a F1; dentro de la 9',
            '194': '#1170 en c7c480e1c: R7; visto por mensaje a F1; dentro de la 9',
            '53': '#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9',
            '54': '#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9',
            '97': '#1178 en 9acea03e6: R1, R2 y R7; dentro de la 9',
            '28': '#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos',
            '30': '#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos',
            '94': '#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos',
            '104': '#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos',
            '121-A': '#1177: R5, R6 y R7 en 7f590752d; la punta que entra es 578fd82f1, con las pantallas de E14 y la 217: faltan sus vistos',
            '48': '#1175 en 6fff11535: R4 y R6; dentro de la 9',
            '56': '#1175 en 6fff11535: R4 y R6; dentro de la 9',
            '78': '#1175 en 6fff11535: R4 y R6; dentro de la 9',
            '93': '#1175 en 6fff11535: R4 y R6; dentro de la 9',
            '210': '#1179 en 67534df86: R4 el servidor, R2 la app; dentro de la 9 (c801b368c)',
            '214': 'E16 en 17fee4237: R4 el servidor, R2 la pantalla; vistos por mensaje; última unión',
            '58': '#995, 1a78aa9d5: R4 cumplida, ejecutada; dentro de la 9 (c801b368c) como f0d2fa3be',
            '203': '#1186 en 32b835128: R1 y R7, y T2 en ejecución; vistos por mensaje; última unión',
            '244': 'E4 en f69440212: R2; visto por mensaje de F1; última unión',
            '38': '#1174 y E5 en d430fcbb1: R5, R1 y R7, y T2 en ejecución; vistos por mensaje; última unión, donde T2 la repite en corto; falta mirar en la app cómo se ven los dos avisos',
            '219': '6f9a3f239, R5, a falta de CI; visto por mensaje de la orquestadora. Va dentro de d430fcbb1 (la 38), aprobada por R5, R1 y R7; última unión',
            '229': '#1032 en bdf2e2d70, R4; última unión'}
SERVIDOR = {'70': 'E17 confirmó en el código que ninguna suspensión ocurre sola; la guía cuenta suspendidos y quién tiene el rol',
            '144': 'crear y comparar los canales, paso 5-B',
            '2': 'cargar las dos variables',
            '3': 'recorrido de T2',
            '19': 'mirar la variable',
            '22': 'pasada final de A1 y T2',
            '23': 'crear el portal en Coolify',
            '27': 'asignar los roles',
            '41': 'mirar el permiso',
            '59': 'cargar las dos variables',
            '99': 'lanzar la corrida completa',
            '179': 'correr las comprobaciones de los pasos 1-D, 3, 7 y 8',
            '206': 'comprobar que estén apagados, paso 7'}
SIN = {k: '' for k in test if k not in FUSIONADA and k not in APROBADA and k not in SERVIDOR}
ENVIADAS = {'7': '#977 ya en `dev`; falta confirmar el alta de proveedor completa',
            '65': '#1073, falta la app',
            '116': 'la de E13, #1175, aprobada; la de E7 (fdc8a8828), sin subir: espera el permiso del usuario',
            '181': '#1160, #1169 y #1151 en `dev`, con los vistos de R4; falta la app de E2 `-h4`',
            '120': 'E7 (b9f1ae2f5), la revisa R4',
            '238': 'E15 en b09415008; revisan R7 y R1, y E4 repite',
            '204': 'los frenos ya están en la guía; falta #1164 y repetirlo en el ensayo final',
            '209': 'falta un segundo arreglo de T1, después de #1182',
            '215': 'E8 y V1; revisa R2',
            '216': 'E7; revisan R4 y R2',
            '218': 'E7; revisa R4',
            '202': 'V1 publicada; E2 a medias y E10 escrita, las dos sin subir',
            '228': 'E1 en #1192 (08e2a4599); revisa R1',
            '239': 'E4, con un ajuste de pantalla en curso; revisan R2 y R6',
            '225': 'servidor de E11 en 7bf800bba; la pantalla de E2 (0d7ca0e32), sin subir',
            '243': 'E4, con un ajuste de pantalla en curso; revisan R2 y R4',
            '245': 'E2; revisa R1',
            '258': 'E17 en 9c383692c; revisan R5 y R4; va con la 239',
            '261': 'E6 en 903dd75ce; revisan R1 y R7, y T2',
            '262': 'E5, desde la -h2; revisan R3 y R4; T2 la prueba',
            '269': 'E11, desde la -h15 (dfd552f66); revisan R1 y R2',
            '270': 'E15; frena TEST. Faltan el arreglo, los vistos y sus dos piezas para la guía',
            '275': 'D1; falta sobre la última unión armada',
            '276': 'E13, desde la -h32; revisan R5 y R4',
            '234': '#1014 en a0e97c1e3, aprobado por R1; #1023 en f02c0632d, unido con c801b368c; revisan R1, R3 y R4',
            '277': 'E7, con E3; revisa R2 y prueba T2',
            '279': 'E14; revisan R6 y R1',
            '280': 'E11, solo la lectura del libro de asientos; revisan R4 y R5',
            '284': 'E2, sin subir; revisa R1 y la ejecuta E4',
            '285': 'E5, con E3; revisa R4',
            '296': 'E5; revisan R5 y R4; corrida chica',
            '299': 'T1; revisa R4; no frena',
            '286': 'E1 y E2; revisan R1 y R7; corrida chica'}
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
