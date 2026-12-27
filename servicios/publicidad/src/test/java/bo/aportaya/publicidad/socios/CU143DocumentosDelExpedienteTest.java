package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.MotivoDeApertura;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M2 · los documentos del expediente contra PostgreSQL real: tipo real (422 AP-CU143-03 sin dejar nada),
 * tamano (413), R-PUB-13 (uno VIGENTE por tipo, el nuevo reemplaza), idempotencia por clave, almacen caido (503 sin
 * fila) y la lectura auditada (regla 90.2.7). El almacen es el doble declarado {@link DoblesDeSocios.Almacen}.
 */
class CU143DocumentosDelExpedienteTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "Dado un archivo PDF renombrado como imagen o una imagen renombrada como PDF con contenido ejecutable · "
                    + "Cuando el operador lo sube al expediente · Entonces recibe 422 AP-CU143-03 y no queda ningún documento")
    void tipoReal() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        assertThatThrownBy(() -> documentos.subir(
                        socio,
                        "NIT",
                        ArchivoPorLeer.de(ejecutable()),
                        UUID.randomUUID().toString(),
                        sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, x -> assertThat(x.getMessage()).contains("PDF"));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.documento_socio_comercial WHERE socio_comercial_id = ?",
                        socio))
                .isZero();
        assertThat(almacen.objetos).isEmpty();
    }

    @Test
    @DisplayName("rechaza un segundo NIT VIGENTE (R-PUB-13): el nuevo reemplaza al anterior y OTRO admite varios")
    void unoVigentePorTipo() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        var primero = documentos.subir(
                socio, "NIT", ArchivoPorLeer.de(pdf()), UUID.randomUUID().toString(), sesionDe(operador));
        var segundo = documentos.subir(
                socio, "NIT", ArchivoPorLeer.de(png()), UUID.randomUUID().toString(), sesionDe(operador));
        documentos.subir(
                socio, "OTRO", ArchivoPorLeer.de(pdf()), UUID.randomUUID().toString(), sesionDe(operador));
        documentos.subir(
                socio, "OTRO", ArchivoPorLeer.de(png()), UUID.randomUUID().toString(), sesionDe(operador));
        assertThat(uno("SELECT estado FROM publicidad.documento_socio_comercial WHERE id = ?", primero.id()))
                .isEqualTo("REEMPLAZADO");
        assertThat(segundo.estado()).isEqualTo("VIGENTE");
        assertThat(segundo.tipoContenido()).isEqualTo("image/png");
        assertThat(segundo.huella()).hasSize(64);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.documento_socio_comercial
                        WHERE socio_comercial_id = ? AND tipo = 'OTRO' AND estado = 'VIGENTE'
                        """,
                        socio))
                .isEqualTo(2);
        // La base lo exige sola: un segundo NIT VIGENTE escrito por fuera del caso de uso choca con el indice parcial.
        assertThatThrownBy(() -> fixtura.execute(
                        """
                        INSERT INTO publicidad.documento_socio_comercial
                            (socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado,
                             subido_por, clave_idempotencia)
                        VALUES (?, 'NIT', ?, 'application/pdf', 10, repeat('a', 64), 'VIGENTE', ?, ?)
                        """,
                        socio,
                        "prueba/" + UUID.randomUUID(),
                        operador,
                        UUID.randomUUID().toString()))
                .hasMessageContaining("uq_documento_socio_comercial_vigente");
    }

    @Test
    @DisplayName("reintento: la misma clave devuelve el mismo documento y no sube otro objeto")
    void mismaClave() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        String clave = UUID.randomUUID().toString();
        var uno = documentos.subir(socio, "MATRICULA_SEPREC", ArchivoPorLeer.de(pdf()), clave, sesionDe(operador));
        var otro = documentos.subir(socio, "MATRICULA_SEPREC", ArchivoPorLeer.de(pdf()), clave, sesionDe(operador));
        assertThat(otro.id()).isEqualTo(uno.id());
        assertThat(almacen.objetos).hasSize(1);
        assertThatThrownBy(() -> documentos.subir(socio, "NIT", ArchivoPorLeer.de(pdf()), clave, sesionDe(operador)))
                .isInstanceOf(ErrorDeNegocio.class);
        System.out.println("IDEMPOTENCIA | subirDocumentoDeSocio x2 misma clave -> " + uno.id() + " / " + otro.id()
                + " objetos=" + almacen.objetos.size());
    }

    @Test
    @DisplayName(
            "rechaza subir al expediente de un socio que no existe (404) y reusar la clave de OTRO socio (422 AP-CU143-02): ajeno no escribe nada")
    void expedienteAjeno() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        UUID otroSocio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        assertThatThrownBy(() -> documentos.subir(
                        UUID.randomUUID(),
                        "NIT",
                        ArchivoPorLeer.de(pdf()),
                        UUID.randomUUID().toString(),
                        sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        String clave = UUID.randomUUID().toString();
        documentos.subir(socio, "NIT", ArchivoPorLeer.de(pdf()), clave, sesionDe(operador));
        assertThatThrownBy(
                        () -> documentos.subir(otroSocio, "NIT", ArchivoPorLeer.de(pdf()), clave, sesionDe(operador)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.documento_socio_comercial WHERE socio_comercial_id = ?",
                        otroSocio))
                .as("la clave del otro socio no le escribe nada al ajeno")
                .isZero();
    }

    @Test
    @DisplayName("rechaza más de 10 MB (413) y, con el almacén caído, 503 AP-CU143-08 sin dejar fila")
    void tamanoYAlmacenCaido() {
        UUID operador = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        byte[] grande = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(pdf(), 0, grande, 0, pdf().length);
        assertThatThrownBy(() -> documentos.subir(
                        socio,
                        "NIT",
                        ArchivoPorLeer.de(grande),
                        UUID.randomUUID().toString(),
                        sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(413));
        almacen.caido = true;
        assertThatThrownBy(() -> documentos.subir(
                        socio,
                        "NIT",
                        ArchivoPorLeer.de(pdf()),
                        UUID.randomUUID().toString(),
                        sesionDe(operador)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(503);
                    assertThat(x.codigo()).isEqualTo("AP-CU143-08");
                });
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.documento_socio_comercial WHERE socio_comercial_id = ?",
                        socio))
                .isZero();
    }

    @Test
    @DisplayName("rechaza leer un documento de otro socio (404); la lectura propia deja rastro sin el contenido")
    void lecturaAuditada() {
        UUID operador = usuario();
        UUID revisor = usuario();
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        UUID otroSocio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        var doc = documentos.subir(
                socio, "NIT", ArchivoPorLeer.de(pdf()), UUID.randomUUID().toString(), sesionDe(operador));
        var leido = documentos.descargar(socio, doc.id(), "10.0.0.7", sesionDe(revisor));
        assertThat(leido.datos()).isEqualTo(pdf());
        assertThat(leido.tipoContenido()).isEqualTo("application/pdf");
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
                        AND tipo_dato = 'DOCUMENTO_IDENTIDAD' AND operacion = 'LECTURA'
                        """,
                        revisor))
                .isEqualTo(1);
        assertThatThrownBy(() -> documentos.descargar(otroSocio, doc.id(), "10.0.0.7", sesionDe(revisor)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        almacen.objetos.clear();
        assertThatThrownBy(() -> documentos.descargar(socio, doc.id(), "10.0.0.7", sesionDe(revisor)))
                .as("el archivo no esta: no es una caida")
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName(
            "rechaza aprobar con la versión que se miró antes de que alguien reemplazara un documento (409 AP-CU143-13)")
    void reemplazarCambiaLaVersion() {
        UUID abre = usuario();
        UUID socio = expedienteCompleto(abre);
        int mirada = version(socio);
        documentos.subir(
                socio,
                "PODER_REPRESENTANTE",
                ArchivoPorLeer.de(pdf()),
                UUID.randomUUID().toString(),
                sesionDe(abre));
        assertThat(version(socio)).isEqualTo(mirada + 1);
        CU145PermisosDelUsuarioTest.rechaza(
                409, "AP-CU143-13", () -> cu143.resolver(socio, "APROBAR", null, mirada, sesionDe(usuario())));
        assertThat(uno("SELECT estado FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", socio))
                .isNotEqualTo("APROBADO");
    }

    @Test
    @DisplayName(
            "Dado un expediente con el poder del representante cargado · Cuando el operador que lo subió intenta bajarlo · Entonces recibe 403 AP-CU143-15, y Cumplimiento lo abre escribiendo el motivo, que queda en el registro de accesos")
    void losReservadosLosAbreCumplimiento() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        UUID otroSocio = expedienteCompleto(operador);
        for (String tipo : java.util.List.of("PODER_REPRESENTANTE", "OTRO")) {
            var doc = documentos.subir(
                    socio, tipo, porLeer(pdf()), UUID.randomUUID().toString(), sesionDe(operador));
            assertThat(doc.reservado()).isTrue();
            CU145PermisosDelUsuarioTest.rechaza(
                    403, "AP-CU143-15", () -> documentos.descargar(socio, doc.id(), "10.0.0.7", sesionDe(operador)));
            UUID oficial = usuario();
            assertThatThrownBy(() -> documentos.abrirReservado(
                            otroSocio,
                            doc.id(),
                            new MotivoDeApertura("  Comparar la cedula con la lista "),
                            "10.0.0.7",
                            sesionDe(oficial)))
                    .as("el documento de otro negocio")
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
            var abierto = documentos.abrirReservado(
                    socio,
                    doc.id(),
                    new MotivoDeApertura("  Comparar la cedula con la lista "),
                    "10.0.0.7",
                    sesionDe(oficial));
            assertThat(abierto.datos()).isEqualTo(pdf());
            assertThat(uno(
                            "SELECT justificacion FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                            oficial))
                    .contains(doc.id().toString())
                    .endsWith("Comparar la cedula con la lista");
        }
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", operador))
                .as("lo que no se abrio no figura como abierto")
                .isZero();
        assertThat(documentos
                        .subir(socio, "NIT", porLeer(pdf()), UUID.randomUUID().toString(), sesionDe(operador))
                        .reservado())
                .isFalse();
    }
}
