package com.example.filedrop.data

import android.content.Context
import android.content.SharedPreferences

import androidx.core.content.edit

class OnboardingRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("onboarding_prefs", Context.MODE_PRIVATE)

    fun isFirstTimeUser(): Boolean {
        return try {
            prefs.getBoolean("is_first_time", true)
        } catch (e: Exception) {
            true
        }
    }

    fun setOnboardingComplete() {
        try {
            prefs.edit(commit = true) {
                putBoolean("is_first_time", false)
            }
        } catch (e: Exception) {
            // Log or handle
        }
    }
}
