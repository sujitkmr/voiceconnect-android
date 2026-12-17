package com.voiceconnect.app.data.demo

import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.Profile

/** Fictional demo profiles. No real people or photos are used. */
internal object DemoData {
    private data class Seed(val name: String, val age: Int, val city: String, val state: String, val langs: List<String>, val rate: Int, val online: Boolean, val listener: Boolean = true)

    private val seeds = listOf(
        Seed("Priya", 27, "Bengaluru", "Karnataka", listOf("en", "kn"), 3, true),
        Seed("Arjun", 29, "Pune", "Maharashtra", listOf("mr", "hi"), 2, true, listener = false),
        Seed("Anjali", 25, "Mumbai", "Maharashtra", listOf("hi", "en"), 3, true),
        Seed("Sneha", 29, "Delhi", "Delhi", listOf("hi"), 4, true),
        Seed("Rahul", 31, "Jaipur", "Rajasthan", listOf("hi", "en"), 2, false, listener = false),
        Seed("Riya", 24, "Pune", "Maharashtra", listOf("mr", "en"), 3, true),
        Seed("Neha", 26, "Kolkata", "West Bengal", listOf("bn", "hi"), 2, true),
        Seed("Karthik", 28, "Chennai", "Tamil Nadu", listOf("ta", "en"), 2, true),
        Seed("Tanya", 28, "Hyderabad", "Telangana", listOf("te", "en"), 3, false),
        Seed("Meera", 33, "Kochi", "Kerala", listOf("ml", "en"), 2, true),
        Seed("Vikram", 35, "Ahmedabad", "Gujarat", listOf("gu", "hi"), 1, true),
        Seed("Ananya", 23, "Bhubaneswar", "Odisha", listOf("en", "hi"), 2, false),
        Seed("Imran", 30, "Lucknow", "Uttar Pradesh", listOf("hi"), 2, true, listener = false),
        Seed("Divya", 27, "Mysuru", "Karnataka", listOf("kn", "en"), 3, true),
        Seed("Harpreet", 32, "Amritsar", "Punjab", listOf("pa", "hi"), 2, false),
        Seed("Lakshmi", 34, "Coimbatore", "Tamil Nadu", listOf("ta"), 1, true),
        Seed("Rohan", 26, "Goa", "Goa", listOf("en", "hi"), 2, true),
        Seed("Pooja", 27, "Patna", "Bihar", listOf("hi"), 2, true),
        Seed("Sameer", 29, "Indore", "Madhya Pradesh", listOf("hi", "en"), 2, false),
        Seed("Kavya", 25, "Visakhapatnam", "Andhra Pradesh", listOf("te"), 3, true),
        Seed("Aditya", 30, "Nagpur", "Maharashtra", listOf("mr", "hi"), 1, true),
        Seed("Fatima", 28, "Hyderabad", "Telangana", listOf("hi", "en"), 2, true),
        Seed("Sourav", 31, "Siliguri", "West Bengal", listOf("bn"), 2, false),
        Seed("Nisha", 26, "Surat", "Gujarat", listOf("gu", "hi"), 2, true),
        Seed("Joseph", 36, "Thiruvananthapuram", "Kerala", listOf("ml", "en"), 1, true),
    )

    private val bios = listOf(
        "Main sunti hoon, bina judge kiye. Dil ki baat karo.",
        "Chai, cricket and good conversation.",
        "Learning to cook new recipes every weekend.",
        "Travel stories are my favourite kind of stories.",
        "Sense of humour achha hai, call karke dekho.",
    )

    private val interestSets = listOf(
        listOf("Music", "Books"), listOf("Cricket", "Movies"), listOf("Cooking", "Travel"),
        listOf("Fitness", "Music"), listOf("Gaming", "Tech"), listOf("Art", "Travel"),
    )

    fun profiles(): List<Profile> = seeds.mapIndexed { i, s ->
        Profile(
            id = "p${i + 1}",
            displayName = s.name,
            age = s.age,
            city = s.city,
            state = s.state,
            languages = s.langs,
            avatarUrl = null,
            bio = bios[i % bios.size],
            interests = interestSets[i % interestSets.size],
            isOnline = s.online,
            isVerified = i % 4 != 3,
            ratePerMinuteChips = if (s.listener) s.rate else 0,
            ratingAverage = if (s.listener && i % 4 != 3) listOf(4.8, 4.5, 4.9, 4.2, 4.7)[i % 5] else null,
            ratingCount = if (s.listener && i % 4 != 3) 6 + (i * 7) % 40 else 0,
            isBusy = s.online && i % 5 == 4,
            isStar = s.listener && i % 6 == 2,
            category = if (s.listener) com.voiceconnect.core.model.LISTENER_CATEGORIES[i % 5] else "",
            lastActiveEpochMs = System.currentTimeMillis() - (if (s.online) 0L else (1 + i % 9) * 3_600_000L),
        )
    }

    /** Demo callers (anyone can pick either role). Everyone else is a listener. */
    fun callerIds(): Set<String> = seeds.mapIndexedNotNull { i, s -> if (s.listener) null else "p${i + 1}" }.toSet()

    fun notifications(now: Long): List<AppNotification> = listOf(
        AppNotification("n1", "Profile approved", "Your profile passed review. You can now make and receive calls.", now - 60 * 60 * 1000, false),
        AppNotification("n2", "Welcome balance added", "We added ₹100 so you can try your first calls.", now - 2 * 60 * 60 * 1000, false),
        AppNotification("n3", "Stay safe", "Never share your phone number, UPI ID or social handles on a call.", now - 26 * 60 * 60 * 1000, true),
    )
}
