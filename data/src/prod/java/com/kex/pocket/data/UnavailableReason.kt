package com.kex.pocket.data

import com.kex.pocket.core.network.httpStatusOrNull
import java.io.IOException

/** La raison à montrer quand une lecture échoue ; [missing] dit ce qu'un 404 signifie pour cette vue. */
internal fun Throwable.unavailableReason(missing: String): String = when (val status = httpStatusOrNull()) {
    null -> if (this is IOException) "Serveur injoignable." else "Réponse du serveur illisible."
    401, 403 -> "Accès refusé : vérifiez la clé d'API dans les réglages."
    404 -> missing
    else -> "Le serveur a répondu par une erreur ($status)."
}
