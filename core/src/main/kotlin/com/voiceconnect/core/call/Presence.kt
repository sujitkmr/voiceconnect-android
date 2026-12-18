package com.voiceconnect.core.call

/** What the other person's status dot shows. */
enum class Availability(val label: String) {
    AVAILABLE("Available"),
    BUSY("In a call"),
    AWAY("Not taking calls"),
    OFFLINE("Offline"),
}

data class Person(
    val id: String,
    val name: String,
    val online: Boolean,
    val takingCalls: Boolean,
    val inCall: Boolean,
) {
    val availability: Availability
        get() = when {
            !online -> Availability.OFFLINE
            inCall -> Availability.BUSY
            !takingCalls -> Availability.AWAY
            else -> Availability.AVAILABLE
        }
    val canCall: Boolean get() = availability == Availability.AVAILABLE

    companion object {
        /** Presence state each phone publishes about itself. */
        fun fromState(id: String, state: Map<String, String>, fallbackName: String): Person = Person(
            id = id,
            name = state["name"]?.takeIf { it.isNotBlank() } ?: fallbackName,
            online = true,
            takingCalls = state["avail"] != "0",
            inCall = state["busy"] == "1",
        )

        fun state(name: String, takingCalls: Boolean, inCall: Boolean) =
            mapOf("name" to name, "avail" to if (takingCalls) "1" else "0", "busy" to if (inCall) "1" else "0")

        /** Default name, so nobody has to type anything: "Phone 4F2A". */
        fun defaultName(id: String) = "Phone " + id.takeLast(4).uppercase()

        /** Available first, then busy, away and offline; by name inside each group. */
        val order: Comparator<Person> = compareBy<Person> { it.availability.ordinal }.thenBy { it.name.lowercase() }
    }
}
