# Riesgos de fusionar a `main`

Comprobado el 2026-12-25 con `dev` = `d3d7f9ca5` y `main` = `38e5fe977`.

## 1. La landing se publica sí o sí

- **Los datos de ejemplo ya son públicos.** El sitio responde 200 y su `index.html` es idéntico al de `main`: 0 líneas de diferencia. Se publicó por última vez desde `main` el 2026-10-04.
- **No alcanza con dejar `landing/` igual.** El workflow filtra por carpeta, pero GitHub documenta: «If a push contains more than 1,000 commits, the workflow will always run». A `main` irían 6386 commits.
- **Qué cambiaría en el sitio:** un solo bloque, «Fondo de garantía» → «Fondo del grupo», con la promesa de devolver a cada uno lo aportado menos lo incobrable. El resto queda como está hoy.

Lo que sigue siendo falso o de ejemplo en lo publicado:

| Qué | Por qué importa |
|---|---|
| `hola@aportaya.bo`, en los botones y el pie | El dominio no existe (DNS responde NXDOMAIN): nadie recibe esos correos, y un tercero podría registrarlo y recibirlos |
| «te avisamos apenas abramos los primeros grupos» | No hay lista de espera confirmada |
| «comisión pequeña por juego, con el tarifario publicado» | No hay tarifario aprobado |
| 99 casos de uso, 305 tablas, 14 servicios | En `dev` hay 135, 384 y 17 |
| Marisol, Las Comadres, saldos y hashes | Son de ejemplo y la página no lo dice |

**En curso: PR #1010 a `dev`**, que hace esto. No publica ni despublica nada:
1. saque el correo y los botones que dependen de él, o ponga una casilla real que dé el usuario;
2. saque la promesa de aviso y la frase del tarifario;
3. rotule la pantalla y la cadena como «Ejemplo»;
4. actualice las cifras, o las quite;
5. deje el workflow solo con disparo manual (`workflow_dispatch`): así fusionar a `main` no publica nada y publicar pasa a ser una decisión aparte.

El punto 5 solo evita la publicación si viaja en el mismo push a `main`: GitHub usa el workflow del commit que llega.
Con el punto 5 solo, el sitio sigue mostrando lo de hoy. Para corregir lo ya publicado hacen falta los puntos 1 a 4 y publicar.

## 2. Los 40 commits que `main` tiene y `dev` no

Son 20 cambios de dependabot y sus 20 fusiones. No hay código de producto. Al unir hay 5 conflictos: `ci.yml`, `pubspec.lock`, `pubspec.yaml`, `libs.versions.toml` y `yarn.lock`.

**En seguridad no se pierde nada: `dev` está mejor.** Comparé contra OSV las versiones fijadas en los lockfiles de las dos ramas:

| | `main` | `dev` |
|---|---|---|
| Paquetes con avisos conocidos | 39 | 8 |
| Avisos que aparecen al pasar de `main` a `dev` | — | 0 |
| Avisos que desaparecen | — | 111, entre ellos Tomcat y WebFlux |

- **Backend: no baja ninguna versión fijada.** El catálogo de `main` dice Spring Boot 4.2.0, pero sus lockfiles siguen en 3.5.16: esa subida nunca llegó a compilar. `main` está en rojo en compilación, OSV y dependencias.
- **Web: bajan 143 paquetes** (por ejemplo Angular 22.2.4 → 22.2.1). Sin avisos nuevos.
- **App: bajan 17** (`flutter_secure_storage` 11.2.0 → 10.3.2, `go_router` 18 → 17). Sin avisos nuevos.
- **CI: las acciones de GitHub vuelven a versiones mayores anteriores**, por ejemplo `checkout` v7 → v4. OSV de los lockfiles no cubre las acciones: no lo comprobé.

**Lo que sigue abierto en las dos ramas** y llegaría a producción: 13 avisos, 7 de ellos críticos, en `kafka-clients` 3.9.2, Spring Boot 3.5.16 y Spring 6.2.19. Todos tienen excepción hasta el 2027-01-24 (punto 5). La salida de fondo es Spring Boot 4.

**Propuesta.** Resolver los 5 conflictos con la versión de `dev`, que es la probada, y dejar que dependabot reabra sus subidas contra el `main` nuevo. Es lo mismo que hizo #972.

## 3. Otros

- `main` no tiene protección de rama: no exige aprobaciones ni CI. El control es solo la disciplina de quien fusiona.
- Fusionar a `main` no despliega producción: ningún workflow lo hace. Corre además «Punta a punta — solo en main», que en `dev` no corre, así que puede aparecer ahí un rojo nuevo.
- #972 lleva `dev` en `a1839f59`: quedó viejo y se saltea `test`. Convendría cerrarlo cuando exista el PR definitivo; lo decide su dueña.

## 4. Bloquear los pagos del ERP en producción (condición 24)

No lo comprobé: el motivo sale de la lectura de E14. **Propuesta:** cortar las dos operaciones en el borde, igual que ya se cortan
las rutas solo de prueba en `despliegue/kong/rutas-solo-test.yml`:

- `POST /api/v1/erp/facturas-de-proveedor/{id}/pagos`
- `POST /api/v1/erp/cuentas-por-cobrar/{id}/cobros`

La entrada `/erp/facturas-de-proveedor/{facturaId}/pagos` y su par de cobros se agregan a esa lista y se regenera Kong con
`scripts/generar_gateway.py`. En producción responden 404; en TEST siguen andando para probar; el resto del ERP no cambia. La
guardia de arranque de Kong ya impide que producción salga con esas rutas abiertas.

Límites: es código, y lo tiene que hacer y revisar su dueña. Corta lo que entra por el gateway, que es la única entrada pública.
**No sirve quitar el permiso a los roles:** cualquiera con permiso de administrar roles lo devuelve.

## 5. Avisos de seguridad abiertos

Ver [AVISOS-DE-SEGURIDAD.md](./AVISOS-DE-SEGURIDAD.md). Los 13 tienen excepción hasta el 2027-01-24. Lo que nadie cubre es el
servidor de Kafka.

## 6. Los commits propios de `test`

`test` tiene 13 commits que `dev` no tiene, sin contar fusiones. No aportan contenido: comparado con la base común, la diferencia
es de 0 archivos. Son copias de evidencias y arreglos que ya están en `dev`.

Evidencia: `evidencia/osv-main-contra-dev.txt` y `evidencia/versiones-main-contra-dev.txt`.
