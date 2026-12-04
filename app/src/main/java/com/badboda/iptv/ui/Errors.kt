package com.badboda.iptv.ui

import android.content.Context
import com.badboda.iptv.R
import com.badboda.iptv.data.HttpStatusException
import com.badboda.iptv.data.LoginFailedException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Turns a network / server failure into a sentence the user can act on (instead of "HTTP 469"). */
fun describeError(context: Context, e: Throwable): String = when (e) {
    is LoginFailedException -> context.getString(R.string.login_failed)
    is HttpStatusException -> when (e.code) {
        401 -> context.getString(R.string.login_failed)
        403 -> context.getString(R.string.err_forbidden_fmt, e.code)
        404 -> context.getString(R.string.err_not_found)
        429, in 452..499 -> context.getString(R.string.err_blocked_fmt, e.code)
        in 500..599 -> context.getString(R.string.err_server_fmt, e.code)
        else -> context.getString(R.string.err_http_fmt, e.code)
    }
    is UnknownHostException -> context.getString(R.string.err_no_host)
    is SocketTimeoutException -> context.getString(R.string.err_timeout)
    is ConnectException -> context.getString(R.string.err_connect)
    is SSLException -> context.getString(R.string.err_ssl)
    else -> e.message ?: e.javaClass.simpleName
}
