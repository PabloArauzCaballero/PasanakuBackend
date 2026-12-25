# Cómo se parte la rama grande en PR chicos

Medido el 2026-12-25 contra `origin/dev` (`git grep` de cada pieza): nada de lo que sigue está en `dev`. Lo demás del alta, los paquetes y los accesos ya entró con #977.
Cada PR sale de `dev` del momento, en rama propia, y se prueba solo. No se fusiona la rama grande: se copia cada tema.

| # | PR | Qué trae | Toca | Depende de |
|---|---|---|---|---|
| 1 | Listas simuladas, avisadas | Un control contra listas inventadas queda marcado y se ve en el alta; en producción no arranca con ellas | cumplimiento, publicidad, backoffice, tres columnas | — |
| 2 | Accesos del negocio | Dinero solo con todas las sucursales; dar rol a quien quedó vinculado sin uno; ajustes del portal | publicidad, identidad, portal | — |
| 3 | Grupos en problemas | Reemplazo y disolución con debido proceso, apagados; vista de solo lectura | garantia, grupos, backoffice | #1155 de E12 (su interruptor) |
| 4 | Coincidencias: resolver con cuatro ojos | Historia de controles, pedir datos, confirmar, liberar por otra persona, y la pantalla | cumplimiento, publicidad, backoffice, base | 1 |
| 5 | Quien es parte del negocio no decide | Homónimos con su caso y su pantalla; representantes reemplazados | publicidad, backoffice, base | 4 |
| 6 | El freno llega al dinero | Eventos y consulta del freno, confirmación con cumplimiento antes de cada salida, «por aclarar», ALR-50 apagada | publicidad, cumplimiento, alarmas, base | 4 y 5; **antes** que #1118 y #1125 de E1 |
| 7 | Persona expuesta y dudas de identidad | El aviso a Cumplimiento cuando el resultado es dudoso | kyc, semillas | revisar qué queda después de E18 |

Los avisos al chat (condición 120) y los documentos reservados (116) **se sacan** de la rama grande: van en sus propias ramas, ya listas sobre `dev`.

## Reglas para partirla
- Un PR no lleva piezas de otro: si una tabla la usan dos, va en el primero.
- La numeración se decide al sacar cada uno: contratos (la fija F1), `AP-CU143-16` y siguientes (116 ya usa 15, 16 y 17), y el conteo de tablas selladas.
- Lo generado se regenera; no se copia.
- Cada uno repite sus suites, el barrido y su parte del recorrido real, y vuelve a R4 o R1: el visto bueno sobre la rama grande no vale para la parte.

## Tamaño y orden
- El 4 es el más grande y toca el mismo código que #977 reescribió (`CribarExpediente`, `CribadoPorHttp`, `CU143CribarContraparte`): es donde está el trabajo de unión.
- 1, 2 y 3 no se cruzan entre sí y pueden ir en cualquier orden. 5 y 6 van después del 4.
- El 1 conviene antes de que TEST encienda el control en listas: sin él, un alta aprobada contra listas inventadas no se distingue de una real.
