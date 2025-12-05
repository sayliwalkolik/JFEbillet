package com.neilsoft.billetdetectionjfe.ui.splash

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.neilsoft.billetdetectionjfe.R
import com.neilsoft.billetdetectionjfe.ui.login.LoginActivity

class SplashActivity : AppCompatActivity() {

    private val splashDelay = 3000L // 3 seconds

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Add pulse animation to logo
        animateLogo()

        navigateToLogin()
    }

    private fun animateLogo() {
        val logoContainer = findViewById<CardView>(R.id.logoContainer)

        val scaleUpX = ObjectAnimator.ofFloat(logoContainer, "scaleX", 1f, 1.05f)
        val scaleUpY = ObjectAnimator.ofFloat(logoContainer, "scaleY", 1f, 1.05f)

        scaleUpX.duration = 1000
        scaleUpY.duration = 1000
        scaleUpX.repeatCount = ObjectAnimator.INFINITE
        scaleUpY.repeatCount = ObjectAnimator.INFINITE
        scaleUpX.repeatMode = ObjectAnimator.REVERSE
        scaleUpY.repeatMode = ObjectAnimator.REVERSE
        scaleUpX.interpolator = AccelerateDecelerateInterpolator()
        scaleUpY.interpolator = AccelerateDecelerateInterpolator()

        scaleUpX.start()
        scaleUpY.start()
    }

    private fun navigateToLogin() {
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }, splashDelay)
    }
}