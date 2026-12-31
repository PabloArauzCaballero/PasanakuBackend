# Módulo 14 — Publicidad y Campañas

> **Pregunta de negocio que responde este módulo:**
> *¿Puede un partner pagar para que la app le muestre publicidad a los
> usuarios, con la misma seriedad con la que cobra un aporte — sin abrir un
> segundo sistema de facturación ni convertir a un organizador en vendedor de
> su propio grupo?*

Este módulo es enteramente nuevo: no existía ninguna entidad de publicidad en
el modelo. `campana_promocional` (módulo 11) es algo distinto — un descuento
de comisión que la plataforma le da a un usuario — y no se toca ni se
confunde con esto.

El diseño fusiona dos referencias de industria porque resuelven problemas
distintos:

- **PedidosYa / Yango Ads** — inventario de espacios *propios* de la app:
  banner de inicio, listado destacado, notificación patrocinada. Es la parte
  "dónde se muestra".
- **Meta Ads** — la jerarquía cuenta → campaña → conjunto de anuncios →
  anuncio, con segmentación de audiencia y puja por conjunto. Es la parte
  "a quién se le muestra, cuánto se paga y cómo se reparte el presupuesto".

## Quién anuncia: `anunciante`

> [!important] RN-18 no se toca
> El módulo 07 establece que el organizador **nunca** percibe un ingreso por
> administrar (`07_organizador_automatizacion.md`). Este módulo lo respeta al
> pie de la letra: **un anunciante siempre paga, nunca cobra.** Cuando el
> anunciante es un organizador promocionando su propio grupo, el gasto es
> suyo — como cualquier otro gasto operativo — y no existe ninguna columna en
> todo el módulo que represente un ingreso o reparto hacia él.

Los anunciantes se decidieron como una categoría **unificada** (`anunciante`)
en vez de dos módulos separados, porque el negocio los trata igual: ambos
contratan el mismo servicio, con la misma cuenta publicitaria, la misma
jerarquía de campaña y la misma facturación.

- **`socio_comercial`** — un negocio externo (una marca, un comercio) que no
  tiene rol operativo en la plataforma. No es `usuario` ni `organizador`: es
  alguien que quiere visibilidad ante la base de usuarios de AportaYa sin
  participar de ningún pasanaku.
- **`anunciante`** — la entidad que efectivamente contrata: `tipo` decide si
  el anunciante es un `organizador` existente (M07) o un `socio_comercial`
  nuevo, con un CHECK que exige exactamente una de las dos referencias según
  el tipo. Todo lo demás del módulo (cuenta publicitaria, campaña, factura)
  cuelga de `anunciante`, no de `organizador` ni de `socio_comercial`
  directamente — así el resto del modelo no necesita saber si detrás hay un
  organizador o un tercero.

Perfil público del socio en la tienda (MKT Ola 1, H1.S3.M1, [[CU-140 Explorar la tienda por categorías, búsqueda y filtros]]):

- `logo_url`: la imagen que identifica al socio en su página y en las tarjetas de la tienda. Opcional: sin logo la app muestra sus iniciales. Es un dato público que el socio decide mostrar, nunca un documento.
- `descripcion`: el texto corto con el que el socio se presenta a los compradores. Opcional, público, sin datos de contacto (el filtro de la Ola 2 lo revisa al editarse).

**Por qué debe existir esta unificación y no dos módulos paralelos**: sin
`anunciante`, cada tabla de campaña necesitaría dos FK opcionales (una a
organizador, otra a socio comercial) repetidas en cada entidad de la cadena.
Con `anunciante` como punto único, el resto del módulo es agnóstico a quién
hay detrás.

## Cuenta y campaña publicitaria

| Tabla | Qué es |
| --- | --- |
| `cuenta_publicitaria` | La cuenta de facturación de un anunciante: límite de gasto mensual, saldo consumido, estado. |
| `campana_publicitaria` | Objetivo, presupuesto total y vigencia de una campaña. |

**Para qué sirve (negocio)**: separa "quién es el anunciante" de "cuánto está
gastando y en qué". Un mismo anunciante puede tener varias campañas activas
(una para captar postulantes a su grupo, otra para descargas de la app) y el
límite de gasto se controla a nivel de cuenta, no de campaña, para que el
anunciante no pueda desbordar su presupuesto abriendo campañas nuevas.

**A nivel de sistema**: `campana_publicitaria.estado` incluye `EN_REVISION`:
una campaña no pasa a `ACTIVA` sola. Igual que las piezas creativas (más
abajo), la aprobación es un paso explícito con `aprobada_por`.

## Segmentación e inventario

| Tabla | Qué es |
| --- | --- |
| `segmento_audiencia` | Un criterio de targeting reutilizable (ubicación, nivel de KYC, actividad en grupos, etc.). |
| `espacio_publicitario` | El catálogo de inventario propio de la app: dónde puede aparecer un anuncio. |
| `conjunto_anuncios` | Une una campaña con un segmento, un espacio y un presupuesto/puja concretos — el equivalente al *ad set* de Meta. |

**Por qué debe existir `espacio_publicitario` como catálogo y no como texto
libre**: el inventario de una app financiera es limitado y sensible — no se
puede poner un banner de un tercero en medio del flujo de pago. Tener el
inventario como catálogo con `capacidad_maxima_simultanea` permite controlar
cuántos anuncios compiten por el mismo espacio a la vez, y qué espacios
existen es una decisión de producto, no algo que cualquier anunciante
inventa.

**A nivel de sistema**: `conjunto_anuncios.presupuesto_diario` y
`puja_maxima` acotan el gasto sin necesitar una tabla de subasta separada — el
conjunto pasa a `AGOTADO` cuando el worker de entrega (fase 9) detecta que
alcanzó su presupuesto del día. Es deliberadamente más simple que una subasta
en tiempo real completa: el inventario de esta app es chico comparado con
Meta, y una subasta de segundo precio sería complejidad sin beneficio hoy.

## Creatividad y moderación

| Tabla | Qué es |
| --- | --- |
| `pieza_creativa` | La imagen/texto/video concreto de un anuncio. |
| `revision_creativa` | La aprobación o rechazo de una pieza, con motivo. |
| `anuncio` | Une un conjunto de anuncios con una pieza creativa aprobada. |

> [!important] Moderación previa, no posterior
> Ninguna `pieza_creativa` llega a `anuncio` sin pasar por una
> `revision_creativa` con `decision = APROBADA`. No existe un camino donde un
> anunciante publique directamente y alguien lo baje después si resulta
> problemático — el mismo principio de "revisar antes de exponer" que ya
> aplica en otros lugares del sistema donde algo se muestra a terceros.

**Por qué debe existir por separado de `anuncio`**: una pieza creativa puede
reutilizarse en varios `anuncio` (la misma imagen en distintos conjuntos), y
puede volver a revisión si el anunciante la reemplaza. Fusionarla con
`anuncio` obligaría a re-moderar y a duplicar el archivo cada vez que se
reutiliza.

## Catálogo de aliados

| Tabla | Qué es |
| --- | --- |
| `publicacion_comercial` | Lo que un socio comercial ACTIVO ofrece en la tienda de la app, con precio en bolivianos. |
| `compra_a_aliado` | Una compra de una persona a un aliado, pagada con saldo que queda retenido hasta la entrega. |
| `compra_a_aliado_operacion` | La clave de idempotencia de cada confirmación de entrega o cancelación de una compra. |
| `representante_socio_comercial` | Qué usuario actúa en nombre de un socio comercial (confirma las entregas). |
| `sucursal_socio` | Dónde atiende un negocio y se retira una compra: dirección, ubicación, horario y estado. |
| `publicacion_imagen` | Las fotos adicionales de una publicación, cada una con su moderación. |
| `publicacion_guardada` | Lo que una persona guardó de la tienda para ver después. |
| `codigo_de_entrega` | El código de un solo uso con el que quien compró autoriza la entrega. |

- `categoria_id`: la categoría de la tienda a la que pertenece la oferta ([[categoria_comercial]]); es lo que filtra el carrusel de categorías. Nace opcional para no romper las ofertas que ya existían (expandir, regla 97.3.5) y se vuelve obligatoria cuando todas tengan una (R-PUB-09).

**Para qué sirve**: es la tienda de aliados de la app (decisión de Pablo D1-b,
2026-12-04): la persona ve qué ofrece cada aliado y cuánto cuesta. El título, el
texto y la imagen son los de una `pieza_creativa` **APROBADA** (la moderación
previa de M14 vale también acá); lo único nuevo es lo comercial: precio y
moneda (siempre bolivianos, R-PUB-07), plazo de entrega estimado, vigencia y estado de la
publicación. El nombre que ve la persona es la razón social del socio verificado: la bóveda
todavía no modela un nombre comercial aparte.

**Por qué debe existir**: `pieza_creativa` describe qué se muestra, no qué se
vende ni a cuánto. Ponerle precio a la pieza mezclaría la moderación de un
anuncio con una oferta comercial que tiene su propio ciclo (se pausa, vence o
se retira sin volver a moderar). Es la primera tabla de `CommercialPublication`
(M16, `docs/planes/21 …` §1.1), apoyada en M14 como pide ese plan.

**A nivel de sistema**: lectura para participantes con sesión
(`listarCatalogoDeAliados`, `verPublicacionDeAliado`, [[CU-138 Consultar el catálogo de aliados]]). La compra
([[CU-139 Comprar a un aliado con saldo retenido]]) reserva stock (`stock_total` NULL = sin tope,
`stock_reservado` nunca lo supera, R-PUB-08). Los aliados de TEST son
**sintéticos de demostración** (`infra/seeders/dev/`), nunca comercios reales.

### `compra_a_aliado`

**Qué es**: la compra de una oferta de la tienda por una persona, con su estado
(`PENDIENTE_RETENCION → RETENIDA → ENTREGA_CONFIRMADA → PAGADA`, o `LIBERADA` / `RECHAZADA`
/ `PAGO_FALLIDO`), el precio fijado por el servidor y su moneda.

**Para qué sirve**: orquesta la saga de CU-139 desde `publicidad` y atribuye cada pago al
aliado que corresponde, cosa que el libro no hace (núcleo acredita una sola obligación con
aliados por moneda). La plata **no pasa por acá**: `cuenta_billetera_id`, `retencion_id` y
`transaccion_pago_id` son referencias lógicas a `nucleo_financiero`, sin clave foránea
(regla 98.1.1).

**Por qué debe existir**: sin ella, un doble envío crearía dos retenciones
(`clave_idempotencia` UNIQUE lo impide), la carrera «confirma vs. vence» no tendría un lugar
donde resolverse con la precondición en el `UPDATE`, y el stock se devolvería más de una vez.

- `sucursal_socio_id`: la sucursal elegida para retirar ([[sucursal_socio]]); vacía si se coordina con el negocio. La fija la compra y no cambia (R-PUB-17).
- `entregada_en`: cuándo se confirmó la entrega con el código.
- `entregada_por`: qué usuario del negocio la confirmó.
- `pago_revertido_en`: cuándo se reversó el pago al negocio (CU-14). El estado no cambia: la entrega ocurrió igual.
- `ultimo_error`: con qué código falló la última vez que se intentó terminarla (el de núcleo, un estado HTTP, `SIN_RESPUESTA` o `INESPERADO`). Nunca un mensaje.

### `sucursal_socio`

**Qué es**: un local de un negocio verificado, con dirección, ubicación, horario y estado.

**Para qué sirve**: que quien compra elija dónde retirar y que la tienda ordene por cercanía.

**Por qué debe existir**: sin un lugar de retiro registrado, la entrega se arregla por fuera de la
plataforma y no queda evidencia de dónde ocurrió. Una sucursal no se borra: se pasa a `INACTIVA`,
porque sus compras la siguen nombrando (R-PUB-17).

- `socio_comercial_id`: el negocio dueño.
- `nombre`: cómo la llama el negocio; único dentro de él, sin distinguir mayúsculas ni acentos.
- `direccion`: la dirección que ve quien compra.
- `ciudad`: la ciudad o localidad, escrita por el negocio (no es un catálogo oficial).
- `referencia`: cómo llegar.
- `latitud`: grados WGS 84 con seis decimales.
- `longitud`: grados WGS 84 con seis decimales.
- `horario`: lista de tramos `{dia, abre, cierra}` en hora de Bolivia; `dia` de 1 (lunes) a 7 (domingo). Vacía = a consultar.
- `estado`: `ACTIVA` o `INACTIVA`; inactiva no se ofrece para compras nuevas.
- `clave_idempotencia`: la clave del alta; repetirla devuelve la misma sucursal.
- `creada_en`: cuándo se dio de alta.
- `actualizada_en`: la última edición.

### `publicacion_imagen`

**Qué es**: una foto adicional de una publicación.

**Para qué sirve**: mostrar el producto desde varios ángulos. La portada sigue siendo la pieza de la
publicación.

**Por qué debe existir**: una pieza creativa tiene un solo recurso. Cada foto es su propia pieza
para reusar la moderación previa (R-PUB-04) sin sacar de la venta un producto por sumarle una foto.

- `publicacion_comercial_id`: la publicación que ilustra.
- `pieza_creativa_id`: la pieza con el archivo y su moderación; una pieza es una sola foto.
- `orden`: su lugar, de 1 a 9 (R-PUB-18).
- `texto_alternativo`: qué muestra, para quien no la ve.
- `creada_en`: cuándo se subió.
- `quitada_en`: cuándo el negocio la quitó; vacía mientras se muestra. Quitada libera su lugar, no se
  sirve y sale de la cola de moderación.

### `publicacion_guardada`

**Qué es**: una publicación que una persona marcó para ver después.

**Para qué sirve**: la lista «Guardados» de la tienda.

**Por qué debe existir**: es dato de la persona y tiene que seguirla entre teléfonos. Solo ella la ve
(política de fila) y no se le informa al negocio.

- `usuario_id`: quien la guardó.
- `publicacion_comercial_id`: lo que guardó; una vez por persona (R-PUB-19).
- `guardada_en`: cuándo.
- `quitada_en`: cuándo la quitó; vacía mientras está guardada. Guardarla de nuevo la revive.

### `codigo_de_entrega`

**Qué es**: un código de ocho dígitos, de un solo uso, que quien compró muestra al recibir.

**Para qué sirve**: que la entrega la autorice quien pagó. Con él, el negocio confirma y cobra.

**Por qué debe existir**: si el negocio pudiera confirmar solo, la retención no protegería a nadie.
La base exige un código usado para pasar la compra a `ENTREGA_CONFIRMADA` (R-PUB-21).

- `compra_a_aliado_id`: la compra que entrega.
- `codigo_hash`: HMAC-SHA-256 del código con un secreto del servicio; el código nunca se guarda.
- `emitido_en`: cuándo se pidió.
- `vence_en`: hasta cuándo sirve (10 minutos, sin pasar del vencimiento de la compra).
- `intentos`: cuántas veces se escribió mal; al llegar al tope hay que pedir otro.
- `usado_en`: cuándo se usó; una sola vez.
- `anulado_en`: cuándo dejó de valer porque se pidió otro.

### `compra_a_aliado_operacion`

**Qué es**: una fila por cada confirmación de entrega o cancelación pedida con su
`Idempotency-Key`.

**Para qué sirve**: que repetir la misma operación con la misma clave devuelva lo mismo, y que
la misma clave usada para otra compra se rechace (AP-CU139-08).

**Por qué debe existir**: la clave de la compra identifica la compra, no las operaciones
posteriores; sin esta tabla la confirmación no sería idempotente por su propia clave.

### `representante_socio_comercial`

**Qué es**: el vínculo entre un usuario y el socio comercial al que representa, `ACTIVO` o
`REVOCADO`, con quién lo registró.

**Para qué sirve**: es el control a nivel de objeto (BOLA) de la confirmación de entrega:
solo un representante activo del socio dueño de la compra la confirma; cualquier otra persona
recibe 404.

**Por qué debe existir**: el modelo no tenía cómo decir qué persona actúa por un comercio;
confiar en un rol genérico dejaría que cualquier aliado confirme compras de otro.

- `version`: sube con cada cambio de rol o de acceso (R-PUB-22). Vacía en las filas anteriores a esa
  regla: vale 0.
- `version_difundida`: la última versión que se avisó a los demás servicios con
  `publicidad.miembro_de_socio_actualizado`. El chat arma con ese aviso quién atiende a cada negocio
  ([[ADR-070 Servicio conversaciones]]).

## Tienda: categorías, reseñas y sugerencias

Marketplace Ola 1 (decisiones de Pablo del 2026-12-05, `docs/trabajo/2026-12-05-marketplace-socios/DECISIONES.md`):
la tienda se recorre por categorías, quien compró califica y reseña, y le sugiere cosas al socio.
Todo vive en `publicidad` porque la compra vive acá ([[compra_a_aliado]]) y la regla de
elegibilidad se verifica contra ella en la misma base, sin saltos entre servicios.

### `categoria_comercial`

**Qué es**: el catálogo de categorías de la tienda (Almacén y abarrotes, Tecnología, …) como
concepto codificado: un `codigo` estable, el nombre que se muestra, su orden en el carrusel, la
clave de su ícono 3D y si está activa.

**Para qué sirve**: que el carrusel de la app y el filtro `categoria` del catálogo hablen del
mismo conjunto cerrado; que el ícono 3D se encuentre por código sin una tabla de rutas aparte.

**Por qué debe existir**: el `rubro` de texto libre del socio no sirve para filtrar (cada socio
lo escribe distinto) y una enumeración en el código obligaría a desplegar para agregar una
categoría. Es un **catálogo interno**, no oficial: la lista la propuso Claude y la confirma Pablo
antes del primer merge (D7, A1); se siembra desde `infra/seeders/minimos/27-categorias-comerciales.json`.

- `codigo`: identificador estable en mayúsculas (`ALMACEN`, `TECNOLOGIA`…); nunca cambia aunque cambie el nombre. Es lo que viaja en la API (`categoria=ALMACEN`).
- `nombre`: el texto que ve la persona, tal cual.
- `orden`: la posición en el carrusel, de menor a mayor.
- `icono_clave`: la clave del ícono 3D; la app lo resuelve como `assets/categorias/<icono_clave>.webp` (contrato de assets del lote L4).
- `activa`: una categoría inactiva no aparece en el carrusel ni admite publicaciones nuevas; las que ya la tienen se siguen viendo.
- `creada_en`: cuándo se sembró.

### `resena_compra`

**Qué es**: la calificación (1 a 5 estrellas al producto y 1 a 5 al socio) y la reseña opcional
que deja quien compró, **una por compra**, con su estado de moderación y la respuesta del socio.

**Para qué sirve**: que las estrellas de la tienda sean de compradores verificados (D8): solo
existe si la compra es de quien escribe y la entrega está confirmada. Alimenta los promedios de
producto y socio y la analítica de sentimiento del portal (Ola 2).

**Por qué debe existir**: `resena_participante` (M06) califica a personas dentro de un pasanaku y
alimenta la reputación; mezclar ahí opiniones de compras contaminaría el score. Sin la clave
foránea a la compra y el UNIQUE por compra, cualquiera podría calificar sin haber comprado o
calificar diez veces la misma compra.

- `compra_a_aliado_id`: la compra que habilita la reseña; UNIQUE: una compra, una reseña.
- `publicacion_comercial_id` y `socio_comercial_id`: copiados de la compra (no los elige quien escribe), para agregar por producto y por socio sin pasar por la compra.
- `escrita_por`: quien compró; R-PUB-10 exige que sea el mismo `comprada_por` de la compra.
- `estrellas_producto` y `estrellas_socio`: de 1 a 5, enteros; el signo y el rango los fija la base.
- `texto`: la reseña opcional, ya filtrada (groserías y datos personales enmascarados) antes de guardarse.
- `texto_filtrado`: verdadero si el filtro automático enmascaró algo; queda para la moderación y la analítica.
- `estado_moderacion`: `PUBLICADA` al instante; `EN_REVISION` u `OCULTA` solo por decisión de moderación (una denuncia no la cambia, A11).
- `respuesta_socio`, `respondida_por` y `respondida_en`: la respuesta pública del socio, quién de sus representantes la escribió y cuándo; una sola.
- `clave_respuesta`: la `Idempotency-Key` de `responderResena`; repetirla devuelve la misma respuesta. Única entre las reseñas que la tienen; va junto con la respuesta (las cuatro columnas o ninguna) y, una vez escrita, no cambia (R-PUB-10).
- `clave_idempotencia`: la clave del envío; repetirla devuelve la misma reseña.
- `creada_en` y `actualizada_en`: cuándo se escribió y cuándo cambió su estado o su respuesta.

### `denuncia_resena`

**Qué es**: la denuncia de una reseña por parte de cualquier persona con sesión, con su motivo.

**Para qué sirve**: el botón «Denunciar» de D8: la denuncia entra `ABIERTA` a la bandeja de
moderación y la reseña **sigue `PUBLICADA`** hasta que moderación la resuelve (A11); el socio no
la puede borrar por su cuenta ni denunciarla (sus representantes reciben 422 `AP-CU141-08`).

**Por qué debe existir**: sin un registro por denunciante, una misma persona podría denunciar
mil veces la misma reseña (UNIQUE por reseña y denunciante, R-PUB-10) y no habría evidencia de
por qué se ocultó.

- `resena_compra_id`: la reseña denunciada.
- `denunciada_por`: quien denuncia; una denuncia por persona y reseña.
- `motivo`: `OFENSIVA`, `DATOS_PERSONALES`, `FALSA`, `SPAM` u `OTRO`.
- `detalle`: texto opcional de quien denuncia, filtrado igual que la reseña.
- `estado`: `ABIERTA` hasta que moderación la resuelve `PROCEDENTE` o `DESCARTADA`.
- `clave_idempotencia`: la `Idempotency-Key` de `denunciarResena`; repetirla devuelve la misma denuncia.
- `creada_en`: cuándo se denunció.

### `sugerencia_socio`

**Qué es**: una sugerencia de un cliente a un socio (un producto que le gustaría, una mejora)
con 1 a 5 estrellas (D1).

**Para qué sirve**: que el socio la lea en su portal y entre en su analítica (Ola 2), sin
publicarse en la tienda.

**Por qué debe existir**: una reseña califica una compra concreta y es pública; una sugerencia
es una conversación privada con el socio. La habilita una compra entregada del mismo socio
(R-PUB-11), para que solo opinen sus clientes reales.

- `socio_comercial_id`: el socio que la recibe.
- `compra_a_aliado_id`: la compra entregada que habilita la sugerencia; debe ser de quien sugiere y del mismo socio.
- `sugerida_por`: el cliente que sugiere.
- `tipo`: `PRODUCTO`, `MEJORA` u `OTRO`.
- `estrellas`: de 1 a 5.
- `texto`: la sugerencia, filtrada antes de guardarse.
- `texto_filtrado`: verdadero si el filtro enmascaró algo.
- `estado`: `RECIBIDA`, `LEIDA` (el socio la abrió) u `OCULTA` (moderación).
- `clave_idempotencia`: la clave del envío.
- `creada_en`: cuándo se envió.

## Socios: expediente KYB, catálogo y sentimiento (MKT Ola 2)

Lo que hace falta para que un socio comercial sea dado de alta por Operaciones con su paquete KYB
(D11), cargue su catálogo (D12), tenga usuarios con roles en su portal (D14) y reciba un tablero de
sentimiento por reglas (D3). Decisión de diseño en [[ADR-065 Socios · saldo por socio, roles y portal]].

En `socio_comercial` se agregan, todas `NULL` para las filas de antes:

- `matricula_seprec`: la matrícula de comercio del SEPREC; única. Dato protegido: el socio no la edita.
- `domicilio_legal`: el domicilio que figura en el expediente. Protegido.
- `representante_legal_id`: el usuario (M1) que firma por el socio, con KYC aprobado. Protegido.

En `representante_socio_comercial` se agrega `rol` (`ADMIN`, `VENTAS`, `ATENCION`): qué puede hacer
ese usuario en el portal. `NULL` es un representante anterior a la Ola 2, sin acceso al portal.
Desde E7 el rol es una plantilla de permisos y se suman:

- `rol = A_MEDIDA`: los permisos se eligen uno por uno ([[permiso_usuario_socio]]).
- `alcance_sucursales`: `TODAS` o `ELEGIDAS` ([[sucursal_usuario_socio]]); `NULL` es `TODAS`, lo de siempre.
- `version`: sube con cada cambio de acceso; quien guarda sobre una versión vieja recibe 409. `NULL` es 0.
- `revocado_en`: cuándo dejó de ser parte del negocio, la última vez. Volver a darle acceso no la borra. `NULL` con estado `REVOCADO` es una baja anterior a esta columna: no se sabe cuándo fue.

### `expediente_kyb_socio`

**Qué es**: el expediente de debida diligencia de la empresa (KYB) y de su representante (KYP), uno
por socio.

**Para qué sirve**: reúne el estado de la verificación —documentos, KYC del representante, cribado en
listas— y la decisión de Operaciones; el socio pasa a `ACTIVO` solo con el expediente `APROBADO`
(R-PUB-12).

**Por qué debe existir**: `socio_comercial.verificado_por` decía quién, pero no con qué evidencia ni
contra qué listas. Sin el expediente, activar un socio era un clic sin respaldo.

- `socio_comercial_id`: el socio; uno por socio.
- `estado`: `BORRADOR`, `EN_REVISION`, `OBSERVADO`, `APROBADO` o `RECHAZADO`.
- `cribado_id`: el cribado de cumplimiento que respalda la decisión, por valor (sin FK entre servicios).
- `resultado_cribado`: `SIN_COINCIDENCIA`, `COINCIDENCIA_POTENCIAL`, `CONFIRMADA` o `DESCARTADA`.
- `listas_simuladas`: si ese resultado salió de listas inventadas para pruebas; vacío con resultado se lee como que sí.
- `kyc_representante_aprobado`: si identidad informó el KYC del representante legal aprobado.
- `motivo_decision`: por qué se observó o rechazó; sin datos personales.
- `abierto_por`: el operador que abrió el expediente.
- `resuelto_por`: el operador que decidió; distinto de quien lo abrió (segregación de funciones).
- `resuelto_en`: cuándo se decidió.
- `clave_idempotencia`: la clave del alta; reintentar devuelve el mismo expediente.
- `creado_en`: cuándo se abrió.
- `actualizado_en`: el último cambio de estado.
- `version`: sube con cada edición del expediente; `NULL` es 0 (los anteriores a E7).

### `documento_socio_comercial`

**Qué es**: un documento del expediente (NIT, matrícula, poder del representante u otro) guardado en
el almacén de archivos privado.

**Para qué sirve**: que Operaciones lo revise y quede la huella de qué se presentó.

**Por qué debe existir**: el archivo vive en MinIO (ADR-034); la base guarda solo la clave del objeto,
su tipo real y su huella, para probar que no cambió.

- `socio_comercial_id`: el socio dueño del documento.
- `tipo`: `NIT`, `MATRICULA_SEPREC`, `PODER_REPRESENTANTE` u `OTRO`.
- `clave_objeto`: la clave del objeto en el bucket privado; única.
- `tipo_contenido`: el tipo real detectado por el servidor, no el que dijo el navegador.
- `tamano_bytes`: el tamaño; mayor que cero.
- `huella_sha256`: la huella del contenido.
- `estado`: `VIGENTE` o `REEMPLAZADO` (un documento nuevo del mismo tipo reemplaza al anterior).
- `subido_por`: quién lo subió.
- `clave_idempotencia`: la clave de la subida.
- `creado_en`: cuándo se subió.

### `importacion_catalogo`

**Qué es**: una carga masiva del catálogo de un socio desde una planilla CSV o XLSX, con un ZIP de
imágenes opcional.

**Para qué sirve**: mostrar una vista previa con los errores de cada celda antes de crear nada, y
crear las publicaciones recién al confirmar (D12).

**Por qué debe existir**: cargar decenas de productos uno por uno es inviable; cargarlos sin vista
previa publica errores. CONFIRMADA y DESCARTADA son terminales (R-PUB-14).

- `socio_comercial_id`: el socio del catálogo.
- `formato`: `CSV` o `XLSX`.
- `estado`: `CON_ERRORES`, `LISTA`, `CONFIRMADA` o `DESCARTADA`.
- `clave_objeto_planilla`: la planilla en el almacén privado.
- `clave_objeto_imagenes`: el ZIP de imágenes, si lo hubo.
- `filas_total`: filas leídas.
- `filas_validas`: filas sin errores.
- `filas_con_error`: filas con al menos un error.
- `cargada_por`: quién subió la planilla.
- `confirmada_por`: quién la confirmó.
- `confirmada_en`: cuándo se confirmó.
- `clave_idempotencia`: la clave de la carga.
- `creada_en`: cuándo se cargó.
- `actualizada_en`: el último cambio de estado.

### `fila_importacion_catalogo`

**Qué es**: una fila de la planilla, con lo leído y sus errores por celda.

**Para qué sirve**: la vista previa y, al confirmar, el vínculo con la publicación que nació de ella.

**Por qué debe existir**: los errores se muestran asociados a su celda; un error genérico de «la
planilla está mal» no le dice a nadie qué corregir.

- `importacion_catalogo_id`: la importación.
- `numero_fila`: el número de fila en la planilla; único dentro de la importación.
- `datos`: los valores leídos de la fila.
- `errores`: la lista de errores por columna (código y mensaje).
- `estado`: `VALIDA`, `CON_ERROR` o `CREADA`.
- `publicacion_comercial_id`: la publicación creada al confirmar.

### `termino_sentimiento`

**Qué es**: un término con polaridad y peso para el sentimiento por reglas (D3).

**Para qué sirve**: que el tablero del socio clasifique reseñas y sugerencias como positivas o
negativas sin mandar el texto a ningún proveedor externo.

**Por qué debe existir**: el sentimiento se calcula con reglas explicables y administrables. Es un
catálogo **interno propuesto**, no un léxico oficial (A2-7).

- `termino`: el término normalizado (sin acentos ni mayúsculas); único.
- `polaridad`: `POSITIVA` o `NEGATIVA`.
- `peso`: de 1 a 3.
- `activo`: si se usa en el cálculo.
- `creado_en`: cuándo se agregó.

## Alta de proveedores: beneficiarios, permisos y paquetes (E7)

### `permiso_usuario_socio`

**Qué es**: un permiso dado a un usuario `A_MEDIDA` de un negocio.

**Para qué sirve**: que el negocio decida acción por acción qué puede hacer cada persona suya.

**Por qué debe existir**: tres roles fijos obligaban a dar de más («que retire plata para que pueda
cargar una foto»). Lo que se quita no se borra: queda quién lo dio, quién lo quitó y cuándo.

- `representante_socio_comercial_id`: el vínculo de esa persona con ese negocio; los permisos no se comparten entre negocios.
- `permiso`: una acción de la lista cerrada (`PRODUCTOS_EDITAR`, `BILLETERA_RETIRAR`, …).
- `otorgado_por`: quién lo dio; tenía ese permiso cuando lo dio.
- `otorgado_en`: cuándo.
- `revocado_por`: quién lo quitó.
- `revocado_en`: cuándo; vacío mientras vale (uno vigente por permiso, R-PUB-33).

### `sucursal_usuario_socio`

**Qué es**: una sucursal a la que se limita un usuario con `alcance_sucursales = ELEGIDAS`.

**Para qué sirve**: que quien atiende una sucursal vea y toque solo lo de esa sucursal.

**Por qué debe existir**: el permiso dice qué acción; la sucursal dice sobre qué. Sin separarlos haría
falta un permiso por sucursal.

- `representante_socio_comercial_id`: el vínculo limitado.
- `sucursal_id`: la sucursal, por valor; se valida que sea del mismo negocio antes de guardarla.
- `otorgado_por`: quién la asignó.
- `otorgado_en`: cuándo.
- `revocado_por`: quién la quitó.
- `revocado_en`: cuándo; vacío mientras vale (R-PUB-33).

### `beneficiario_final_socio`

**Qué es**: una persona natural declarada como beneficiaria final del negocio.

**Para qué sirve**: saber quién está detrás de la empresa y cribarlo en listas antes de aprobarla.

**Por qué debe existir**: el D.S. 4904 (art. 17) obliga a identificarla en cascada: quien tiene el
porcentaje de participación, si nadie lo tiene quien ejerce el control, y en último caso el máximo
cargo gerencial. Una declaración nueva sustituye a la anterior, que se conserva.

- `socio_comercial_id`: el negocio.
- `nombre`: nombre completo, como figura en su documento. Dato personal: no va a bitácoras.
- `documento`: su documento de identidad; hacia afuera sale enmascarado.
- `criterio`: `PARTICIPACION`, `CONTROL` o `ALTA_GERENCIA`.
- `porcentaje`: su participación; solo con `PARTICIPACION` y sin pasar de 100 entre todas (R-PUB-34).
- `expuesto_politicamente`: si declaró serlo.
- `cribado_id`: el cribado de cumplimiento de esa persona, por valor.
- `resultado_cribado`: su resultado; sin uno limpio no se aprueba (R-PUB-30).
- `listas_simuladas`: si ese resultado salió de listas inventadas para pruebas; vacío con resultado se lee como que sí.
- `declarado_por`: el operador que la cargó.
- `declarado_en`: cuándo.
- `sustituido_en`: cuándo dejó de valer; vacío mientras es parte de la declaración vigente.

### `coincidencia_por_aclarar`

**Qué es**: el aviso de que Cumplimiento confirmó una coincidencia de un negocio y acá no hay un control que la respalde.

**Para qué sirve**: frenar al negocio de inmediato, sin cobrar ni retirar, mientras se aclara (R-PUB-35).

**Por qué debe existir**: si `publicidad` se corta justo después de pedir el control, el aviso llega y no hay dónde
aplicarlo. Fabricar un control dejaba altas pendientes para siempre; no hacer nada dejaba operar al negocio.

- `socio_comercial_id`: el negocio.
- `cribado_id`: el cribado de cumplimiento, por valor; una fila por cada uno.
- `estado`: `ABIERTA` frena. `TRASLADADA`: apareció el control confirmado y frena él. `DESCARTADA`: apareció y su resultado
  vigente es negativo. `LIBERADA`: la levantó otra persona de Cumplimiento.
- `confirmada_por`: quien la confirmó; no la libera ni aprueba a este negocio.
- `recibida_en`: cuándo llegó el aviso. Un resultado negativo pedido antes no la levanta.
- `aclarada_por`: quien la liberó; vacío si se aclaró sola.
- `aclarada_en`: cuándo dejó de frenar por sí misma.

### `cribado_de_socio`

**Qué es**: cada control en listas que se le hizo al negocio, a su representante o a un beneficiario final.

**Para qué sirve**: que una coincidencia no desaparezca. Sin resolver, o confirmada y sin liberar, frena al
negocio aunque después cambien el dueño, el representante o los datos (R-PUB-35).

**Por qué debe existir**: el expediente guarda un solo resultado, el del control vigente. Cambiar a la persona
lo reemplazaba, y con eso alcanzaba para aprobar a un negocio con una coincidencia confirmada.

- `socio_comercial_id`: el negocio.
- `cribado_id`: el cribado de cumplimiento, por valor; una fila por cada uno.
- `sobre`: `NEGOCIO` (con su representante) o `BENEFICIARIO`.
- `nombre`: a quién se controló. Dato personal: no va a bitácoras.
- `documento`: su documento o NIT; hacia afuera sale enmascarado.
- `representante_id`: quién era el representante legal cuando se hizo; vacío en el de un beneficiario.
- `resultado`: `SIN_COINCIDENCIA`, `COINCIDENCIA_POTENCIAL`, `CONFIRMADA` o `DESCARTADA`; se resuelve una vez.
- `listas_simuladas`: si salió de listas inventadas para pruebas.
- `resuelto_por`: el oficial de cumplimiento que la resolvió; no aprueba a este negocio.
- `resuelto_en`: cuándo.
- `liberado_por`: el oficial que levantó el freno de una confirmada; el motivo queda en cumplimiento.
- `liberado_en`: cuándo; vacío mientras frena.
- `creado_en`: cuándo se hizo el control.

### `declaracion_sin_vinculo`

**Qué es**: lo que declara quien va a firmar por un negocio y no tiene un documento que se pueda comparar: que no tiene relación con él. Solo se agrega: no se edita ni se borra.

**Para qué sirve**: que esa persona pueda firmar (condición 190). Vale un año, o hasta que cambie el representante legal (R-PUB-54).

**Por qué debe existir**: sin documento comparable, el sistema no puede afirmar que es ajena; queda constancia de quién lo afirmó y cuándo.

### `representante_legal_anterior`

**Qué es**: quién fue representante legal de un negocio y ya no lo es. Solo se agrega: no se edita ni se borra.

**Para qué sirve**: que haber dejado de representar a un negocio no alcance para decidir sobre él (R-PUB-35).

**Por qué debe existir**: `socio_comercial` guarda solo el representante de hoy; el anterior se perdía si nunca había pasado
por un control en listas.

- `socio_comercial_id`: el negocio.
- `representante_id`: la persona reemplazada. No se llama `usuario_id` a propósito: esa columna haría que cada uno vea solo lo suyo.
- `reemplazado_en`: cuándo dejó de representarlo.

### `actuacion_expediente_kyb`

**Qué es**: quién hizo qué en un expediente. Solo se agrega: no se edita ni se borra.

**Para qué sirve**: que nadie que cargó algo del expediente lo apruebe (R-PUB-30), y reconstruirlo.

**Por qué debe existir**: `abierto_por` solo dice quién lo abrió; si otra persona cargaba los
documentos y después aprobaba, los cuatro ojos eran dos.

- `socio_comercial_id`: el negocio.
- `realizada_por`: el operador.
- `tipo`: `DATOS`, `DOCUMENTO`, `REPRESENTANTE`, `BENEFICIARIOS`, `CRIBADO`, `ENVIO_A_REVISION` o `DECISION`.
- `realizada_en`: cuándo.

### `paquete_socio`

**Qué es**: un paquete de productos: qué puede vender y usar un negocio y con qué topes.

**Para qué sirve**: habilitarle a cada negocio lo que contrató, con una sola decisión.

**Por qué debe existir**: aprobado el expediente, el negocio podía todo sin que nadie lo decidiera. El
contenido y el precio de cada paquete son una decisión comercial pendiente: solo se siembra `GENERAL`,
sin topes, que es lo que ya podía cada negocio.

- `codigo`: su identificador estable; único.
- `nombre`: cómo se muestra.
- `descripcion`: qué incluye, en una frase.
- `max_productos`: tope de productos sin contar los retirados; vacío = sin tope.
- `max_sucursales`: tope de sucursales; vacío = sin tope.
- `max_usuarios`: tope de usuarios activos; vacío = sin tope.
- `incluye_chat`: si puede conversar con clientes.
- `incluye_publicidad`: si puede anunciar.
- `incluye_importacion`: si puede cargar productos por archivo.
- `todas_las_categorias`: si puede vender en cualquiera; si no, solo en las de [[paquete_socio_categoria]].
- `estado`: `ACTIVO` o `RETIRADO`; el retirado no se habilita a nadie más y quien lo tiene lo conserva.
- `version`: sube con cada edición.
- `creado_por`: el operador que lo creó; vacío en el de la semilla.
- `creado_en`: cuándo.
- `actualizado_por`: el operador de la última edición.
- `actualizado_en`: cuándo.

### `paquete_socio_categoria`

**Qué es**: una categoría de la tienda incluida en un paquete.

**Para qué sirve**: limitar en qué rubros vende un negocio.

**Por qué debe existir**: usa el catálogo que ya existe ([[categoria_comercial]]) en vez de repetirlo.

- `paquete_socio_id`: el paquete.
- `categoria_id`: la categoría.
- `agregada_en`: cuándo se incluyó.
- `retirada_en`: cuándo se sacó; vacío mientras está incluida.

### `paquete_asignado_socio`

**Qué es**: el paquete que un negocio tiene, o tuvo, habilitado.

**Para qué sirve**: es lo que miran los topes de R-PUB-32 en cada alta.

**Por qué debe existir**: guardar el paquete en el negocio perdería qué tenía antes y quién lo cambió.

- `socio_comercial_id`: el negocio; tiene que estar aprobado (R-PUB-31).
- `paquete_socio_id`: el paquete.
- `asignado_por`: el operador; vacío si lo puso la migración.
- `motivo`: por qué se cambió.
- `clave_idempotencia`: repetir el pedido no lo asigna dos veces.
- `vigente_desde`: desde cuándo vale.
- `vigente_hasta`: hasta cuándo valió; vacío en el vigente (uno por negocio).

## Enlaces para compartir: `enlace_corto` y su historial

El motor de links (CU-185). Por qué vive en publicidad y no en un servicio nuevo está en
[[ADR-088 Motor de enlaces dentro de publicidad]].

### `enlace_corto`

**Qué es**: una dirección corta con su QR que lleva a un destino que se puede cambiar.

**Para qué sirve**: imprimir un QR una sola vez y corregir después a dónde lleva, pausarlo o ponerle
vencimiento, sin volver a imprimir.

**Por qué debe existir**: un QR con el destino adentro queda fijo el día que se imprime. Con el código en
el medio, un error o un sitio comprometido se corta en segundos.

- `codigo`: lo que va en la dirección. Al azar, para que nadie recorra los demás sumando uno; no cambia nunca porque está impreso.
- `nombre`: cómo lo reconoce quien lo administra. No es público.
- `destino_vigente`: a dónde lleva hoy. Vacío hasta que haya un destino aprobado.
- `estado`: `SIN_DESTINO` (espera aprobación), `ACTIVO` o `PAUSADO`.
- `vence_en`: desde cuándo deja de redirigir. Vacío es sin vencimiento.
- `sin_app`: a dónde va quien tiene un teléfono sin la app: `WEB` (el destino) o `TIENDA`.
- `version`: sube con cada cambio; evita que dos personas se pisen.
- `creado_por`: quién lo creó.
- `creado_en`: cuándo se creó.
- `actualizado_en`: cuándo cambió por última vez.

### `propuesta_destino_enlace`

**Qué es**: cada destino que alguien quiso ponerle a un enlace, con su decisión.

**Para qué sirve**: que un destino fuera de la lista permitida no se publique hasta que lo mire otra persona.

**Por qué debe existir**: sin este paso, quien administra enlaces podría mandar a cualquiera a un sitio
falso con la marca de la casa (redirección abierta).

- `enlace_corto_id`: el enlace que cambiaría.
- `destino`: la dirección completa propuesta, siempre https.
- `anfitrion`: el dominio del destino, tal como lo interpreta el navegador; es lo que mira quien aprueba.
- `via`: `LISTA_PERMITIDA` si el dominio ya estaba autorizado, `OTRA_PERSONA` si hubo que pedir aprobación.
- `estado`: `PENDIENTE`, `APROBADA`, `RECHAZADA` o `REEMPLAZADA` (se propuso otra antes de decidir).
- `motivo`: por qué se pidió el cambio.
- `propuesta_por`: quién lo pidió.
- `propuesta_en`: cuándo se pidió.
- `resuelta_por`: quién decidió; nunca la misma persona que lo pidió.
- `resuelta_en`: cuándo se decidió.
- `motivo_decision`: por qué se rechazó, o el comentario de quien aprobó.

### `historial_enlace`

**Qué es**: una fila por cada cambio de un enlace. No se edita ni se borra.

**Para qué sirve**: responder quién cambió qué y cuándo.

**Por qué debe existir**: si un QR impreso llevó a un lugar equivocado, hay que poder reconstruirlo sin
depender de la memoria de nadie.

- `enlace_corto_id`: el enlace que cambió.
- `accion`: qué se hizo (`CREADO`, `DATOS_EDITADOS`, `DESTINO_PROPUESTO`, `DESTINO_PUBLICADO`, `DESTINO_RECHAZADO`, `PAUSADO`, `REANUDADO`).
- `antes`: el valor anterior, si lo había.
- `despues`: el valor nuevo.
- `motivo`: lo que escribió quien hizo el cambio.
- `hecho_por`: quién lo hizo.
- `hecho_en`: cuándo.

## Páginas de enlaces y aperturas (CU-186 y CU-187)

### `pagina_enlaces`

**Qué es**: una página pública armada con bloques (título, texto y enlace).

**Para qué sirve**: juntar varios enlaces en una sola dirección que alguien que no programa puede armar.

**Por qué debe existir**: sin ella, cada cambio de la lista de enlaces exige un despliegue del sitio.

- `codigo`: lo que va en la dirección. Al azar, no cambia nunca.
- `nombre`: cómo lo reconoce quien la administra. No es público.
- `borrador`: los bloques que se están editando. El público no lo ve.
- `version`: sube con cada cambio; evita que dos personas se pisen.
- `version_publicada_id`: la versión que ve el público. Vacío hasta publicar.
- `creado_por`: quién la creó.
- `creado_en`: cuándo se creó.
- `actualizado_en`: cuándo cambió por última vez.

### `version_pagina_enlaces`

**Qué es**: una foto de la página en el momento en que se pidió publicarla.

**Para qué sirve**: saber qué vio el público y volver atrás.

**Por qué debe existir**: si lo publicado se editara encima, no habría a qué restaurar ni con qué demostrar qué decía.

- `pagina_enlaces_id`: la página.
- `numero`: el orden de la versión dentro de la página.
- `contenido`: los bloques publicados. No se edita.
- `estado`: `PENDIENTE`, `PUBLICADA`, `RECHAZADA` o `REEMPLAZADA`.
- `via`: `LISTA_PERMITIDA` si todos los destinos estaban autorizados, `OTRA_PERSONA` si hubo que pedir aprobación.
- `restaurada_de`: el número de la versión que se volvió a publicar; vacío en las nuevas.
- `propuesta_por`: quién pidió publicarla.
- `propuesta_en`: cuándo.
- `resuelta_por`: quién la aprobó o rechazó; nunca quien la pidió.
- `resuelta_en`: cuándo.
- `motivo_decision`: por qué se rechazó.

### `apertura_diaria`

**Qué es**: cuántas veces por día se abrió un enlace o una página. Solo un total.

**Para qué sirve**: saber si un cartel o una publicación se usa.

**Por qué debe existir**: guardar una fila por apertura obligaría a decidir qué se sabe de quien abrió; con un total no se guarda nada de nadie (ni IP, ni equipo).

- `recurso_tipo`: `ENLACE` o `PAGINA`.
- `recurso_id`: cuál.
- `dia`: el día en hora de Bolivia.
- `tipo`: `CLIC` en un enlace, `ESCANEO` de un QR o `VISTA` de una página.
- `robot`: si parecía un programa (vista previa de un chat, buscador) y no una persona.
- `total`: cuántas aperturas.

## Entrega y facturación

| Tabla | Qué es |
| --- | --- |
| `impresion_anuncio` | Un evento de exhibición. |
| `clic_anuncio` | Un evento de clic, derivado de una impresión. |
| `conversion_anuncio` | Un resultado atribuido (postulación a un grupo, registro, descarga). |
| `factura_publicidad` | La liquidación periódica de gasto de una cuenta publicitaria. |
| `linea_factura_publicidad` | Lo que esa factura cobra por cada campaña. |

**Por qué son de alto volumen y qué se hizo al respecto**: `impresion_anuncio`
y `clic_anuncio` pueden crecer mucho más rápido que cualquier otra tabla del
sistema. Se marcaron `APPEND_ONLY` desde ya. **No** se particionaron por fecha
todavía porque `conversion_anuncio` las referencia por FK, y este modelo solo
particiona tablas que nadie referencia (ver `scripts/modelo.py`,
`PARTICIONADAS`, y la nota de `bitacora_evento`/`notificacion` sobre el mismo
trade-off). Cuando el volumen lo justifique, la migración es mover esas FK a
clave compuesta antes de particionar — está declarado como riesgo en el plan
de implementación, no ignorado.

**Cómo se factura, sin inventar un tercer libro**:

```
factura_publicidad → cuenta_por_cobrar (M13) → cobro_cuenta_por_cobrar → asiento_contable (M3)
                   ↘ factura_electronica (M11, comprobante fiscal)
```

`factura_publicidad` es la liquidación de **origen** — cuánto gastó una
cuenta publicitaria en un período — y dispara dos caminos que ya existen:
`factura_electronica` (M11) para el comprobante fiscal ante el SIN, y
`cuenta_por_cobrar` (M13) para el seguimiento de cobro. No hay un tercer
sistema de facturación paralelo: publicidad reutiliza lo que la empresa ya
tiene para cobrarle a alguien que no es un participante del pasanaku.

**Por qué la factura tiene líneas**: el anunciante tiene que poder ver qué campaña le cuesta qué. Cada línea guarda el
`consumo` exacto (cuatro decimales) y el `monto` al centavo. El total se redondea una sola vez y se reparte entre las
campañas por piso; los centavos que sobran van de a uno a las de mayor consumo (a igual consumo, por identificador). La
suma de las líneas es siempre el `monto_total`.

## Qué decisiones de diseño se descartaron

- **No se creó una tabla de subasta en tiempo real.** El inventario de espacios
  es chico y controlado; presupuesto diario + puja máxima por conjunto alcanza.
- **No se le dio a `organizador` una cuenta publicitaria implícita.** Un
  organizador que quiere anunciar pasa por el mismo alta de `anunciante` que
  un socio comercial — no hay atajo que lo trate distinto ni lo exima de
  moderación de creativos.
- **No se fusionó con `campana_promocional` (M11).** Resuelven problemas
  distintos: M11 es un descuento de comisión al usuario; M14 es publicidad
  paga que un tercero le muestra a los usuarios. Fusionarlas mezclaría un
  costo (M14, alguien le paga a la plataforma) con un ingreso cedido (M11, la
  plataforma deja de cobrar algo).

## Ver también

- Skills: `boveda-modelo`, `debido-proceso` (moderación de creativos),
  `facturacion-sin`, `contabilidad-partida-doble`.
- [[07_organizador_automatizacion|Módulo 07]] — RN-18, por qué el organizador
  nunca es beneficiario de un ingreso.
- [[13_contabilidad_erp|Módulo 13]] — `cuenta_por_cobrar`, destino de
  `factura_publicidad`.
- [[11_tarifas_comisiones|Módulo 11]] — `factura_electronica`, comprobante
  fiscal reutilizado; `campana_promocional`, con quien no debe confundirse.

## Corrección de facturas (CU-114)

### `nota_credito_publicidad`

**Qué es**: la nota de crédito que anula por el total una factura de publicidad que todavía no se cobró.

**Para qué sirve**: corregir una liquidación equivocada sin editar ni borrar la factura.

**Por qué debe existir**: la factura es inmutable; la corrección es otro documento, pedido por una persona y aprobado por otra (R-PUB-53).

- `factura_publicidad_id`: la factura que corrige.
- `motivo`: por qué se corrige, escrito por quien la pide.
- `monto`: el total de la factura; no se corrige en parte.
- `estado`: `PENDIENTE`, `APROBADA` o `RECHAZADA`.
- `solicitada_por`: quién la pidió.
- `solicitada_en`: cuándo.
- `resuelta_por`: quién la aprobó o rechazó; nunca quien la pidió.
- `resuelta_en`: cuándo.

### `cobro_de_factura_publicidad`

**Qué es**: lo que publicidad sabe del cobro de cada factura, a partir de los avisos de erp.

**Para qué sirve**: no dejar corregir una factura que ya tiene un cobro.

**Por qué debe existir**: publicidad no lee la base de erp; guarda el dato mínimo que le llega por evento (regla 98.1).

- `factura_publicidad_id`: la factura; vacío si el cobro llegó antes que el aviso de su cuenta.
- `cobrado_en`: cuándo se supo del primer cobro; vacío si todavía no hubo.
- `acreditada_en`: cuándo confirmó `erp` que la cuenta dejó de cobrar la factura, por nota de crédito o por anulación; vacío si no lo confirmó (su consumo no se vuelve a facturar).
