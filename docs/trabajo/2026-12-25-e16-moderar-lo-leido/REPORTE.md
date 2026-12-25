# Reporte — Se modera lo que se leyó, y «Mis compras» muestra lo que se compró

> **AVANCE: 8 / 8 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-moderar-lo-leido-20261225`, al día con `dev` `09133123a` (PR #1109)
- Peldaño de evidencia alcanzado: `TESTED`. Falta recorrerlo con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La cola entrega la versión de cada pieza y la decisión la exige: si cambió, 409 `AP-CU112-06` sin escribir nada; sin versión, 400 | `:servicios:publicidad:webTest integrationTest` | PASS, 203 y 424 |
| H1.S1.M2 | Editar y aprobar a la vez, 20 veces y en los dos órdenes: nunca queda aprobado algo que no se leyó | `CU112VersionLeidaTest` | PASS |
| H1.S1.M3 | La pantalla avisa, trae lo nuevo, no reenvía sola y conserva el motivo escrito | pruebas del backoffice y `publicidad-moderacion.e2e.ts` | PASS |
| H1.S2.M4 | Cada compra guarda la pieza que se compró | esquema de `dev` y nuestro, dos veces | PASS, [esquema.txt](./evidencia/esquema.txt) |
| H1.S2.M5 | «Mis compras» y las ventas del negocio muestran el título y la imagen de la compra | `CU139CompraRolRealTest`, `VentasDelSocioRepositorioTest` | PASS, con `svc_publicidad` |
| H1.S3.M6 | Una pieza que nadie puede decidir ya no aparece en la cola | `CU112VersionLeidaTest` | PASS |
| H1.S3.M7 | Guardar título e imagen a la vez ya no rechaza ninguno | `CU112VersionLeidaTest` | PASS |
| H1.S3.M8 | Corregir un producto ya no puede trabarse con una cancelación de una compra vieja (P2 de R5) | `CU139CompraRolRealTest` | PASS; con el código anterior espera la compra y falla |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
sobre dev 09133123a:
publicidad: test 131, webTest 203, integrationTest 424, testBarrido 2 — 0 fallas; cobertura en regla
auditoria: test 93, webTest 101, integrationTest 122, testBarrido 2 — 0 fallas
backoffice: 1.880 pruebas, tipos y lint — 0 fallas
navegador: publicidad-moderacion.e2e.ts, 1 recorrido — PASS
humo: OK=162 FALLA=0; actualización desde dev y desde test: 0 líneas distintas
```
- [mutaciones.txt](./evidencia/mutaciones.txt): al quitar cada defensa, sus pruebas fallan. Sin comparar la versión caen 23; sin el bloqueo del producto, 8 de 20.
- Capturas: se miraron escritorio oscuro y móvil claro. No están publicadas en ningún lado.

## No cubierto
- La unión con #999, que todavía no está en `dev` y toca los mismos archivos de publicidad.
- El recorrido con los servicios reales. En el navegador el servidor fue un doble.
- La app: «Mis compras» recibe los mismos campos y no se tocó.

## Desvíos del plan
- Al unir `dev`, que ya trae el marketplace de E3, la pieza de la compra pasó a `AltaDeCompra` y también se guarda cuando una compra a medias se reabre (`ComprasAMediasRepositorio.reabrir`). La foto que tenía el producto al comprarlo se sigue sirviendo (`ImagenesDeLaTiendaRepositorio`).
- R5 propuso crear otra pieza en cada corrección y marcar la anterior como reemplazada. Se hizo con la versión leída, como pidió la orquestadora: frena el mismo caso sin agregar un estado ni acumular piezas. El rechazo sale con `AP-CU112-06` y no con `AP-CU112-01`, para que la pantalla sepa que tiene que traer lo nuevo.
- H1.S3 se agregó por la revisión de R5 a #1101.

## Riesgos residuales
- Una compra hecha con el servidor anterior después de aplicar el esquema queda sin pieza hasta la próxima aplicación. Mientras tanto muestra lo que tenga el producto, como hoy.
- `versionLeida` es obligatoria: servidor y backoffice se despliegan juntos. Con el backoffice anterior, moderar da 400 hasta recargar la página.
- De los productos que ya estaban trabados, la pieza sale de la cola y el producto sigue «En revisión» hasta que el negocio lo corrija. Antes tampoco se podía decidir.

## Decisiones y ambigüedades
- De las compras anteriores no quedó guardado qué se compró. Al aplicar el esquema se les fija la pieza que tiene hoy el producto (`correccion_126_pieza_de_la_compra.sql`, solo donde falta). Si ya se había corregido, se ve lo corregido: el dato original no existe. A confirmar con la orquestadora.
- Las reseñas entre participantes y las denuncias del chat no necesitan versión: ninguna consulta cambia su texto después de escrito.
