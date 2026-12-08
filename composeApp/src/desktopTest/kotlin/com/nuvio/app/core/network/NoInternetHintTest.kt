package com.nuvio.app.core.network

import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.network_please_check_connection
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-104: desktop does not tell users to check Wi-Fi or mobile data. */
class NoInternetHintTest {
    @Test
    fun desktopUsesTheNeutralHint() {
        assertEquals(Res.string.network_please_check_connection, noInternetHint)
    }
}
