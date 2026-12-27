> **AVANCE: 12 / 12 — 100 %.**

# Reporte — Cuarta tanda hacia `dev`

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tanda-cuatro-20261227`, desde `dev` `4d162bbba`. Sin PR abierto.
- Peldaño: `TESTED` para la unión: pruebas de los archivos donde hubo choque. Cada pieza tiene lo suyo en su propio reporte. Nada se desplegó.

## Piezas
| Orden | Punta | Qué trae | Reporte |
|---|---|---|---|
| 1 | `83e58ebff` | Avisos, límite restante, segundo factor de proveedores, tiempos de CI y ALR-67 | [avisos](../2026-12-27-g4-avisos/REPORTE.md) |
| 2 | `a62b58e00` | La cuenta de cobro rechazada se corrige, y se decide lo que se miró | [cuentas](../2026-12-27-f1-cuentas-rechazadas/REPORTE.md) |
| 3 | `0e85b93a3` (antes, `47b0cdfa5` y `c210b37d7`) | Pago automático de la cuota, **apagado** | [pago automático](../2026-12-27-pago-automatico/REPORTE.md) |
| 4 | `fe169277e` | Documentos grandes, memoria y accesos de negocio (ALR-68 y ALR-69) | [archivos](../2026-12-26-s6-archivos/REPORTE.md), [accesos](../2026-12-27-f1-miembros/REPORTE.md) |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las cuatro piezas y `dev` están en la rama; `f4ba6eaa7`, `1e8b4b37d`, `3e5991fe2` y `0c9c8e696` no | `git merge-base --is-ancestor` | PASS · [unión](./evidencia/union.txt) |
| H1.S1.M2 | Generados al día, con clientes y ejemplos | `bash scripts/regenerar.sh`, dos veces | PASS: ninguna de las dos cambió un archivo |
| H1.S1.M3 | La base de `dev` con datos se actualiza dos veces | `sql/aplicar.sql` y `60_semillas/sembrar.sql` | PASS: una tabla, cinco columnas en las tablas que ya estaban, tres funciones, un índice en los hechos de `nucleo-financiero` y 21 filas nuevas; lo guardado sigue y la segunda no cambia nada. `prueba_humo.sql`: 193 OK, 0 FALLA · [base](./evidencia/base.txt) |
| H1.S1.M4 | Los cuatro ajustes de la revisión | `CU18RechazadaSinDecisionTest`, `dialogo-de-acto-correo.spec.ts` | PASS; sin el WARN fallan 3, sin la guarda del diálogo falla 1 · [pruebas](./evidencia/pruebas.txt) |
| H1.S1.M5 | Compila todo, con sus pruebas, y pasa lo que toca cada choque | `./gradlew testClasses` y pruebas por clase | PASS, 0 fallas · [pruebas](./evidencia/pruebas.txt) |
| H1.S1.M6 | Los 17 verificadores | `scripts/verificar_*.py` | PASS · [verificadores](./evidencia/verificadores.txt) |
| H1.S2.M1 | `AlarmasContratoTest` queda en tres clases por tema, más el lector común | `testBarrido` y `contractTest` | PASS: las mismas 8 pruebas · [pruebas](./evidencia/pruebas.txt) |
| H1.S2.M2 | Formato, lint y tipos de los 11 paquetes | `yarn lint`, `yarn typecheck` | PASS · [pruebas](./evidencia/pruebas.txt) |
| H1.S2.M3 | `c210b37d7` unido, con todo repetido | los comandos de arriba | PASS |
| H1.S2.M4 | Archivos grandes y accesos de negocio unidos, con todo repetido | los comandos de arriba | PASS |
| H1.S2.M5 | Pago automático final (`0e85b93a3`) unido, con todo repetido | los comandos de arriba | PASS |
| H1.S1.M7 | Un único orden de despliegue | abajo | HECHO |

## Choques y cómo se resolvieron
Las dos primeras piezas unieron sin choques. Los seis salieron al unir el pago automático (`47b0cdfa5`), y tres de ellos volvieron con
`c210b37d7`, que pasó ALR-61 y ALR-62 de métricas a consultas sobre la base. Archivos (`fe169277e`) chocó en siete, y el retoque final del pago automático (`0e85b93a3`) en uno, la cantidad de columnas. La tabla dice cómo quedó al final.

| Archivo | Qué chocó | Cómo quedó |
|---|---|---|
| `despliegue/alertas/reglas.yml` | ALR-61, 62, 67, 68 y 69 en el mismo lugar | Las cinco, sin números repetidos |
| `despliegue/ensayos/alarmas/ensayo_metricas.py` | Lista de alarmas y nombres de medidas | ALR-67 con sus 10 casos y ALR-69 con los 3 suyos; los de ALR-61 y ALR-62 salen, porque ahora se prueban contra la base. 42 casos, todos en verde |
| `…/seguridad/AlarmasContratoTest.java` | Nombres de las reglas esperadas | Los cinco nombres, ahora en `AlarmasEsperadasContratoTest` |
| `…/seguridad/AlarmasPorMetricasContratoTest.java` | Medidas declaradas y cuántas reglas por métricas (14 y 15) | Las dos medidas de `erp`, la de los chats y **15** reglas: ALR-61 y ALR-62 ya no son por métricas |
| `scripts/metadata_enriquecida.json` | Cantidad de columnas explicadas (4700 y 4698) | **4711**: las 4697 de `dev`, tres de cuentas, diez del pago automático y una de los chats |
| `docs/Restricciones.md` y `sql/40_reglas/restricciones.sql` | Las funciones de ALR-61, 62 y 68, con sus permisos | Las tres; los dos archivos dicen lo mismo |
| `…/consumo/LecturaDeMovimientos.java` | Qué identifica a cada aviso | La cuenta en revisión y el cambio del pago automático se avisan cada vez |

Contratos, ninguno repetido: `entregas` 7.0.0, `notificaciones` 1.8.0, `identidad` 2.40.0, `nucleo-financiero` 3.47.0, `aportes` 4.13.1, `grupos` 3.15.1.

## Ajustes de la revisión
| Dónde | Qué |
|---|---|
| ALR-67 | Queda anotado que supone una sola copia de `erp` hasta que cada una mande `service.instance.id` |
| `dialogo-de-acto.ts` | Mientras se pide un código, otro toque no pide otro |
| `CU18RegistrarCuentaDestino` | Si la cuenta sigue rechazada después del pedido, queda un WARN con el id de la cuenta y nada más |
| Reporte de cuentas rechazadas | El paso de Kafka es una sola vez |

## Orden de despliegue
Reemplaza a los de cada pieza. Si un paso falla, no se sigue. Base del procedimiento: `despliegue/TEST.md`, «Subida segura a TEST, por etapas».

1. **Antes.** Respaldo de la base. Correr `despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql` y guardar la salida.
   Comprobar que el servidor tiene 256 MiB libres más: `publicidad` y `conversaciones` pasan a 640 MiB cada uno.
   Comprobar que `PAGO_AUTOMATICO_HABILITADO` no está cargada o vale `false`.
2. **Base.** Esquema y semillas. Solo agrega: las versiones que están corriendo siguen andando. Sin la columna
   `conversaciones.miembro_socio_chat.version_sin_aplicar`, la versión nueva de `conversaciones` no funciona.
   El índice nuevo de `nucleo_financiero.evento_dominio` se crea sin `CONCURRENTLY`: mientras se crea, frena las escrituras de esa tabla. Hacerlo en un momento de poco uso.
3. **Temas de Kafka.** `bash despliegue/host/crear-topicos.sh`, desde el checkout de esta versión. Hay uno nuevo: `aportaya.aportes.pago_automatico_cambiado`.
4. **Kafka, UNA sola vez, en el primer despliegue.** Detener `notificaciones` y dejar su grupo al final de
   `aportaya.entregas.cuenta_destino_revision_pedida`, con el comando del [reporte de cuentas](../2026-12-27-f1-cuentas-rechazadas/REPORTE.md#para-desplegar): primero
   `--dry-run`, después `--execute`. **No se repite** en otro despliegue, ni al volver atrás y subir de nuevo: saltearía avisos de seguridad reales.
5. **`notificaciones` 1.8.0** e **`identidad` 2.40.0.** Van antes que quienes les mandan avisos o les piden firmas.
6. **`grupos` 3.15.1**, y después **`aportes` 4.13.1**, con el pago automático apagado.
7. **`nucleo-financiero` 3.47.0**, **`erp`**, **`auditoria`**, **`conversaciones`**, **`publicidad`** y **`kyc`**. No dependen entre sí.
8. **`entregas` 7.0.0 y el backoffice, juntos.** Uno sin el otro no puede decidir cuentas de cobro.
9. **La app.** Solo cambia textos; puede ir en cualquier momento después del paso 8.
10. **Alarmas.** `reglas.yml` con ALR-61, 62, 67, 68 y 69. Va después de la base: ALR-61, 62 y 68 leen funciones nuevas.
11. **Comprobar.** El humo de siempre y el mismo diagnóstico del paso 1.

En TEST un solo push despliega todos los servicios: los pasos 1 a 4 se hacen antes del push, y `notificaciones` queda detenido hasta que suba la versión nueva.
**Volver atrás:** se revierte el código; la base queda como está. `entregas` y el backoffice vuelven juntos.
**Encender el pago automático** es otro paso, con decisión del dueño: `docs/operacion/pago-automatico-habilitar.md`.
Un proceso de `aportes` con `PAGO_AUTOMATICO_HABILITADO=false` apaga **todas** las preferencias al arrancar. Antes de encender, confirmar que la variable vale
`true` en **todas** las réplicas: una sola que arranque en `false` las apaga, y cada persona tendría que encenderla otra vez.

## A medias
ninguna

## Pendiente
Ninguna microtarea. La CI y las demás piezas de la tanda van después.

## Evidencia
[`evidencia/`](./evidencia/): `union.txt`, `base.txt`, `pruebas.txt` y `verificadores.txt`.

## No cubierto
- Las suites completas y los recorridos de navegador: los corre la CI, que todavía no corrió sobre esta unión.
- El orden de despliegue no se ensayó con los servicios levantados, ni el paso de Kafka.
- `ensayo_alarmas.sh` no se corrió sobre la unión. Sus cinco fallas F1 a F5, sobre una base recién creada, las corrige la rama de
  plataforma, que llega después; acá no se tocaron.

## Desvíos del plan
- Los cuatro ajustes van en un solo commit, aparte de las fusiones.
- `verificar_seguridad.py` marcó tres líneas de dos pruebas que llegaron con `fe169277e`. Se reescribieron con las mismas comprobaciones.
- `metadata_enriquecida.json` no lo escribe `regenerar.sh`: se comprobó con `scripts/inyectar_metadata.py`, que da el mismo archivo.

## Riesgos residuales
- Los de cada pieza, en su reporte.
- La punta de cada pieza queda fija: lo que su rama sume después no entra solo.

## Decisiones y ambigüedades
| Tema | Qué se hizo | Quién decide |
|---|---|---|
| Avisar o no los pedidos de revisión viejos que Kafka conserve | El orden los saltea, una sola vez | Quien despliega |
| Encender el pago automático, y si pide un código | Queda apagado | Dueño |
