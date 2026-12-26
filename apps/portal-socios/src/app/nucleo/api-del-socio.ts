import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import type { Observable } from 'rxjs'
import type { EntradaDesafioDeStepUp, SalidaDesafioDeStepUp, SalidaEvidenciaDeStepUp } from 'clientes/angular/identidad'
import type { Importe, RetiroDeSocio } from 'clientes/angular/nucleo-financiero'
import type { EntradaEdicionDeProducto, EntradaInvitacionAlPortal, EntradaPerfilDelSocio, EntradaEdicionDeSucursal, EntradaProductoDelSocio, EntradaSucursal, ImportacionDeCatalogo, ListaDeFotos, PerfilDelPortal, ProductoDelSocio, ResenaPublica, RolDelSocio, Sucursal, UsuarioDelSocio, VentaDelSocio } from 'clientes/angular/publicidad'
import { GATEWAY } from './gateway'
import { conClave } from './interceptores'
import type { Plano } from './plano'
import { SocioActivo } from './socio-activo'

type P<T> = Plano<T>
export type AccionDeProducto = 'PUBLICAR' | 'PAUSAR' | 'REANUDAR' | 'RETIRAR'

/**
 * Todas las operaciones CON EFECTO del portal (publicidad 3.0.0, núcleo financiero 1.10.0 e identidad). Cada una recibe
 * la `Idempotency-Key` de su formulario (`ClaveDeOperacion`): un reintento del mismo envío no se duplica (regla 91.1.4).
 * Las lecturas no pasan por acá: cada vista las pide con `httpResource` sobre `crearUrlDelSocio`.
 */
export function crearApiDelSocio() {
  const http = inject(HttpClient)
  const gw = inject(GATEWAY)
  const socio = inject(SocioActivo)
  const s = (sufijo: string): string => `${gw}/socios/${encodeURIComponent(socio.elegidoId() ?? '')}${sufijo}`
  const b = (sufijo: string): string => `${gw}/billeteras-de-socio/${encodeURIComponent(socio.elegidoId() ?? '')}${sufijo}`
  const id = encodeURIComponent
  return {
    editarPerfil: (cambios: P<EntradaPerfilDelSocio>, clave: string): Observable<P<PerfilDelPortal>> => http.patch<P<PerfilDelPortal>>(s('/perfil'), cambios, conClave(clave)),

    crearProducto: (entrada: P<EntradaProductoDelSocio>, clave: string): Observable<P<ProductoDelSocio>> => http.post<P<ProductoDelSocio>>(s('/productos'), entrada, conClave(clave)),
    editarProducto: (pub: string, cambios: P<EntradaEdicionDeProducto>, clave: string): Observable<P<ProductoDelSocio>> => http.patch<P<ProductoDelSocio>>(s(`/productos/${id(pub)}`), cambios, conClave(clave)),
    cambiarEstado: (pub: string, accion: AccionDeProducto, clave: string): Observable<P<ProductoDelSocio>> => http.post<P<ProductoDelSocio>>(s(`/productos/${id(pub)}/estado`), { accion }, conClave(clave)),
    subirImagen: (pub: string, archivo: File, clave: string): Observable<P<ProductoDelSocio>> => {
      const datos = new FormData()
      datos.append('archivo', archivo)
      return http.post<P<ProductoDelSocio>>(s(`/productos/${id(pub)}/imagen`), datos, conClave(clave))
    },

    plantillaDeCatalogo: (formato: 'XLSX' | 'CSV'): Observable<Blob> => http.get(`${gw}/socios/plantilla-de-catalogo`, { params: { formato }, responseType: 'blob' }),
    agregarFoto: (pub: string, archivo: File, textoAlternativo: string, clave: string): Observable<P<ListaDeFotos>> => {
      const datos = new FormData()
      datos.append('archivo', archivo)
      if (textoAlternativo) datos.append('textoAlternativo', textoAlternativo)
      return http.post<P<ListaDeFotos>>(s(`/productos/${id(pub)}/fotos`), datos, conClave(clave))
    },
    ordenarFotos: (pub: string, fotos: string[], clave: string): Observable<P<ListaDeFotos>> => http.put<P<ListaDeFotos>>(s(`/productos/${id(pub)}/fotos/orden`), { fotos }, conClave(clave)),
    quitarFoto: (pub: string, foto: string): Observable<unknown> => http.delete(s(`/productos/${id(pub)}/fotos/${id(foto)}`)),
    /** Los bytes de una foto propia, también la que moderación todavía no aprobó: van con la sesión, no por una URL pública. */
    verFoto: (pub: string, foto: string): Observable<Blob> => http.get(s(`/productos/${id(pub)}/fotos/${id(foto)}/contenido`), { responseType: 'blob' }),

    confirmarEntrega: (compra: string, codigo: string, clave: string): Observable<P<VentaDelSocio>> => http.post<P<VentaDelSocio>>(s(`/ventas/${id(compra)}/entrega`), { codigo }, conClave(clave)),

    crearSucursal: (entrada: P<EntradaSucursal>, clave: string): Observable<P<Sucursal>> => http.post<P<Sucursal>>(s('/sucursales'), entrada, conClave(clave)),
    editarSucursal: (suc: string, entrada: P<EntradaEdicionDeSucursal>, clave: string): Observable<P<Sucursal>> => http.put<P<Sucursal>>(s(`/sucursales/${id(suc)}`), entrada, conClave(clave)),

    cargarImportacion: (planilla: File, imagenes: File | null, clave: string): Observable<P<ImportacionDeCatalogo>> => {
      const datos = new FormData()
      datos.append('planilla', planilla)
      if (imagenes) datos.append('imagenes', imagenes)
      return http.post<P<ImportacionDeCatalogo>>(s('/importaciones'), datos, conClave(clave))
    },
    confirmarImportacion: (imp: string, clave: string): Observable<P<ImportacionDeCatalogo>> => http.post<P<ImportacionDeCatalogo>>(s(`/importaciones/${id(imp)}/confirmacion`), {}, conClave(clave)),
    descartarImportacion: (imp: string, clave: string): Observable<P<ImportacionDeCatalogo>> => http.post<P<ImportacionDeCatalogo>>(s(`/importaciones/${id(imp)}/descarte`), {}, conClave(clave)),

    invitarUsuario: (entrada: P<EntradaInvitacionAlPortal>, clave: string): Observable<P<UsuarioDelSocio>> => http.post<P<UsuarioDelSocio>>(s('/usuarios'), entrada, conClave(clave)),
    cambiarRol: (rep: string, rol: P<RolDelSocio>, clave: string): Observable<P<UsuarioDelSocio>> => http.patch<P<UsuarioDelSocio>>(s(`/usuarios/${id(rep)}`), { rol }, conClave(clave)),
    revocarUsuario: (rep: string, clave: string): Observable<P<UsuarioDelSocio>> => http.post<P<UsuarioDelSocio>>(s(`/usuarios/${id(rep)}/revocacion`), {}, conClave(clave)),

    responderResena: (resena: string, texto: string, clave: string): Observable<P<ResenaPublica>> => http.post<P<ResenaPublica>>(s(`/resenas/${id(resena)}/respuesta`), { texto }, conClave(clave)),
    marcarLeida: (sug: string): Observable<unknown> => http.post(s(`/sugerencias/${id(sug)}/lectura`), {}),

    abrirDesafio: (entrada: P<EntradaDesafioDeStepUp>, clave: string): Observable<P<SalidaDesafioDeStepUp>> => http.post<P<SalidaDesafioDeStepUp>>(`${gw}/sesiones/desafios`, entrada, conClave(clave)),
    verificarDesafio: (desafio: string, codigo: string): Observable<P<SalidaEvidenciaDeStepUp>> => http.post<P<SalidaEvidenciaDeStepUp>>(`${gw}/sesiones/desafios/${id(desafio)}/verificacion`, { factor: { tipo: 'TOTP', valor: codigo } }),
    /** `esOtro` viaja solo si la persona, avisada de un retiro igual (AP-CU11-25), dijo que este es otro. */
    retirar: (monto: P<Importe>, evidenciaMfa: string, clave: string, esOtro = false): Observable<P<RetiroDeSocio>> => http.post<P<RetiroDeSocio>>(b('/retiros'), { monto, evidenciaMfa, ...(esOtro ? { esOtro } : {}) }, conClave(clave)),
  }
}

export type ApiDelSocio = ReturnType<typeof crearApiDelSocio>
