package com.astraarrow.vortex;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;

public class MainActivity extends Activity {
    private WebView webView;
    private AdView bannerView;
    private InterstitialAd interstitialAd;
    private RewardedAd rewardedAd;
    private boolean loadingInterstitial = false;
    private boolean loadingRewarded = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#020617"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#020617"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#020617"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setVerticalScrollBarEnabled(false);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);

        webView.addJavascriptInterface(new AdBridge(), "AstraAds");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        webView.loadUrl("file:///android_asset/www/index.html");

        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        root.addView(webView, webParams);

        // Fixed minimum 50dp Banner container so Android layout never collapses AdView to 0px
        int bannerMinH = (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 52, getResources().getDisplayMetrics());
        FrameLayout bannerWrap = new FrameLayout(this);
        bannerWrap.setBackgroundColor(Color.parseColor("#020617"));
        bannerWrap.setMinimumHeight(bannerMinH);

        bannerView = new AdView(this);
        bannerView.setAdSize(AdSize.BANNER);
        bannerView.setAdUnitId(BuildConfig.BANNER_AD_UNIT_ID);
        bannerView.setAdListener(new AdListener() {
            @Override
            public void onAdLoaded() {
                toast("Banner Ad Ready ✅");
            }
            @Override
            public void onAdFailedToLoad(LoadAdError err) {
                toast("Banner Err " + err.getCode() + ": " + shortMsg(err.getMessage()));
                handler.postDelayed(() -> {
                    if (bannerView != null) bannerView.loadAd(new AdRequest.Builder().build());
                }, 12000);
            }
        });
        FrameLayout.LayoutParams bvParams = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        bannerWrap.addView(bannerView, bvParams);

        LinearLayout.LayoutParams wrapParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        root.addView(bannerWrap, wrapParams);

        setContentView(root);
        enableImmersiveMode();

        MobileAds.initialize(this, status -> runOnUiThread(() -> {
            if (bannerView != null) bannerView.loadAd(new AdRequest.Builder().build());
            loadInterstitial();
            loadRewarded();
        }));
    }

    private String shortMsg(String m) {
        if (m == null) return "Unknown";
        return m.length() > 48 ? m.substring(0, 48) + "…" : m;
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show());
    }

    private void loadInterstitial() {
        if (loadingInterstitial || interstitialAd != null) return;
        loadingInterstitial = true;
        InterstitialAd.load(this, BuildConfig.INTERSTITIAL_AD_UNIT_ID, new AdRequest.Builder().build(),
            new InterstitialAdLoadCallback() {
                @Override
                public void onAdLoaded(InterstitialAd ad) {
                    loadingInterstitial = false;
                    interstitialAd = ad;
                }
                @Override
                public void onAdFailedToLoad(LoadAdError err) {
                    loadingInterstitial = false;
                    interstitialAd = null;
                    toast("Interstitial Err " + err.getCode() + ": " + shortMsg(err.getMessage()));
                    handler.postDelayed(MainActivity.this::loadInterstitial, 12000);
                }
            });
    }

    private void loadRewarded() {
        if (loadingRewarded || rewardedAd != null) return;
        loadingRewarded = true;
        RewardedAd.load(this, BuildConfig.REWARDED_AD_UNIT_ID, new AdRequest.Builder().build(),
            new RewardedAdLoadCallback() {
                @Override
                public void onAdLoaded(RewardedAd ad) {
                    loadingRewarded = false;
                    rewardedAd = ad;
                    toast("Video Ad Ready ✅");
                }
                @Override
                public void onAdFailedToLoad(LoadAdError err) {
                    loadingRewarded = false;
                    rewardedAd = null;
                    toast("Video Err " + err.getCode() + ": " + shortMsg(err.getMessage()));
                    handler.postDelayed(MainActivity.this::loadRewarded, 12000);
                }
            });
    }

    private void notifyJs(String kind, boolean rewarded) {
        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "window.__onAdFinished && window.__onAdFinished('" + kind + "', " + rewarded + ");", null);
            }
        });
    }

    public class AdBridge {
        @JavascriptInterface
        public void showInterstitial() {
            runOnUiThread(() -> {
                if (interstitialAd == null) {
                    toast("Interstitial not loaded yet — check internet/DNS");
                    loadInterstitial();
                    notifyJs("interstitial", true);
                    return;
                }
                InterstitialAd ad = interstitialAd;
                interstitialAd = null;
                ad.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override public void onAdDismissedFullScreenContent() { loadInterstitial(); notifyJs("interstitial", true); }
                    @Override public void onAdFailedToShowFullScreenContent(AdError e) {
                        toast("Show Err " + e.getCode());
                        loadInterstitial();
                        notifyJs("interstitial", true);
                    }
                });
                ad.show(MainActivity.this);
            });
        }

        @JavascriptInterface
        public void showRewarded() {
            runOnUiThread(() -> {
                if (rewardedAd == null) {
                    toast("Video not loaded yet — retrying…");
                    loadRewarded();
                    notifyJs("rewarded", true);
                    return;
                }
                RewardedAd ad = rewardedAd;
                rewardedAd = null;
                final boolean[] earned = {false};
                ad.setFullScreenContentCallback(new FullScreenContentCallback() {
                    @Override public void onAdDismissedFullScreenContent() { loadRewarded(); notifyJs("rewarded", earned[0]); }
                    @Override public void onAdFailedToShowFullScreenContent(AdError e) {
                        toast("Show Err " + e.getCode());
                        loadRewarded();
                        notifyJs("rewarded", false);
                    }
                });
                ad.show(MainActivity.this, reward -> earned[0] = true);
            });
        }
    }

    private void enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            );
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if (hasFocus) enableImmersiveMode(); }
    @Override public void onBackPressed() {
        if (webView == null) { super.onBackPressed(); return; }
        webView.evaluateJavascript("(function(){return window.__astraBack ? window.__astraBack() : false;})()",
            value -> { if (!"true".equals(value)) runOnUiThread(() -> MainActivity.super.onBackPressed()); });
    }
    @Override protected void onPause() { super.onPause(); if (bannerView != null) bannerView.pause(); if (webView != null) webView.onPause(); }
    @Override protected void onResume() { super.onResume(); if (bannerView != null) bannerView.resume(); if (webView != null) webView.onResume(); enableImmersiveMode(); }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (bannerView != null) { bannerView.destroy(); bannerView = null; }
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
