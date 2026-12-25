package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.SorteoVerificable;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.transparencia.aplicacion.CU61VerificarSorteo.PaqueteDeSorteo;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion.EntradaEvento;
import bo.aportaya.transparencia.aplicacion.CU75EmitirCertificado.EntradaCertificado;
import bo.aportaya.transparencia.infraestructura.SnapshotRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · caminos de transparencia con el ROL REAL del servicio ({@code svc_transparencia}, RLS forzada sobre
 * {@code evento_reputacion}, {@code puntaje_reputacion}, {@code snapshot_reputacion}, {@code certificado_reputacion} e
 * {@code insignia_otorgada}). El resto de las pruebas del servicio corre como el dueno de la base, que ignora las
 * politicas de fila y los GRANT. Datos sinteticos.
 */
class CUTransparenciaRolRealTest extends BaseDeTransparencia {

    private static final String SEMILLA = "b4f1c9d2e8b74650a3f1c9d2e8b74650a3f1c9d2e8b74650a3f1c9d2e8b74651";
    private static final List<String> ENTROPIAS = List.of("bloque-btc-870002", "aporte-participante-1");
    private static final List<Integer> CUPOS = List.of(1, 2, 3, 4);

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            return casoDeUso.get();
        });
    }

    /** El operador de soporte: su token trae rol BACKOFFICE (identidad, SesionesController.ROL_DE_OPERADOR). */
    private static ContextoSesion soporte() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("EJEC-6 · con svc_transparencia, la verificacion publica del sorteo coincide y deja su fila")
    void verificacionPublicaDelSorteoConElRolReal() {
        UUID sorteo = UUID.randomUUID();
        var paquete = new PaqueteDeSorteo(
                sorteo,
                SorteoVerificable.hashDelCompromiso(SEMILLA, ENTROPIAS),
                SEMILLA,
                ENTROPIAS,
                "FISHER_YATES_SHA256",
                CUPOS,
                SorteoVerificable.barajarDeterminista(SEMILLA, CUPOS));

        var salida = comoServicio(() -> sorteoCU.verificar(paquete, contextoDeSistema()));

        assertThat(salida.verifica()).isTrue();
        assertThat(salida.ordenCoincide()).isTrue();
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.verificacion_publica WHERE referencia_id = ? AND resultado = 'COINCIDE'",
                        sorteo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("EJEC-6 · con svc_transparencia, soporte registra los eventos de reputacion de una persona")
    void registrarEventosConElRolReal() {
        UUID usuario = fixtura.usuario();
        UUID grupo = fixtura.grupo();
        UUID participante = fixtura.participante(grupo, usuario);
        String[] tipos = {"APORTE_ANTICIPADO", "APORTE_PUNTUAL", "APORTE_PUNTUAL"};
        for (String tipo : tipos) {
            comoServicio(() -> eventoCU.registrar(
                    new EntradaEvento(
                            usuario,
                            grupo,
                            participante,
                            tipo,
                            "OBLIGACION_APORTE",
                            UUID.randomUUID(),
                            "Hecho sintetico",
                            true,
                            OffsetDateTime.now(ZoneOffset.UTC)),
                    ComoElServicio.operador(soporte())));
        }

        assertThat(contar("SELECT count(*)::int FROM transparencia.evento_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(3);
        // CU-71 (recalcular) NO se prueba aca: con svc_transparencia falla con «permission denied for table
        // componente_score», porque el rol no tiene DELETE y el caso de uso borra el puntaje vigente antes de escribir
        // el nuevo. El arreglo es un GRANT en sql/ (fuera del alcance de EJEC-6); reproduccion y propuesta en
        // docs/trabajo/2026-12-01-ejec6-rls-otros-servicios/evidencia/grant-delete-faltante.txt.
    }

    @Test
    @DisplayName("EJEC-6 · con svc_transparencia, la persona emite su certificado y un tercero lo verifica")
    void certificadoConElRolReal() {
        UUID usuario = fixtura.usuario();
        UUID snapshot = fixtura.snapshot(usuario, "780.00", "MUY_CONFIABLE");

        var emitido = comoServicio(() -> certificadoCU.emitir(
                new EntradaCertificado(usuario, snapshot, Set.of("puntaje", "antiguedad"), 90), contextoDe(usuario)));
        var verificado = comoServicio(() ->
                certificadoCU.verificarPublico(emitido.codigoVerificacion(), emitido.contenido(), contextoDeSistema()));

        assertThat(emitido.contenido()).containsOnlyKeys("puntaje", "antiguedad");
        assertThat(verificado.valido()).isTrue();
        assertThat(verificado.estado()).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName("EJEC-6 · con svc_transparencia, A emite sobre SU foto pero no sobre la de OTRA persona (AP-CU75-01)")
    void fotoAjenaConElRolReal() {
        UUID titular = fixtura.usuario();
        UUID atacante = fixtura.usuario();
        UUID fotoDelTitular = fixtura.snapshot(titular, "780.00", "MUY_CONFIABLE");
        UUID fotoDelAtacante = fixtura.snapshot(atacante, "410.00", "EN_CRECIMIENTO");

        // Lo que la lectura con rol de sistema SI habilita (sin el arreglo, esto ya falla: es lo que hace roja esta
        // prueba en dev): el atacante emite sobre su propia foto, con SUS valores.
        var propio = comoServicio(() -> certificadoCU.emitir(
                new EntradaCertificado(atacante, fotoDelAtacante, Set.of("puntaje"), 90), contextoDe(atacante)));
        assertThat(propio.contenido()).containsEntry("puntaje", "410.00");
        // Lo que NO: apuntar a la foto ajena es «no hay foto», aunque la lectura sea como sistema.
        assertThatThrownBy(() -> comoServicio(() -> certificadoCU.emitir(
                        new EntradaCertificado(atacante, fotoDelTitular, Set.of("puntaje"), 90), contextoDe(atacante))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU75-01"));
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.certificado_reputacion WHERE snapshot_id = ?",
                        fotoDelTitular))
                .isZero();
    }

    @Test
    @DisplayName(
            "REV-6 R6-02 · con svc_transparencia, el repositorio devuelve la foto de la SESION y nunca la de otra persona")
    void repositorioSoloDevuelveLaFotoDeLaSesion() {
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        UUID fotoDeA = fixtura.snapshot(a, "410.00", "EN_CRECIMIENTO");
        UUID fotoDeB = fixtura.snapshot(b, "780.00", "MUY_CONFIABLE");
        var repositorio = new SnapshotRepositorio();
        var datos = new Datos(dsl);
        ContextoSesion sesionDeA = contextoDe(a);

        var propia = comoServicio(
                () -> datos.conContexto(sesionDeA, d -> repositorio.disponiblesDelTitular(d, fotoDeA, sesionDeA)));
        var ajena = comoServicio(
                () -> datos.conContexto(sesionDeA, d -> repositorio.disponiblesDelTitular(d, fotoDeB, sesionDeA)));

        assertThat(propia).hasValueSatisfying(v -> assertThat(v).containsEntry("puntaje", "410.00"));
        // Mata la mutacion M1 de REV-6 (quitar `AND usuario_id = ?`): con ella, esto devolveria la foto de B.
        assertThat(ajena).isEmpty();
    }
}
