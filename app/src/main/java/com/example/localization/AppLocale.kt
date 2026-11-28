package com.example.localization

import androidx.compose.runtime.compositionLocalOf

data class AppCopy(
    val languageCode: String,
    val tagline: String,
    val welcomeSubtitle: String,
    val userEnrolment: String,
    val privacyPolicy: String,
    val termsConditions: String,
    val helpSupport: String,
    val adminOwner: String,
    val partnerEmployee: String,
    val home: String,
    val search: String,
    val orders: String,
    val favourites: String,
    val profile: String,
    val dashboard: String,
    val products: String,
    val pos: String,
    val more: String,
    val nearbyShops: String,
    val visitShop: String,
    val addToCart: String,
    val placeOrder: String,
    val offlineBanner: String
)

object AppCopyRegistry {
    val english = AppCopy(
        languageCode = "en",
        tagline = "Local Commerce, Unified",
        welcomeSubtitle = "Discover local shops and shop conveniently.",
        userEnrolment = "USER ENROLMENT",
        privacyPolicy = "Privacy Policy",
        termsConditions = "Terms & Conditions",
        helpSupport = "Help & Support",
        adminOwner = "Admin / Business Owner",
        partnerEmployee = "Partner / Employee",
        home = "Home",
        search = "Search",
        orders = "Orders",
        favourites = "Favourites",
        profile = "Profile",
        dashboard = "Dashboard",
        products = "Products",
        pos = "POS",
        more = "More",
        nearbyShops = "Nearby & Featured Shops",
        visitShop = "VISIT SHOP",
        addToCart = "Add to Cart",
        placeOrder = "PLACE ORDER",
        offlineBanner = "Offline Mode • Cash POS sales queued for sync"
    )

    val hindi = AppCopy(
        languageCode = "hi",
        tagline = "स्थानीय व्यापार, एक मंच पर",
        welcomeSubtitle = "आसपास की दुकानें खोजें और आसानी से खरीदारी करें।",
        userEnrolment = "उपयोगकर्ता पंजीकरण",
        privacyPolicy = "गोपनीयता नीति",
        termsConditions = "नियम और शर्तें",
        helpSupport = "सहायता और समर्थन",
        adminOwner = "एडमिन / व्यवसाय स्वामी",
        partnerEmployee = "पार्टनर / कर्मचारी",
        home = "होम",
        search = "खोजें",
        orders = "ऑर्डर",
        favourites = "पसंदीदा",
        profile = "प्रोफ़ाइल",
        dashboard = "डैशबोर्ड",
        products = "उत्पाद",
        pos = "पीओएस",
        more = "अधिक",
        nearbyShops = "आसपास की दुकानें",
        visitShop = "दुकान देखें",
        addToCart = "कार्ट में जोड़ें",
        placeOrder = "ऑर्डर करें",
        offlineBanner = "ऑफ़लाइन मोड • नकद बिक्री सिंक के लिए कतारबद्ध"
    )

    val bengali = AppCopy(
        languageCode = "bn",
        tagline = "স্থানীয় ব্যবসা, এক প্ল্যাটফর্মে",
        welcomeSubtitle = "কাছাকাছি দোকান খুঁজুন এবং সহজে কেনাকাটা করুন।",
        userEnrolment = "ব্যবহারকারী নিবন্ধন",
        privacyPolicy = "গোপনীয়তা নীতি",
        termsConditions = "শর্তাবলী",
        helpSupport = "সাহায্য ও সহায়তা",
        adminOwner = "অ্যাডমিন / ব্যবসার মালিক",
        partnerEmployee = "পার্টনার / কর্মচারী",
        home = "হোম",
        search = "খুঁজুন",
        orders = "অর্ডার",
        favourites = "পছন্দ",
        profile = "প্রোফাইল",
        dashboard = "ড্যাশबोर्ड",
        products = "পণ্য",
        pos = "পিওএস",
        more = "আরও",
        nearbyShops = "কাছাকাছি দোকান",
        visitShop = "দোকান দেখুন",
        addToCart = "কার্টে যোগ করুন",
        placeOrder = "অর্ডার দিন",
        offlineBanner = "অফলাইন মোড • নগদ বিক্রি সিঙ্কের জন্য অপেক্ষমাণ"
    )

    fun forLanguage(code: String): AppCopy = when (code.lowercase()) {
        "hi" -> hindi
        "bn" -> bengali
        else -> english
    }
}

val LocalAppCopy = compositionLocalOf { AppCopyRegistry.english }
