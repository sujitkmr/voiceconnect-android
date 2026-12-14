package com.voiceconnect.app.data.demo

import com.voiceconnect.core.model.AppNotification
import com.voiceconnect.core.model.Gender
import com.voiceconnect.core.model.Profile

/** Fictional demo profiles. No real people or photos are used. */
internal object DemoData {
    private data class Seed(val name: String, val age: Int, val city: String, val state: String, val langs: List<String>, val rate: Int, val online: Boolean, val gender: Gender)

    private val seeds = listOf(
        Seed("Priya", 27, "Bengaluru", "Karnataka", listOf("en", "kn"), 3, true, Gender.FEMALE),
        Seed("Arjun", 29, "Pune", "Maharashtra", listOf("mr", "hi"), 2, true, Gender.MALE),
        Seed("Anjali", 25, "Mumbai", "Maharashtra", listOf("hi", "en"), 3, true, Gender.FEMALE),
        Seed("Sneha", 29, "Delhi", "Delhi", listOf("hi"), 4, true, Gender.FEMALE),
        Seed("Rahul", 31, "Jaipur", "Rajasthan", listOf("hi", "en"), 2, false, Gender.MALE),
        Seed("Riya", 24, "Pune", "Maharashtra", listOf("mr", "en"), 3, true, Gender.FEMALE),
        Seed("Neha", 26, "Kolkata", "West Bengal", listOf("bn", "hi"), 2, true, Gender.FEMALE),
        Seed("Karthik", 28, "Chennai", "Tamil Nadu", listOf("ta", "en"), 2, true, Gender.MALE),
        Seed("Tanya", 28, "Hyderabad", "Telangana", listOf("te", "en"), 3, false, Gender.FEMALE),
        Seed("Meera", 33, "Kochi", "Kerala", listOf("ml", "en"), 2, true, Gender.FEMALE),
        Seed("Vikram", 35, "Ahmedabad", "Gujarat", listOf("gu", "hi"), 1, true, Gender.MALE),
        Seed("Ananya", 23, "Bhubaneswar", "Odisha", listOf("en", "hi"), 2, false, Gender.FEMALE),
        Seed("Imran", 30, "Lucknow", "Uttar Pradesh", listOf("hi"), 2, true, Gender.MALE),
        Seed("Divya", 27, "Mysuru", "Karnataka", listOf("kn", "en"), 3, true, Gender.FEMALE),
        Seed("Harpreet", 32, "Amritsar", "Punjab", listOf("pa", "hi"), 2, false, Gender.FEMALE),
        Seed("Lakshmi", 34, "Coimbatore", "Tamil Nadu", listOf("ta"), 1, true, Gender.FEMALE),
        Seed("Rohan", 26, "Goa", "Goa", listOf("en", "hi"), 2, true, Gender.MALE),
        Seed("Pooja", 27, "Patna", "Bihar", listOf("hi"), 2, true, Gender.FEMALE),
        Seed("Sameer", 29, "Indore", "Madhya Pradesh", listOf("hi", "en"), 2, false, Gender.MALE),
        Seed("Kavya", 25, "Visakhapatnam", "Andhra Pradesh", listOf("te"), 3, true, Gender.FEMALE),
        Seed("Aditya", 30, "Nagpur", "Maharashtra", listOf("mr", "hi"), 1, true, Gender.MALE),
        Seed("Fatima", 28, "Hyderabad", "Telangana", listOf("hi", "en"), 2, true, Gender.FEMALE),
        Seed("Sourav", 31, "Siliguri", "West Bengal", listOf("bn"), 2, false, Gender.MALE),
        Seed("Nisha", 26, "Surat", "Gujarat", listOf("gu", "hi"), 2, true, Gender.FEMALE),
        Seed("Joseph", 36, "Thiruvananthapuram", "Kerala", listOf("ml", "en"), 1, true, Gender.MALE),
    )

    private val bios = listOf(
        "Love music, long walks and talking about books.",
        "Chai, cricket and good conversation.",
        "Learning to cook new recipes every weekend.",
        "Travel stories are my favourite kind of stories.",
        "Here to practise my English and make friends.",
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
            ratePerMinuteChips = if (s.gender == Gender.FEMALE) s.rate else 0,
            gender = s.gender,
        )
    }

    fun notifications(now: Long): List<AppNotification> = listOf(
        AppNotification("n1", "Profile approved", "Your profile passed review. You can now make and receive calls.", now - 60 * 60 * 1000, false),
        AppNotification("n2", "Welcome chips added", "We added 10 chips so you can try your first call.", now - 2 * 60 * 60 * 1000, false),
        AppNotification("n3", "Stay safe", "Never share your phone number, UPI ID or social handles on a call.", now - 26 * 60 * 60 * 1000, true),
    )
}
