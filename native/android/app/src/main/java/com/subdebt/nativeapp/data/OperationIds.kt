package com.subdebt.nativeapp.data

import java.util.UUID

object OperationIds {
    fun generate(): String = UUID.randomUUID().toString()
}
