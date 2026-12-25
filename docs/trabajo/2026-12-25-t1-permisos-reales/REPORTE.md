> **AVANCE: 38 / 39 — 97,4 %.**

# Reporte — Permisos reales de base en todos los servicios (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225` · Decisión: ADR-093
- Peldaño de evidencia alcanzado: REGRESSION_VERIFIED en local: regresión completa de los 17 servicios en verde. No se probó en el servidor de TEST

En los doce servicios sin ejecutora, las pruebas de integración ya corren con el rol con que corre el servicio
desplegado (`svc_*`), y no con el dueño de la base. Eso mostró operaciones que en TEST le fallan a una persona aunque la
suite estaba en verde. Las de esos doce servicios están corregidas. De los otros cinco se
corrigieron solo la compra a un aliado y el acceso al negocio, en `publicidad`; el resto está reproducido y enviado a su
dueña.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pieza común `ComoElServicio`: conexión con el rol del servicio, la del dueño y la sesión de personal | `./gradlew :plataforma:comun-pruebas:integrationTest` | PASS |
| H1.S1.M2 | Relevamiento de los 12 servicios antes de corregir | `integrationTest --continue` | `evidencia/relevamiento.txt` |
| H2.S1.M1 a M12 | Las suites corren con su rol y pasan | `./gradlew :servicios:<x>:integrationTest` | PASS, `evidencia/verificacion.txt` |
| H2.S2.M1 a M12 | Defectos del producto corregidos (tabla siguiente) | las suites de cada servicio | PASS |
| H3.S1.M1 y M2 | Casos de los 5 servicios ajenos reproducidos y enviados | `evidencia/ajenos.txt` | 7 mensajes entregados (E1, E3, E5, E6, E7, E8, E12) |
| H5.S1.M1 a M6 | Las 46 operaciones propias pendientes: 33 ya tenían prueba y el control no la veía, 11 pruebas nuevas, 2 no tocan la base | `python3 scripts/verificar_rol_real.py` | 373 de 548 |
| H4.S1.M1 a M3 | Control en CI con autoprueba, y ADR-093 | `python3 scripts/verificar_rol_real.py --self-test` | PASS |

### Qué estaba roto y se corrigió

| Servicio | Qué le pasaba a la persona | Arreglo |
|---|---|---|
| inversiones | Invertir, ver su posición y rescatar daban error de permisos siempre; el reporte fiscal no veía la instrucción | Se valida que sea suya y se escribe como sistema; lectura de las filas propias |
| grupos | Al retirarse quedaba ACTIVA, con su cupo ya libre y la liquidación emitida | El cambio exige que estuviera ACTIVA y falla si no cambió nada |
| garantia | No podía apelar su sanción; la restringida figuraba como no restringida; quien administra el grupo no podía proponer un reemplazo | Validar y seguir como sistema |
| erp | Pagar una factura de proveedor y cobrar una cuenta fallaban siempre (operación de personal) | Candado consultivo en lugar de `FOR UPDATE` sobre una tabla que no admite cambios |
| kyc | Corregir el vencimiento de su documento respondía que no había expediente | Validar y seguir como sistema |
| publicidad | Comprar a un aliado fallaba siempre; quien administra un negocio no lo veía ni podía invitar | Reglas de fila de E3 y E7: se lee lo propio y se escribe como sistema después de autorizar |
| auditoria (R-SEG-06) | Con retención legal vigente, la base aceptaba borrar todos los datos | La regla compara con el valor que la tabla usa, y CU-07 responde AP-CU07-03 |
| auditoria | Pedir la supresión de sus datos fallaba siempre | El control de retención legal lee el expediente con permiso propio (`SECURITY DEFINER`) |
| cumplimiento | El detector de operaciones inusuales leía cero reglas (tarea del sistema) | Política de solo lectura para el sistema |

En aportes, entregas, organizador, tarifas y transparencia los fallos eran de las pruebas, no del producto.

## A medias

### H5.S2.M2 — operaciones ajenas con sesión de una persona
- Qué anda: 50 de las 51 elegidas tienen resultado con su rol real. Solo falla quitar una reacción, ya enviado a E5.
- Qué no anda: nada conocido en `cambiarClave`; no se pudo ejercitar.
- Qué falta exactamente: una fixtura con la persona y su correo verificado que llegue a cambiar la clave como `svc_identidad`.
- Dónde quedó: commits locales sobre el PR #989, sin subir porque está congelado. Compila.

## Pendiente

ninguna microtarea del plan. Los arreglos de los cinco servicios ajenos no son microtareas de este plan: dependen de sus
dueñas y están en «No cubierto».

## Evidencia

- `evidencia/relevamiento.txt`: los fallos con el rol real antes de corregir.
- `evidencia/defectos-en-rojo.txt`: segunda ronda en rojo (garantia, cumplimiento, grupos).
- `evidencia/rojo-publicidad-y-retencion.txt`: compra, negocio y retención legal antes de corregir.
- `evidencia/ajenos.txt`: casos de los servicios con ejecutora.
- `evidencia/verificacion.txt`: suites finales, SQL y controles.
- Artifact de capturas: ninguno, sin cambio visual.

### Seguridad (regla 90.6)

1. **Amenaza.** Que un arreglo de permisos deje a una persona leer o cambiar lo ajeno.
2. **Control.** La titularidad se valida antes de pasar a sistema. En la base solo se agregó lectura de filas propias
   (inversiones) y lectura del sistema (regla de monitoreo). Ninguna política se apagó y ningún rol recibió un `GRANT`.
3. **Prueba.** Los casos ajenos corren con el rol real, por ejemplo `CU69LecturasDeLaPersonaRolRealTest`,
   `CU21EstadoDelParticipanteRolRealTest`, `CU65Test` y `CU02ExpedienteAutorizacionNegativaTest`.
4. **Resultado.** PASS, en `evidencia/verificacion.txt`.
5. **Riesgo residual.** Donde se escribe como sistema, la barrera es la validación del caso de uso y ya no la fila.
   `fn_seg_validar_anonimizacion` corre con permisos del dueño: solo lee, y nombra la
   tabla con su esquema para que una tabla temporal no la suplante.

### Dinero (regla 91.6)

No cambió ningún importe, asiento ni redondeo: cambió con qué sesión se escribe.

- **Asientos y cuadre:** los comprueban las suites de erp (CU-103, CU-104) y entregas, ahora con el rol real.
- **Idempotencia y concurrencia:** dos pagos simultáneos de la misma factura no superan el saldo (`CU103Test`,
  `CU104Test`); un segundo retiro del grupo se rechaza (`CU65Test`).
- **Reversa:** los casos «compensacion» de esas suites. No se agregó ninguno nuevo.

## No cubierto

- **Los cinco servicios ajenos siguen con defectos** hasta que entren los PR de sus dueñas. El más grave: con el rol real
  ninguna persona puede iniciar el segundo factor (`desafio_step_up`), y por eso tampoco un retiro que lo pida. E1 lo
  corrige en #982.
- **175 de 548 operaciones** todavía no tienen prueba propia con rol real: 2 de los doce servicios, que leen Prometheus y no
  tocan la base, y 173 de los otros cinco. El tope impide que esos números crezcan.
- Los fallos de identidad (130) no se clasificaron uno por uno, y la corrida de publicidad se cortó por una prueba trabada.
- El control de CI es estático: comprueba que la operación se ejercite en una prueba con el rol real, no qué afirma.
- La prueba cambia de rol al conectar. No ejercita el inicio de sesión con clave de cada servicio ni PgBouncer.
- No se probó contra el servidor de TEST ni se revisaron datos que ya hayan quedado mal ahí.

## Desvíos del plan

- El plan pedía entregar en PR chicos, por grupos. Solo hay una rama autorizada, así que es un PR con commits separados
  por servicio. Las reglas de publicidad y la retención legal también van acá, aunque se pidieron en PR propios.
- publicidad estaba fuera de alcance; entró por pedido de la orquestadora, con los arreglos de E3 y E7.
- H2.S2 se agregó durante el trabajo, a medida que aparecieron los defectos.

- La regresión completa encontró tres archivos que llegaban al tope de 300 líneas. Se acortaron sin tocar aserciones.

## Riesgos residuales

- Puede haber en TEST personas que pidieron retirarse y siguen ACTIVAS. Conviene consultarlo antes de desplegar.
- `docs/Restricciones.md` y `sql/40_reglas/restricciones.sql` los tocan otras sesiones. En un conflicto se toma lo de
  `dev` y se vuelve a generar.
- `DetectarOperacionInusual` no tiene todavía quien lo dispare: con la política nueva ya lee sus reglas, pero no corre solo.

- Fuera de alcance, sin tocar: `generar_ddl.py` pisa el `search_path` que cada función `SECURITY DEFINER` declara y no
  deja `pg_temp` al final. Conviene revisarlo aparte.

## Decisiones y ambigüedades

- **Decidido (ADR-093):** la persona lee sus filas, el servicio escribe como sistema después de validar la titularidad.
  Es el criterio que ya usaba la casa.
- **Decidido:** el control usa un tope por servicio que solo puede bajar, en lugar de exigir las 548 operaciones hoy.
- **A confirmar con cumplimiento:** si `BORRADO_PARCIAL` también debe frenarse con retención vigente. Supuesto tomado: no.
- **A confirmar con Pablo:** si se corrigen los retiros que hayan quedado a medias en TEST.
