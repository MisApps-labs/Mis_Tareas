// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.net.URLDecoder

/**
 * Servidor WebDAV en memoria para probar la sincronización sin red: carpetas, ficheros con
 * ETag y las precondiciones If-Match / If-None-Match (412) como un Nextcloud.
 */
class FakeWebDav {

    private data class File(val content: String, val etag: String)

    private val folders = mutableSetOf<String>()
    private val files = linkedMapOf<String, File>()
    private var nextEtag = 1
    val requests = mutableListOf<String>()

    val client: OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain -> handle(chain.request()) }).build()

    fun mkdir(path: String) {
        folders += path.trimEnd('/') + "/"
    }

    /** Escribe un fichero "desde otro dispositivo" (cambia su ETag). */
    fun write(path: String, content: String) {
        files[path] = File(content, "\"e${nextEtag++}\"")
    }

    fun read(path: String): String? = files[path]?.content
    fun exists(path: String) = path in files

    @Synchronized
    private fun handle(request: Request): Response {
        val path = URLDecoder.decode(request.url.encodedPath, "UTF-8")
        requests += "${request.method} $path"
        return when (request.method) {
            "PROPFIND" -> propfind(request, path)
            "MKCOL" -> {
                mkdir(path)
                respond(request, 201)
            }
            "GET" -> files[path]?.let { respond(request, 200, it.content, etag = it.etag) } ?: respond(request, 404)
            "PUT" -> {
                val current = files[path]
                val ifMatch = request.header("If-Match")
                val ifNoneMatch = request.header("If-None-Match")
                when {
                    ifMatch != null && ifMatch != current?.etag -> respond(request, 412)
                    ifNoneMatch == "*" && current != null -> respond(request, 412)
                    else -> {
                        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
                        write(path, body)
                        respond(request, if (current == null) 201 else 204, etag = files[path]!!.etag)
                    }
                }
            }
            "DELETE" -> {
                val current = files[path] ?: return respond(request, 404)
                val ifMatch = request.header("If-Match")
                if (ifMatch != null && ifMatch != current.etag) respond(request, 412)
                else {
                    files.remove(path)
                    respond(request, 204)
                }
            }
            else -> respond(request, 405)
        }
    }

    private fun propfind(request: Request, path: String): Response {
        val folder = path.trimEnd('/') + "/"
        val entries = mutableListOf<String>()
        when {
            folder in folders -> {
                entries += entry(folder, collection = true, etag = null)
                if (request.header("Depth") == "1") {
                    files.filterKeys { it.startsWith(folder) && !it.removePrefix(folder).contains('/') }
                        .forEach { (p, f) -> entries += entry(p, collection = false, etag = f.etag) }
                }
            }
            path in files -> entries += entry(path, collection = false, etag = files[path]!!.etag)
            else -> return respond(request, 404)
        }
        val xml = """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">${entries.joinToString("")}</d:multistatus>"""
        return respond(request, 207, xml, type = "application/xml; charset=utf-8")
    }

    private fun entry(href: String, collection: Boolean, etag: String?): String {
        val type = if (collection) "<d:resourcetype><d:collection/></d:resourcetype>" else "<d:resourcetype/>"
        val tag = etag?.let { "<d:getetag>$it</d:getetag>" } ?: ""
        return "<d:response><d:href>$href</d:href><d:propstat><d:prop>$type$tag</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
    }

    private fun respond(request: Request, code: Int, body: String = "", etag: String? = null, type: String = "text/markdown; charset=utf-8"): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .apply { if (etag != null) header("ETag", etag) }
            .body(body.toResponseBody(type.toMediaType()))
            .build()
}
