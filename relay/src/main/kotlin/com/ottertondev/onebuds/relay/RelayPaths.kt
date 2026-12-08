package com.ottertondev.onebuds.relay

import kotlinx.serialization.json.Json

/**
 * Data Layer paths. Both nodes derive their paths from these constants, so a
 * rename cannot silently leave one side talking to nothing.
 */
object RelayPaths {

    /** Phone -> watch: published state. */
    const val SNAPSHOT_PATH = "/onebuds/snapshot"

    /** Watch -> phone: a command for the buds. */
    const val COMMAND_PATH = "/onebuds/command"

    /** Watch -> phone: a request for, or release of, the buds link. */
    const val LEASE_PATH = "/onebuds/lease"

    /** Phone -> watch: which side may hold the link right now. */
    const val OWNER_PATH = "/onebuds/owner"
}

/**
 * One JSON configuration shared by both sides.
 *
 * Unknown fields are ignored so an older node keeps working when a newer one
 * adds a field; unknown command types are a parse failure the caller must
 * handle rather than silently applying the wrong command.
 */
val RelayJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}
