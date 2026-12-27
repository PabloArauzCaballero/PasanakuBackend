# Plan — Cuarta tanda hacia `dev`

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-26-tanda-tres` · Rama: `claude/f1-tanda-cuatro-20261227`, desde `dev` `4d162bbba`
- Resultado observable: una rama con las ocho piezas aprobadas unidas, generados al día y un solo orden de despliegue.
- Kill-test: una pieza que no sea antecesora de la rama, o una corrida de los generadores que cambie algo.

## Alcance
- IN: avisos (`83e58ebff`), cuentas rechazadas (`a62b58e00`), pago automático apagado (`47b0cdfa5`, después `c210b37d7` y al final `0e85b93a3`), archivos y accesos de negocio (`fe169277e`), plataforma (`53eba838e`), mora (`ea806732c`), tarifas (`5fad29d3d`), banco (`792a09220`) y cuatro ajustes de la revisión.
- OUT: abrir el PR, encender el pago automático y las suites completas, que corre la CI. Las demás piezas de la tanda se suman después.

## H1 — Las cinco piezas en una rama
**CA:** Dadas las cinco piezas aprobadas, cuando se unen, entonces ninguna pierde lo suyo y la base de `dev` se actualiza sin tocar sus datos.
**DoD:** los comandos de abajo. **Estado:** HECHO

### H1.S1 — Unión, ajustes y comprobación
**CA:** cada choque resuelto con las dos partes. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir las cinco, con commits de fusión | Las cinco y `dev` son antecesores | `git merge-base --is-ancestor` | HECHO |
| H1.S1.M2 | Generados al día | La segunda corrida no cambia nada | `bash scripts/regenerar.sh`, dos veces | HECHO |
| H1.S1.M3 | Base de `dev` con datos | Dos vueltas; la segunda no cambia nada | `sql/aplicar.sql` y `sembrar.sql` | HECHO |
| H1.S1.M4 | Cuatro ajustes de la revisión | Los dos de código fallan sin el cambio | `CU18RechazadaSinDecisionTest`, `dialogo-de-acto-correo.spec.ts` | HECHO |
| H1.S1.M5 | Compilar todo y probar donde hubo choque | 0 fallas | `./gradlew testClasses` y las pruebas de esos archivos | HECHO |
| H1.S1.M6 | Los 18 verificadores | Todos en verde | `scripts/verificar_*.py` | HECHO |
| H1.S1.M7 | Un único orden de despliegue | Cada dependencia entre piezas está en un paso | REPORTE | HECHO |

### H1.S2 — Lo que mostró la CI y el pago automático final
**CA:** los dos rojos de la CI sobre `d80443e44` no vuelven. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Partir `AlarmasContratoTest`, que llegó a 300 líneas | Las mismas 8 pruebas, en archivos de menos de 200 | `./gradlew testBarrido` y `contractTest` de comun-pruebas | HECHO |
| H1.S2.M2 | Formato y análisis de la app y los demás paquetes | 0 errores en los 11 | `yarn lint`, `yarn typecheck` | HECHO |
| H1.S2.M3 | Sumar `c210b37d7` y repetir M2, M3, M5 y M6 | Las mismas condiciones | los mismos comandos | HECHO |
| H1.S2.M4 | Sumar `fe169277e` y repetir lo mismo | Las mismas condiciones; ALR-68 y ALR-69 en la lista | los mismos comandos | HECHO |
| H1.S2.M5 | Sumar `0e85b93a3`, el retoque final del pago automático, y repetir lo mismo | Las mismas condiciones | los mismos comandos | HECHO |
| H1.S2.M6 | Sumar `53eba838e` y repetir lo mismo | Las mismas condiciones, y 0 fallas en el ensayo de alarmas | los mismos comandos y `ensayo_alarmas.sh` | HECHO |
| H1.S2.M7 | Códigos de prueba que no se repitan en columnas únicas | Salen de un contador | `SufijoUnicoTest`, `CU12ClaveCompartidaTest`, `testBarrido` | HECHO |
| H1.S2.M8 | Sumar `ea806732c` (mora, servidor y app) y repetir lo mismo | Las mismas condiciones; `aportes` y `grupos` con números nuevos | los mismos comandos y `test_front.sh` | HECHO |
| H1.S2.M9 | Dos pruebas de la app sobre «Crear grupo» | Fallan sin el cambio | `idempotencia_por_intento_test.dart`, `crear_grupo_tras_corte_test.dart` | HECHO |

### H1.S3 — Tarifas, banco y lo que pidió la revisión
**CA:** las dos piezas quedan enteras y cada ajuste tiene una prueba que falla sin él. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Sumar `d43ba4ef5` y después `5fad29d3d` (tarifas) y repetir lo mismo | Las mismas condiciones; las tres consultas previas en SEGUIR después de sembrar | los mismos comandos y `despliegue/diagnosticos/` | HECHO |
| H1.S3.M2 | Sumar `aaa78f059` y después `792a09220` (banco) y repetir lo mismo | Las mismas condiciones; `entregas` por encima de 7.0.0 con los campos de las dos | los mismos comandos y `ng test` | HECHO |
| H1.S3.M3 | La prueba de memoria de las fotos no depende de la carga de la máquina | Verde con carga; roja con una fuga de 0,5 MB por foto y con un cupo de dos copias | `CU152MemoriaMinioRealTest` | HECHO |
| H1.S3.M4 | «Crear grupo» cierra su intento aunque la persona haya salido | Falla sin el cambio | `crear_grupo_tras_corte_test.dart` | HECHO |
| H1.S3.M5 | Un control del máximo del tope del recargo | Falla si uno de los seis lugares difiere | `TopeDelRecargoContratoTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un choque resuelto a favor de una sola pieza | Se pierde una alarma o un aviso | Contar reglas y correr los contratos de alarmas |
| La rama del pago automático sigue avanzando | Entra algo sin aprobar | Unir el commit exacto |
