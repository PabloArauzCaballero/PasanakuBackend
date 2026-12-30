package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.EjecutarBorradoDeIdentidad;
import bo.aportaya.identidad.dominio.BorradoDeDatos;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Constancia;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Estado;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Modo;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Orden;
import bo.aportaya.identidad.dominio.BorradoDeDatos.Respuesta;
import bo.aportaya.identidad.dominio.puertos.BorradoDeArchivos;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.dominio.puertos.ImpedimentosDeBorrado;
import bo.aportaya.identidad.infraestructura.BorradoDeDatosRepositorio;
import bo.aportaya.identidad.infraestructura.SinColaboradoresDeBorrado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La parte de identidad del borrado (CU-07), con el rol real del servicio. <b>Dobles declarados</b> (regla 65): los demas
 * servicios y el borrado de archivos no existen todavia.
 */
class BorradoDeDatosRepositorioTest extends BaseDeGobiernoCU08 {

    private static final List<String> BORRADOS = new ArrayList<>();

    private static final ImpedimentosDeBorrado TODOS_PUEDEN = persona -> contestan(Respuesta.PUEDE);

    private static final HasheadorDeCredencial HASHEADOR = new HasheadorDeCredencial() {
        @Override
        public String hashear(char[] clave) {
            return "resumen-que-nadie-conoce";
        }

        @Override
        public boolean coincide(char[] clave, String hash) {
            return false;
        }

        @Override
        public Parametros parametros() {
            return new Parametros("ARGON2ID", "{}");
        }
    };

    private static Map<String, Respuesta> contestan(Respuesta respuesta) {
        return BorradoDeDatos.SERVICIOS_QUE_CONTESTAN.stream().collect(Collectors.toMap(s -> s, s -> respuesta));
    }

    private static EjecutarBorradoDeIdentidad caso(
            boolean habilitado, ImpedimentosDeBorrado otros, BorradoDeArchivos archivos) {
        return new EjecutarBorradoDeIdentidad(
                new Datos(dsl),
                new BorradoDeDatosRepositorio(),
                otros,
                archivos,
                HASHEADOR,
                new Outbox("identidad"),
                Reloj.delSistema(),
                habilitado);
    }

    private static EjecutarBorradoDeIdentidad encendido() {
        return caso(true, TODOS_PUEDEN, BORRADOS::add);
    }

    private static Orden orden(UUID persona, Modo modo) {
        return new Orden(UUID.randomUUID(), persona, operador(), operador(), modo);
    }

    private static Constancia ejecutar(EjecutarBorradoDeIdentidad caso, Orden orden) {
        return caso.ejecutar(orden, new Traza(UUID.randomUUID().toString()));
    }

    /** Una persona con clave, segundo factor, foto y aviso al telefono. */
    private static UUID conDatos() {
        UUID persona = fixtura.usuario(TelefonosDePrueba.unico());
        semilla.execute("UPDATE identidad.usuario SET url_avatar = 's3://perfil/x/foto' WHERE id = ?", persona);
        semilla.execute(
                """
                INSERT INTO identidad.credencial_acceso
                  (usuario_id, hash_contrasena, algoritmo, parametros_kdf, cambiada_en)
                VALUES (?, 'resumen-de-la-persona', 'ARGON2ID', '{}'::jsonb, now())
                """,
                persona);
        semilla.execute(
                """
                INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo)
                VALUES (?, 'TOTP', 'secreto-de-la-persona', 1, TRUE)
                """,
                persona);
        semilla.execute(
                """
                INSERT INTO identidad.dispositivo
                  (usuario_id, huella, plataforma, modelo, version_app, token_push, ultimo_uso_en)
                VALUES (?, ?, 'ANDROID', 'm', '1', 'aviso', now())
                """,
                persona,
                UUID.randomUUID().toString());
        return persona;
    }

    private static String clave(UUID persona) {
        return (String)
                columna("SELECT hash_contrasena FROM identidad.credencial_acceso WHERE usuario_id = ?", persona);
    }

    private static int constancias(UUID proceso) {
        return eventos("identidad.borrado_ejecutado", proceso);
    }

    @Test
    @DisplayName("Dado el interruptor apagado · Cuando llega la orden · Entonces no cambia nada ni queda constancia")
    void apagado() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = conDatos();
            Orden orden = orden(persona, Modo.REAL);

            assertThat(ejecutar(caso(false, TODOS_PUEDEN, BORRADOS::add), orden).estado())
                    .isEqualTo(Estado.APAGADO);
            assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
            assertThat(constancias(orden.procesoId())).isZero();
        });
    }

    @Test
    @DisplayName("Dado menos de dos personas · Cuando llega la orden · Entonces se bloquea")
    void dosPersonas() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = conDatos();
            UUID uno = operador();
            for (Orden mala : List.of(
                    new Orden(UUID.randomUUID(), persona, uno, uno, Modo.REAL),
                    new Orden(UUID.randomUUID(), persona, persona, uno, Modo.REAL),
                    new Orden(UUID.randomUUID(), persona, uno, null, Modo.REAL))) {
                assertThat(ejecutar(encendido(), mala).motivos()).containsExactly("faltan_dos_personas");
            }
            assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
        });
    }

    @Test
    @DisplayName(
            "Dado un servicio que dice que no, uno que falta o una falla · Cuando llega la orden · Entonces nadie borra")
    void losDemasFrenan() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = conDatos();
            var falta = new HashMap<>(contestan(Respuesta.PUEDE));
            falta.remove("garantia");
            var todaviaNo = new HashMap<>(contestan(Respuesta.PUEDE));
            todaviaNo.put("nucleo-financiero", Respuesta.TODAVIA_NO);
            var casos = Map.<ImpedimentosDeBorrado, String>of(
                    p -> falta,
                    "garantia",
                    p -> todaviaNo,
                    "nucleo-financiero",
                    p -> {
                        throw new IllegalStateException("caido");
                    },
                    "sin_respuesta_de_los_servicios");

            casos.forEach((otros, motivo) -> {
                Constancia c = ejecutar(caso(true, otros, BORRADOS::add), orden(persona, Modo.REAL));
                assertThat(c.estado()).isEqualTo(Estado.BLOQUEADO);
                assertThat(c.motivos()).containsExactly(motivo);
            });
            var sinNadie = new SinColaboradoresDeBorrado();
            assertThat(ejecutar(caso(true, sinNadie, sinNadie), orden(persona, Modo.REAL))
                            .motivos())
                    .hasSize(BorradoDeDatos.SERVICIOS_QUE_CONTESTAN.size());
            assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
        });
    }

    @Test
    @DisplayName("Dado una cuenta bloqueada o con cargo · Cuando llega la orden · Entonces se bloquea por lo propio")
    void loPropioFrena() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = conDatos();
            fixtura.asignarRol(persona, rol(), operador());
            assertThat(ejecutar(encendido(), orden(persona, Modo.REAL)).motivos())
                    .containsExactly("identidad:cargo_del_personal");
            assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
        });
    }

    @Test
    @DisplayName("Dado la simulación y después la orden real, repetidas · Entonces cuenta, borra una vez y consta")
    void cuentaBorraYNoRepite() {
        enTransaccionQueSeDeshace(() -> {
            BORRADOS.clear();
            UUID persona = conDatos();
            Orden simulacion = orden(persona, Modo.SIMULACION);

            Constancia contado = ejecutar(encendido(), simulacion);

            assertThat(contado.estado()).isEqualTo(Estado.SIMULADO);
            assertThat(contado.conteos())
                    .containsEntry("claves_de_acceso", 1)
                    .containsEntry("segundos_factores", 1)
                    .containsEntry("foto_de_perfil", 1)
                    .containsEntry("aviso_al_telefono", 1);
            assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
            assertThat(BORRADOS).isEmpty();

            Orden real = orden(persona, Modo.REAL);
            assertThat(ejecutar(encendido(), real).estado()).isEqualTo(Estado.HECHO);
            assertThat(ejecutar(encendido(), real).estado()).isEqualTo(Estado.HECHO);

            assertThat(clave(persona)).isEqualTo("resumen-que-nadie-conoce");
            assertThat(columna("SELECT secreto_cifrado FROM identidad.factor_mfa WHERE usuario_id = ?", persona))
                    .isEqualTo("");
            assertThat(columna("SELECT url_avatar FROM identidad.usuario WHERE id = ?", persona))
                    .isNull();
            assertThat(columna("SELECT nombres FROM identidad.usuario WHERE id = ?", persona))
                    .isNotNull();
            assertThat(BORRADOS).containsExactly("s3://perfil/x/foto");
            assertThat(constancias(real.procesoId())).isEqualTo(1);
            String carga = (String) columna(
                    "SELECT payload::text FROM identidad.evento_dominio WHERE agregado_id = ?", real.procesoId());
            assertThat(carga).doesNotContain(persona.toString(), "resumen", "s3://", "conteos");
        });
    }

    @Test
    @DisplayName("Dado el archivo que no se puede borrar · Cuando se corta · Entonces nada cambia y al repetir termina")
    void seCortaYSeReanuda() {
        UUID persona = conDatos();
        Orden orden = orden(persona, Modo.REAL);
        var sinArchivos = caso(true, TODOS_PUEDEN, new SinColaboradoresDeBorrado());

        assertThatThrownBy(() -> transaccion.execute(estado -> ejecutar(sinArchivos, orden)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(clave(persona)).isEqualTo("resumen-de-la-persona");
        assertThat(constancias(orden.procesoId())).isZero();

        transaccion.execute(estado -> ejecutar(encendido(), orden));
        assertThat(clave(persona)).isEqualTo("resumen-que-nadie-conoce");
        assertThat(constancias(orden.procesoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado cada tabla de identidad y kyc · Cuando se mira el inventario · Entonces todas tienen destino")
    void todaTablaTieneDestino() throws IOException {
        String inventario = Files.readString(Path.of("../../docs/operacion/borrado-de-datos-identidad-y-kyc.md"));
        var tablas = semilla.fetch(
                        """
                        SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                         WHERE n.nspname IN ('identidad', 'kyc') AND c.relkind IN ('r', 'p') AND NOT c.relispartition
                        """)
                .getValues(0, String.class);
        assertThat(tablas).isNotEmpty().allSatisfy(t -> assertThat(inventario).contains("| `" + t + "` |"));
    }

    @Test
    @DisplayName("Dado una persona ya borrada · Cuando llega otra orden · Entonces no queda nada que borrar")
    void repetirConOtraOrden() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = conDatos();
            semilla.execute(
                    """
                    INSERT INTO identidad.historial_credencial (usuario_id, hash_contrasena, reemplazada_en)
                    VALUES (?, 'resumen-anterior', now())
                    """,
                    persona);
            assertThat(ejecutar(encendido(), orden(persona, Modo.REAL)).estado())
                    .isEqualTo(Estado.HECHO);

            Constancia otra = ejecutar(encendido(), orden(persona, Modo.REAL));

            assertThat(otra.estado()).isEqualTo(Estado.SIN_DATOS);
            assertThat(otra.conteos()).containsEntry("claves_de_acceso", 0);
            assertThat(ejecutar(encendido(), orden(persona, Modo.SIMULACION)).conteos())
                    .containsEntry("claves_de_acceso", 0);
        });
    }
}
