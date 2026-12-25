"""LO-QUE-FALTA.md: las condiciones de TEST sin aprobar, con duena, revisora y union. Falla si no coincide con tres-grupos.py."""
import re, pathlib, datetime
D = pathlib.Path(__file__).resolve().parent.parent
FILAS = '''
116 | E13 y E7 | R4 y R6 ya aprobaron la de E13; R4 y R6 revisan la de E7 | 9 (#1175) y última | La parte de E7, en daf1031ba sin subir: pasarla a la base actual, el permiso del usuario, revisión y CI
65 | E2 | R1 | 9 | Subir la app (`-h7`)
205 | E2 | R1 | 9 | Subir la app (`-h4`)
208 | E2, con E4 | R1 | 9 | Subir la app (`-h7`); los textos de E4, aprobados. E8 la repite con servicios reales
181 | E1, E6, E2 | R1 y R4 | 5 y 6 en `dev`, y 9 | La app `-h4` de E2, y el visto escrito de #1151
120 | E7 | R4 | última | Escrita en dc28cc37d, sin subir: espera el permiso del usuario
216 | E7 | R4 y R2 | última | Escrita en ff485599b, sin subir: espera el permiso del usuario
218 | E7 | R4 | última | Escrita en 873594312, sin subir: espera el permiso del usuario
58 | E10 | R4 ya dio conforme | 9 (4452dfc2a), copiado en f0d2fa3be, mismo cambio | Que E10 y R4 digan por escrito que la cierra
209 | E10 y T1 | R4 | #1182, dentro de la 9 (4452dfc2a); el resto, última | Un segundo arreglo, de T1, después de #1182; y probarla con servicios reales (E8)
38 | E5 | R5, R7 y R1 | última (d430fcbb1, contiene la 219); **frena** | Los tres vistos, y T2 en ejecución. La función completa va después de TEST
238 | E15 | R7 y R1; E4 repite | última; **frena** | Los dos arreglos juntos (E15), los vistos, y el detalle para cerrar los días atrasados
203 | E6 | R1, R7 y T2 | última (#1186, 3a3b02238) | En revisión
214 | E16 | R2; R4 ya aprobó | última | Que R2 confirme sobre 17fee4237; ya aprobó eec0052ab
215 | E8, con V1 | R2 | última | En el mismo commit que la 63
224 | E8, con V1 | R2 | última | En el mismo commit que la 63
63 | E8 | R2 | última | Escrita, sin subir (045ff96ec, destino `-h5`)
111 | E9 | R3 | última | Escrita en c82a92772, sin subir: espera el permiso del usuario
127 | E9 | R3 | última | En el mismo commit que la 111
217 | E6 y E14 | R5 | última, **obligatoria** | Hecha en 56a63aaeb; falta R5
225 | E11 y E2 | R2 (R7 si toca indicadores de plata) | última, si llega | Servidor de E11 en 7bf800bba. Pantalla de E2 en 0d7ca0e32, sin subir: espera el permiso del usuario. No frena (orquestadora)
202 | V1; E2 (dinero en la app); E10 (webs) | R1, R2 y R6 | última | V1 publicada (dfc28e5fe): sacarle la carpeta de una skill. Extracto de E15 en 5999c53de. E2, local sin subir (51a91b5e6): falta Pagar la cuota, mirar 412 y 768 y regenerar imágenes de referencia. E10, local sin subir (ca1d5d9bb): faltan sus pantallas de escritorio. Ficha de tabla de E16 en 16b8adbb6: falta R3. ERP de E14, mirado: 3fba12321 va en la última unión; falta R6. El resto, en CONTROL-VISUAL.md. E4: nada pendiente. E8: nada pendiente
228 | E1 | R1 | última | Medida: de 5,05 a 0,34 segundos con 16 grupos. Falta la regresión
239 | E4 | R2 y R6 | última (4f0820f48); **frena** | Los dos vistos
240 | E6 | R1 | última (#1188), si llega con visto | E6 rehace el arreglo. No frena: si no llega, pasa a producción (orquestadora)
243 | E4 | R2 y R4 | última | En trabajo; no tengo el commit
244 | E4 | R2 | última | En trabajo; no tengo el commit
7 | E7 y T2 | R2 | ya en `dev`; depende de la 216 y la 218 | T2 la recorre sobre la 8+9. Se completa recién con la 216 desplegada. En local, 121 de 122 comprobaciones; la que falta es la 218
70 | E17 y T2 | R4 | la guía; el arreglo de E17 entra si llega con vistos | Que E17 confirme que ninguna suspensión ocurre sola (si hay alguna, frena hasta apagarla). La pantalla es la 241, de producción
204 | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final
'''.strip().split('\n')
F = [[c.strip() for c in l.split(' | ')] for l in FILAS]; assert all(len(f) == 5 for f in F), [f for f in F if len(f) != 5]
c = (D / 'CONDICIONES-TEST.md').read_text(); s = c[c.index('## 3. '):c.index('## 4. ')]
tex = dict(re.findall(r'^- \*\*([\dAB-]+)\*\* · (.*?)(?: \([^()]*(?:\([^()]*\)[^()]*)*\))?$', s, re.M))
assert set(tex) == {f[0] for f in F}, (set(tex) ^ {f[0] for f in F}); assert len(F) == len(tex)
o = [f'# Lo que falta aprobar para TEST: {len(F)}', '', f'Generado el {datetime.datetime.now(datetime.timezone.utc):%d/%m, %H:%M} UTC, mirado contra GitHub ese día, con las correcciones de F1. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Cuenta la aprobación sobre el commit exacto, escrita en el PR o confirmada por F1, que la cita al fusionar.', '', '| # | Condición | Dueña | Revisora | Unión | Qué falta |', '|---|---|---|---|---|---|']
o += [f'| {n} | {tex[n].split(";")[0][:140]} | {d} | {r} | {u} | {q} |' for n, d, r, u, q in F]
o += ['', '**Pueden entrar, sin frenar** (orquestadora): los tableros propios de E16 (`-h26`, 60294bd29), con R5 y R7 conformes (F1); falta el visto de R6 sobre ese commit; y los anuncios de E8 (7bf190961), con revisión. Si no llegan a la última unión, van inmediatamente después de TEST.']
o += ['', '**Van a TEST sin número de condición** (orquestadora), ya aprobado y chocando con `dev`: #1047 en 3e83e1174 (R5), avisos preparados que quedaban para siempre; y 3f82db068 (E15), una entrega adelantada ya no traba la lectura de su cobertura, con el visto de R7 por mensaje a F1. #1019 no entra: lo reemplaza #1188, condición 240 (F1). El enlace de E4 va en 945602c17, con el visto de R2. Tampoco entran #985, #1030, #1044, #1050, #1064, #1078, #1086 y #1137 (F1); los iconos de Soporte (46ba50976) sí, con el visto de R2.']
(D / 'LO-QUE-FALTA.md').write_text('\n'.join(o) + '\n'); print(len(F))
