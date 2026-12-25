# Propuesta — que las pruebas de caso de uso corran con el rol real por defecto

Estado: **propuesta, no aplicada**. Alcance: grupos, organizador, cumplimiento y transparencia. No impone nada a los
demás servicios ni toca `plataforma/**`.

## El problema, medido en esta rama

Las bases de prueba (`BaseDeCU20`, `BaseDeCU60`, `BaseDeCU68`, `BaseDeOrganizador`, `BaseDeTransparencia`,
`BaseDeCumplimiento`…) arman **una sola** `DataSource` con el usuario dueño de la base (`pasanaku`) y ejecutan el caso
de uso en `transaccion.execute(...)` sobre esa conexión. El dueño ignora RLS y tiene todos los GRANT. En esta rama, con
`SET LOCAL ROLE svc_<servicio>` salieron cuatro defectos que ninguna de esas pruebas podía ver:

| Defecto | Tipo | Visible como dueño |
|---|---|---|
| CU-75: el titular no ve su `snapshot_reputacion` | RLS (lectura filtrada en silencio) | no |
| CU-03: INSERT en `declaracion_pep` bajo PARTICIPANTE | RLS (42501) | no |
| CU-03: DELETE en `beneficiario_final` | GRANT faltante | no |
| CU-71: DELETE en `componente_score`/`puntaje_reputacion` | GRANT faltante | no |

## Propuesta (dentro de cada servicio, sin `plataforma/**`)

1. **El caso de uso corre con el rol del servicio; la fixtura y las aserciones, como dueño.** Las bases ya separan
   `dsl` (caso de uso, `TransactionAwareDataSourceProxy`) de `dslFixtura` (otra conexión). El cambio va en las
   transacciones del caso de uso:

   ```java
   // En la base de pruebas del servicio (p. ej. BaseDeCU60), una sola vez:
   protected static final String ROL_DEL_SERVICIO = "svc_grupos";

   /** Lo que la prueba ejercita: el caso de uso, con el rol con el que corre desplegado. */
   protected static <T> T comoServicio(Supplier<T> casoDeUso) {
       return transaccion.execute(e -> {
           dsl.execute("SET LOCAL ROLE " + ROL_DEL_SERVICIO);
           return casoDeUso.get();
       });
   }
   ```

   `SET LOCAL ROLE` muere con el `COMMIT`/`ROLLBACK`: no contamina la conexión ni otras pruebas. Es el patrón que ya
   usan `CU69RolRealTest`, `CU68AdmisionTest`, `CU08StepUpConRolRealTest` (identidad, #556; se llamó `ReglasDeGobiernoConRolRealTest` antes de renombrarse) y las clases nuevas de esta rama.

2. **Migración por módulo, no de golpe.** En cada base, reemplazar los `transaccion.execute(e -> casoDeUso...)` de los
   métodos auxiliares (`crear`, `postular`, `resolver`, `firmar`…) por `comoServicio(...)`. Las aserciones que hoy leen
   con `dsl` **fuera** de transacción siguen leyendo como dueño (no pasan por `comoServicio`), así que no cambian.
   Correr el `integrationTest` del módulo: cada rojo nuevo es un defecto real o una fixtura que escribía con el caso de
   uso; se clasifica (regla 80.4) antes de tocar nada.

3. **Guardia para que no vuelva a pasar.** Preferible a una regla ArchUnit sobre `transaccion.execute` (frágil con
   lambdas, REV-6 R6-06.2): que la base deje `transaccion` **privado** y exponga solo `comoServicio(...)` (caso de uso,
   rol real) y `fixtura(...)` (dueño de la base). Una prueba nueva no tiene cómo volver al superusuario.

4. **Control negativo obligatorio por módulo**, como `CU69CicloRolRealTest.sinContextoLaPoliticaOcultaLasFilas`:
   con el rol del servicio y SIN contexto, una tabla con RLS devuelve 0 filas. Si un día devuelve filas, el rol dejó de
   aplicar RLS (membresía de `rol_aplicacion` perdida) y el resto de la suite no prueba nada.
   Además afirma que `current_user` es el `svc_*` y que no es superusuario ni `BYPASSRLS` (`pg_roles`), como ya hace esa
   prueba (REV-6 R6-06.1).

5. **Por cada `comoSistema` del código, una prueba de exceso** (REV-6 R6-06.4): no solo «el titular puede», sino qué NO
   puede cambiar el actor con la elevación. Ejemplos en esta rama: `CUCumplimientoRolRealTest.autodeclaracionNoBaja…`
   (ATQ-8) y `CUTransparenciaRolRealTest.repositorioSoloDevuelveLaFotoDeLaSesion` (mutación M1).

6. **Faltante declarado** (REV-6 R6-06.3): la propuesta no cubre caminos con token `SERVICIO_*` ni consumidores de
   eventos, que son los que más fácil quedan sin contexto. Necesitan su propia base (consumidor con `deSistema` o con el
   actor del evento) y no se abordaron en EJEC-6.

## Alternativa descartada para estos módulos

Conectar la `DataSource` del caso de uso directamente como `svc_<servicio>` (usuario con LOGIN). Los roles `svc_*` se
crean `NOLOGIN` (`sql/00_base/02_esquemas.sql`), así que exigiría tocar el esquema o `plataforma/comun-pruebas`
(`BaseDePrueba`), ambos fuera del alcance. Si la plataforma lo adopta para todos los servicios, es la opción más
robusta (imposible olvidarse del `SET ROLE`); queda como decisión de quien es dueño de `plataforma/**`.

## Costo estimado y riesgo

- Bajo por módulo: un método en la base y reemplazos mecánicos en los auxiliares.
- Riesgo: pruebas que hoy pasan solo porque la fixtura y el caso de uso comparten transacción como dueño van a ponerse
  en rojo. Eso es exactamente lo que se quiere ver; se corrigen una por una con su clasificación.
