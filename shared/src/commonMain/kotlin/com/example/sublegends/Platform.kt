package com.example.sublegends

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform