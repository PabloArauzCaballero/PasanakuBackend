"""LO-QUE-FALTA.md: las condiciones de TEST sin aprobar, con duena, revisora y union. Falla si no coincide con tres-grupos.py."""
import re, pathlib
D = pathlib.Path(__file__).resolve().parent.parent
FILAS = '''
28 | E15 | R7, por mensaje | E14, #1177 | Veredicto escrito sobre 91049fa22
30 | E15 | R7, por mensaje | E14, #1177 | Igual que la 28
94 | E14 | R7 y R6 | E14, #1177 | Veredictos escritos sobre 7f590752d; R5 ya está
104 | E14 | R7; R5 ya aprobó | E14, #1177 | Igual que la 94
121-A | E14 | R7 y R6 | E14, #1177 | Igual que la 94
48 | E13 | R6 y R4 | 9 (#1175) | R4: no conforme en 67d7ce791; falta sobre d9c1ca228. La 9 trae todo menos 3 commits
56 | E13 | R6 y R4 | 9 (#1175) | Igual que la 48
78 | E13 | R6 y R4 | 9 (#1175) | Igual que la 48; dice 0 tareas que nadie pueda terminar
93 | E13 | R6 y R4 | 9 (#1175) | Igual que la 48
116 | E13 y E7 | R6 y R4 | 9 (#1175) | Igual que la 48; confirmar la parte de E7
53 | E3 | R1; R2 ya aprobó | 9 (#1178) | R1 sobre 9acea03e6. A la 9 le falta ese último commit
54 | E3 | R1; R2 ya aprobó | 9 (#1178) | Igual que la 53
97 | E3 | R1; R2 ya aprobó | 9 (#1178) | Igual que la 53
88 | E18 | R4 y R6 | 9, adentro | Veredictos escritos
194 | E1 | R7 | 9 (#1170) | R7 sobre c7c480e1c. A la 9 le faltan 2 commits
65 | E2 | R1 | 9 | Subir la app (`-h7`)
205 | E2 | R1 | 9 | Subir la app (`-h4`)
208 | E2, con E4 | R1 | 9 | Subir la app (`-h7`); E8 la repite con servicios reales
181 | E1, E6, E2 | R1 y R4 | 5 en `dev`, 6 y 9 | La app `-h4` de E2, y el visto escrito de #1151
176 | E16 | R6 | 6, adentro | Veredicto escrito de R6 sobre #1145
198 | E17 | R4 | 6, adentro | R4 dio conforme a la unión; confirmar que cierra la condición
64-A | E7 | R4 | última | Partir la rama grande en PR; puede pasar a después si entra la 185
120 | E7 | R4 | última | Partir la rama grande en PR
216 | E7 | R4 y R2 | última | Primer PR de la rama grande
218 | E7 | R4 | última | Partir la rama grande en PR
58 | E10 | R4 ya dio conforme | última (#995) | Que E10 y R4 digan por escrito que la cierra
209 | E10 y E3 | R3; R4 vio la parte de Kong | última (#995) y 9 (#1178) | Probarla con servicios reales (E8)
210 | T1 | R4; R2 ya aprobó la app | última (#1179) | R4 en el servidor
219 | E5 | R5 | última (#1174) | Confirmar que está en c8a576eb2, que R5 ya aprobó
203 | E6 | R1, R7 y T2 | última (#1107) | Veredictos y el control contra el proveedor
214 | E16 | R6 y R4 | última | Abrir PR; está en eec0052ab
215 | E8, con V1 | R2 | última | Subir la rama
224 | E8, con V1 | R2 | última | Va con la 215
63 | E8 | R2 | última | Subir la rama `-h5`
111 | E9 | sin asignar | última | Subir la rama de fotos
127 | E9 | sin asignar | última | Subir la rama
217 | E6 y E14 | R3 y R7 | última | No encontré rama; #1177 la pide antes de fusionar
225 | E11, E2, E16 | sin asignar | última | No encontré rama
197 | E12 | sin asignar | ninguna | Está en a615e5528; puede pasar a después
202 | V1, V2, V3 | R1, R2 y R6 | última | Solo encontré la rama de V1 (dfc28e5fe)
7 | E7 y T2 | R2 | ya en `dev` | Un alta de proveedor completa, de punta a punta
70 | E17 | R4 | ya en `dev` | Que E17 confirme su parte
204 | D1 y T1 | orquestadora | la guía, y la 8 | Entrar la 8 (alarmas) y repetir los frenos en el ensayo final
'''.strip().split('\n')
F = [[c.strip() for c in l.split(' | ')] for l in FILAS]; assert all(len(f) == 5 for f in F), [f for f in F if len(f) != 5]
c = (D / 'CONDICIONES-TEST.md').read_text(); s = c[c.index('## 3. '):c.index('## 4. ')]
tex = dict(re.findall(r'^- \*\*([\dAB-]+)\*\* · (.*?)(?: \([^()]*(?:\([^()]*\)[^()]*)*\))?$', s, re.M))
assert set(tex) == {f[0] for f in F}, (set(tex) ^ {f[0] for f in F}); assert len(F) == len(tex)
o = [f'# Lo que falta aprobar para TEST: {len(F)}', '', 'Mirado contra GitHub el 25/12, 21:50 UTC. «Unión» es donde comprobé que está el commit, o donde F1 la espera. Sale de `ensayo/lo-que-falta.py`. Una aprobación cuenta cuando está escrita sobre el commit exacto.', '', '| # | Condición | Dueña | Revisora | Unión | Qué falta |', '|---|---|---|---|---|---|']
o += [f'| {n} | {tex[n].split(";")[0][:140]} | {d} | {r} | {u} | {q} |' for n, d, r, u, q in F]
(D / 'LO-QUE-FALTA.md').write_text('\n'.join(o) + '\n'); print(len(F))
