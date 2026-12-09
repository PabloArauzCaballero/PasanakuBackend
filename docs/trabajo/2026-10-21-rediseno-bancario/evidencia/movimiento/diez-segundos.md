# H5.S2.M9 — Prueba de diez segundos en cada pantalla raíz (2026-12-09)

`apps/movil/test/capturas/movimiento/videos_de_pantallas_test.dart`: enrutador real, API por contrato
(datos sintéticos declarados), 412 × 915 dp, tema claro, estado «datos». La pantalla se asienta (1 s) y
se graban 10 s a 30 fps. Cada cuadro se compara byte a byte con el anterior: si dos cuadros seguidos
difieren, algo se movió solo.

| Pantalla raíz | Ruta | Cuadros distintos del anterior (de 300) | Lectura |
|---|---|---|---|
| Inicio | `/billetera/inicio` | 0 | Nada se mueve solo |
| Grupos | `/pasanaku/mi-estado` | 0 | Nada se mueve solo |
| Tienda | `/alianzas/tienda` | 0 | Nada se mueve solo |
| Perfil | `/identidad/perfil` | 0 | Nada se mueve solo |
| Ayuda | `/soporte/ayuda` | 1 (el cuadro 1) | Un cambio al asentarse, luego quieta |

Salidas literales: `diez-segundos__<pantalla>.txt`. MP4: `diez-segundos__<pantalla>.mp4` (no versionados).

## No cubierto
Estados cargando (donde el esqueleto sí puede moverse) y «turno actual» (excepción permitida por el CA)
no aparecen en el estado «datos» de estas pantallas: no se midieron. Solo claro y 412 dp. Ayuda: el
cambio del cuadro 1 no se investigó más (un único cuadro, después estable).
