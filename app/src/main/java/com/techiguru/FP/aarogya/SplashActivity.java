package com.techiguru.FP.aarogya;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ProgressBar;

import androidx.appcompat.app.AppCompatActivity;

public class SplashActivity extends AppCompatActivity {

    private static final int SPLASH_DURATION = 3000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        // Load animations
        Animation brandAnim = AnimationUtils.loadAnimation(this, R.anim.fade_in_up);
        Animation taglineAnim = AnimationUtils.loadAnimation(this, R.anim.fade_in_up);
        taglineAnim.setStartOffset(600);
        Animation footerAnim = AnimationUtils.loadAnimation(this, R.anim.fade_in_up);
        footerAnim.setStartOffset(1200);

        // Apply animations
        findViewById(R.id.iv_splash_logo).startAnimation(brandAnim);
        findViewById(R.id.tv_splash_name).startAnimation(brandAnim);
        findViewById(R.id.tv_splash_tagline).startAnimation(taglineAnim);
        findViewById(R.id.tv_splash_footer).startAnimation(footerAnim);
        findViewById(R.id.splash_progress).startAnimation(taglineAnim);

        // Animate progress bar
        ProgressBar progressBar = findViewById(R.id.splash_progress);
        ObjectAnimator.ofInt(progressBar, "progress", 0, 100)
                .setDuration(SPLASH_DURATION)
                .start();

        // Navigate to LoginActivity
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(SplashActivity.this, LoginActivity.class));
                finish();
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            }
        }, SPLASH_DURATION + 500);
    }
}