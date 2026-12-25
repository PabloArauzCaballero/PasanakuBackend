import { describe, expect, it } from 'vitest'
import { boton, configurar, elegir, esperar, montar, texto } from '../publicidad.apoyo'
import { abrirFicha, denuncia, LISTA, lote, mensaje, pagina } from './chat.apoyo'
import { PantallaDeDenunciasDelChat } from './pantalla-de-denuncias-del-chat'

/**
 * H3.S5.M2 · CU-158 · Lista y ficha contra el cliente generado de `conversaciones`. El backend se simula con
 * `HttpTestingController` con la forma EXACTA de `conversaciones.yaml`: es un doble declarado, no el servicio real.
 */
describe('PantallaDeDenunciasDelChat · CU-158', () => {
  it('correcto · pide las abiertas al servidor y las lista con motivo y vista previa del mensaje', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1), denuncia(2, { denuncia: denuncia(2).denuncia })]))
    await esperar(f)
    expect(texto(f)).toContain('Spam')
    expect(texto(f)).toContain('Comprá ya, oferta sintética única')
    expect(boton(f.nativeElement, /Revisar la denuncia por spam/i)).toBeDefined()
  })

  it('correcto · la ficha muestra el mensaje denunciado entre su contexto, en orden, sin identificadores de personas', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1)]))
    await esperar(f)
    await abrirFicha(f)
    const ficha = document.querySelector('ap-ficha-de-denuncia')!.textContent ?? ''
    expect(ficha).toContain('Mensaje denunciado')
    expect(ficha).toContain('Me escribe todo el tiempo con la misma oferta')
    const orden = [...document.querySelectorAll('ap-ficha-de-denuncia ol li > p.texto')].map((e) => e.textContent?.trim())
    expect(orden).toEqual(['Hola, ¿tienen disponible?', 'Comprá ya, oferta sintética única', 'Respondeme por favor'])
    expect(ficha).not.toMatch(/0000-4000-8000/)
  })

  it('límite · sin CONVERSACIONES_MODERAR la ficha se ve pero no ofrece decidir', async () => {
    const http = configurar([])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1)]))
    await esperar(f)
    await abrirFicha(f)
    expect(document.querySelector('ap-ficha-de-denuncia')!.textContent).toContain('Mensaje denunciado')
    expect(boton(document.querySelector('ap-ficha-de-denuncia')!, /^Procedente|^Improcedente/)).toBeUndefined()
  })

  it('aceptado · el estado consulta al servidor y lo ya decidido se ve solo para consulta', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1)]))
    await esperar(f)
    await elegir(f, 'Estado de la denuncia', 'PROCEDENTE')
    lote(http, 'PROCEDENTE').flush(pagina([denuncia(2, { estado: 'PROCEDENTE', mensaje: mensaje(2, '', { estado: 'RETIRADO' }) as never })]))
    await esperar(f)
    expect(texto(f)).toContain('Mensaje retirado por moderación')
    expect(texto(f)).not.toContain('Comprá ya')
    await abrirFicha(f)
    expect(document.querySelector('ap-ficha-de-denuncia')!.textContent).toContain('ya está resuelta')
    expect(boton(document.querySelector('ap-ficha-de-denuncia')!, /^Procedente|^Improcedente/)).toBeUndefined()
  })

  it('límite · hay más: «Cargar más» pide el cursor y agrega; si el lote falla, lo cargado se queda', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1)], 'cur-1'))
    await esperar(f)
    boton(f.nativeElement, 'Cargar más denuncias')!.click()
    await esperar(f)
    lote(http, 'ABIERTA', 'cur-1').flush({ mensaje: 'x' }, { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Este servicio no está disponible en este momento.')
    expect(texto(f)).toContain('Comprá ya')
    boton(f.nativeElement, 'Cargar más denuncias')!.click()
    await esperar(f)
    lote(http, 'ABIERTA', 'cur-1').flush(pagina([denuncia(2)]))
    await esperar(f)
    expect(f.nativeElement.querySelectorAll('tbody tr').length).toBe(2)
    expect(boton(f.nativeElement, 'Cargar más denuncias')).toBeUndefined()
  })

  it('vacío · dice por qué está vacío y qué hacer', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([]))
    await esperar(f)
    expect(texto(f)).toContain('No hay denuncias abiertas.')
    expect(texto(f)).toContain('Cuando alguien denuncie un mensaje del chat, aparece acá para que lo revises.')
  })

  it('vacío · al mirar lo ya decidido sin resultados, el listado lo dice y ofrece quitar el filtro (no habla de «abiertas»)', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush(pagina([denuncia(1)]))
    await esperar(f)
    await elegir(f, 'Estado de la denuncia', 'IMPROCEDENTE')
    lote(http, 'IMPROCEDENTE').flush(pagina([]))
    await esperar(f)
    expect(texto(f)).toContain('Ningún registro coincide con la búsqueda o los filtros.')
    expect(boton(f.nativeElement, 'Quitar filtros')).toBeDefined()
    expect(texto(f)).not.toContain('No hay denuncias abiertas.')
  })

  it('error · 500 en la lista: alerta traducida sin el cuerpo crudo y «Volver a intentar» repite el pedido', async () => {
    const http = configurar(['CONVERSACIONES_MODERAR'])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush({ mensaje: 'NullPointerException en CU158', trazaId: 'tz-9' }, { status: 500, statusText: 'x' })
    await esperar(f)
    const alerta = f.nativeElement.querySelector('[role="alert"]')?.textContent ?? ''
    expect(alerta).toContain('Algo salió mal de nuestro lado.')
    expect(alerta).not.toContain('NullPointerException')
    boton(f.nativeElement, /Volver a intentar|Reintentar/)!.click()
    await esperar(f)
    expect(http.match((r) => r.url === LISTA)).toHaveLength(1)
  })

  it('error · 403 en la lista: «No tenés acceso a esto.»', async () => {
    const http = configurar([])
    const f = await montar(PantallaDeDenunciasDelChat)
    lote(http, 'ABIERTA').flush({ mensaje: 'interno' }, { status: 403, statusText: 'x' })
    await esperar(f)
    expect(f.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('No tenés acceso a esto.')
  })
})
