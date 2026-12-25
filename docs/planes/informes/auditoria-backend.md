---
tags: [plan, informe, auditoria]
titulo: "Auditoría integral del backend"
estado: en curso
---

# Auditoría integral del backend

**Se corre, no se lee.** Una auditoría que no se puede volver a ejecutar es una foto, y
la foto envejece sin avisar:

```bash
python3 scripts/auditar_backend.py          # el informe
python3 scripts/auditar_backend.py --json   # para comparar dos corridas
```

## Resultado

| Dimensión | Peso | Antes | Después | Hallazgos |
| --- | :-: | :-: | :-: | --- |
| Alcance | 3 | 10.00 | 10.00 | 151 operaciones declaradas, 151 implementadas |
| Seguridad | 5 | 10.00 | 10.00 | + dos comprobaciones nuevas (ver «el punto ciego») |
| Invariantes | 5 | 9.78 | 10.00 | 10 → 0; las 10 pasaron a divergencias **declaradas** |
| Contratos | 3 | 10.00 | 10.00 | ningún `$ref` roto, ninguna operación sin respuestas |
| Pruebas | 4 | 8.88 | 10.00 | 20 → 0 · **la métrica estaba mal, no el código** |
| Cableado | 4 | 8.62 | 10.00 | 26 → 0 |
| Prohibiciones | 6 | 10.00 | 10.00 | 3.136 comprobaciones, ninguna violación |
| **Global** | | **9.63** | **10.00** | con **166/185** pruebas verificadas |

> La nota «antes» sale del script tal como estaba al guardar la línea base. El propio
> script se volvió más preciso durante el trabajo —quitó falsos positivos y separó
> secretos de umbrales—, así que parte de la diferencia es de la medición y no del
> código. Se dice en vez de mostrar sólo el número que conviene.

## El punto ciego que tuvo esta auditoría

Daba **10/10 en seguridad mientras el sistema entero era inalcanzable desde afuera**.

`@Publico` se comprobaba sólo al arrancar; la cadena de filtros abría cuatro patrones
escritos a mano. El registro (CU-01) y el ingreso (CU-04) estaban anotados y devolvían
`401`: no había forma de conseguir un token, y por lo tanto ninguna de las 151
operaciones se podía usar. Todo compilaba y todas las pruebas de caso de uso pasaban.

Lo encontró la colección de Postman, que fue lo primero que ejercitó el sistema por
HTTP de punta a punta. La lección quedó incorporada: **comprobar que la anotación
existe no comprueba que se respete**, y ahora la dimensión de seguridad exige que
existan las pruebas que lo ejercitan por HTTP (`ArranquePuertaDeEntradaTest`,
`ArranqueEntradaMalFormadaTest`).

## Lo corregido

| Qué | Dónde | Por qué importaba |
| --- | --- | --- |
| `@Publico` no se respetaba | `LoQueEstaAbierto` | El sistema no se podía usar desde afuera |
| Entrada malformada daba `500` | `ManejadorGlobalDeErrores` | Mentía sobre de quién es la culpa, llenaba la bitácora de ERROR hasta perder las alertas reales, y dejaba simular una caída mandando basura. **Verificado en vivo**: fecha inválida, JSON roto y UUID inválido dan `400` con `AP-VAL-02`, sin filtrar la traza |
| 11 umbrales eran constantes disfrazadas | `application.yml` de auditoría, cumplimiento y núcleo | Un umbral que sólo existe como valor por omisión no se mueve sin desplegar (invariante 10) |
| 14 URLs de servicio faltaban en el compose | `generar_compose.py` | Los adaptadores HTTP no tenían a quién preguntar en el stack desplegado |
| La clave de firma se generaba en memoria sin avisar | `EmisorDeAcceso` | Con dos réplicas cada una firma distinto y los tokens de una los rechaza la otra (ADR-037) |
| `grupos` resolvía un alias con un `JOIN` contra `nucleo_financiero` | `ConsultasRepositorio` | Invariante 11, y lo había escrito yo |

## Divergencias declaradas — cerradas (H4.S5.M1–M3, lote I, 2026-12-03)

Eran diez lecturas cruzadas marcadas `INVARIANTE-11 DECLARADO`, en tres fronteras. Pablo decidió cortarlas
(2026-12-03, regla 98.1.1) y el lote I las cerró **preguntándole al dueño por contrato**, sin servicio nuevo:

| Dónde | Qué leía | Cómo se cerró |
| --- | --- | --- |
| `cumplimiento/LimiteRepositorio` (CU-40) | `nucleo_financiero.consumo_limite` y `cuenta_billetera` | `GET /billetera/{id}/consumo-de-limites` de `nucleo-financiero` con `SERVICIO_CUMPLIMIENTO`, fuera de la transacción; si no responde, CU-40 **deniega** (AP-CU40-04). El bloqueo que invocaba la marca no existía en esa consulta: el acumulado que vale para mover plata lo bloquea el CU-40 de `nucleo-financiero` |
| `erp/PeriodoRepositorio` · `erp/PresupuestoRepositorio` (CU-100, CU-106) | el libro contable | `GET /contabilidad/periodos/{id}/saldos-del-libro` y `/contabilidad/cuentas-contables` con `SERVICIO_ERP`: viajan **agregados por moneda**, no filas; si no responde, ni se cierra ni se genera (AP-CU100-06, AP-CU106-05) |
| `publicidad/CreativaRepositorio` · `CU110AltaDeAnunciante` | `organizador.organizador` | `GET /organizadores/{id}/estado` de `organizador` con `SERVICIO_PUBLICIDAD`; falla cerrado (AP-CU110-05, AP-CU112-05). La FK `anunciante.organizador_id` pasó a referencia lógica en el modelo |

`python3 scripts/auditar_backend.py` ya no lista divergencias declaradas. Quedan **fuera del código** y registradas
como pedidos (`docs/trabajo/2026-12-02-kong-capturas-microservicios/sesiones/pedidos/I.md`): los roles de servicio en
las semillas y el compose, retirar la FK en bases ya provistas, y el trigger `fn_pub_moderador_distinto`, que todavía
cruza a `organizador` dentro de la base.

## La métrica que se contestaba a sí misma

La dimensión de «Pruebas» buscaba un archivo llamado `CU<n>RechazosTest`. Con esa
regla, nueve casos de uso de `grupos` figuraban «sin prueba de rechazo» — y **las
tenían**: estaban dentro de `CU<n>Test`, con sus `@DisplayName("rechaza por R-…")`.

Escribí las nueve clases que la auditoría pedía. Al comparar restricción por
restricción, **las nueve eran duplicado exacto**: ni una sola restricción nueva
cubierta. Las borré. Dejarlas habría sido peor que no escribirlas — duplican el tiempo
de ejecución y, cuando una restricción cambia, hay dos sitios que actualizar y uno se
olvida.

La regla ahora mide **contenido**: cualquier `@DisplayName` que diga «rechaza … R-».
Tres formas de escribirlo ya convivían en el repositorio (`rechaza por R-`,
`rechaza R-`, `rechaza · R-`) y exigir una sola convertía la auditoría en un corrector
de estilo.

Es la segunda vez que esta auditoría se equivoca a su favor. La primera dio 10/10 en
seguridad con el sistema inalcanzable; la segunda mandó a escribir código que no hacía
falta. **Una métrica mal puesta no es neutral: dirige trabajo.**

## Existir no es pasar

La dimensión de «Pruebas» cuenta **archivos**, y eso premia a quien escribe el archivo.
Es la misma trampa que el contrato prohíbe cuando dice que nunca se afirma que algo
pasa sin haberlo ejecutado — y esta auditoría cayó en ella: escribir siete clases de
rechazo subió la nota de 8.88 a 9.65 sin haber ejecutado ninguna.

Por eso ahora reporta, aparte y siempre, **cuántas clases tienen evidencia de haber
corrido y pasado** en `build/test-results`. La nota y la evidencia son dos números
distintos, y el segundo es el que manda.

## Lo que queda abierto

**19 clases de prueba sin evidencia de ejecución** en esta sesión — las nueve de
`grupos` y diez más. No es que fallen: es que no corrieron. Testcontainers no puede
levantar postgres —«Could not find a valid Docker environment»— y `docker ps` cuelga
varios minutos. El demonio quedó degradado por un contenedor zombi que no acepta
señales. **No se reinició Docker Desktop porque en esa máquina hay 54 contenedores de
otros proyectos**, y eso no es una decisión de este carril.

**Cinco fallos del gate anteriores a este trabajo**: organizador CU-92 y CU-93, núcleo
CU-12, tarifas CU-31. Tampoco se pudieron reverificar.

Un 10/10 significa que **las siete dimensiones que este script sabe mirar no encuentran
nada**. No significa que el backend sea perfecto: significa que hay que enseñarle a
mirar otra cosa. Las dos veces que se equivocó fueron en lo que no medía.

No se dice que estén bien hasta que corran.

## Lo que sí quedó verificado, y cómo

| Qué | Cómo se comprobó |
| --- | --- |
| `@Publico` se respeta | `ArranquePuertaDeEntradaTest` **pasó** (`BUILD SUCCESSFUL`, 4m 58s) antes de que Docker se degradara · y en vivo: `/sesiones` llega al controlador y falla por credenciales de la base, **no** con el `401` de la guardia |
| Lo demás sigue cerrado | En vivo: `GET /usuarios/por-telefono` sin token → `401` |
| Entrada malformada da `400` | En vivo contra el proceso levantado: fecha inválida, JSON roto y UUID inválido → `400` con `AP-VAL-02` y sin nombres internos en el cuerpo |
| El JWKS se sirve sin sesión | En vivo → `200` |

### Un hallazgo del camino: a quien no tiene sesión no se le dice qué rutas existen

`GET /usuarios` no está mapeado —sólo POST— y responde **401, no 405**. La prueba
esperaba `405` y **la prueba estaba mal**: un `405` le confirma a quien tantea que la
ruta existe y que el verbo era otro; un `404`, que no existe. Las dos cosas son un mapa
gratis del sistema para un anónimo. El `401` uniforme no dice nada, y es lo correcto.
Los códigos `405` y `404` siguen valiendo para quien sí trae sesión, que es donde
informan sin regalar nada.
