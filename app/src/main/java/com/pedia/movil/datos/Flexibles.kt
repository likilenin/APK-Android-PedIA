package com.pedia.movil.datos

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Los campos de sí/no de PedIA llegan unas veces como 1/0 y otras como true/false (según la ruta y la versión de PedIA).
 * Estos lectores aceptan las dos formas (y también "1", "true"...), para que un cambio así no deje la app sin datos.
 */
private fun JsonPrimitive.comoEntero(): Int? =
    intOrNull ?: booleanOrNull?.let { if (it) 1 else 0 } ?: doubleOrNull?.toInt()
        ?: when (content.trim().lowercase()) { "true", "si", "sí" -> 1; "false", "no" -> 0; else -> null }

/** Entero 0/1 que también acepta true/false. */
object IntFlexible : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("IntFlexible", PrimitiveKind.INT)
    override fun deserialize(decoder: Decoder): Int {
        val json = decoder as? JsonDecoder ?: return decoder.decodeInt()
        return (json.decodeJsonElement() as? JsonPrimitive)?.comoEntero() ?: 0
    }
    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
}

/** Sí/no que también acepta 1/0. */
object BoolFlexible : KSerializer<Boolean> {
    override val descriptor = PrimitiveSerialDescriptor("BoolFlexible", PrimitiveKind.BOOLEAN)
    override fun deserialize(decoder: Decoder): Boolean {
        val json = decoder as? JsonDecoder ?: return decoder.decodeBoolean()
        return ((json.decodeJsonElement() as? JsonPrimitive)?.comoEntero() ?: 0) != 0
    }
    override fun serialize(encoder: Encoder, value: Boolean) = encoder.encodeBoolean(value)
}
